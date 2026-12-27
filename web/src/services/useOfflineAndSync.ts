import { useCallback, useEffect, useRef, useState, type Dispatch, type SetStateAction } from 'react';
import type { User } from 'firebase/auth';
import type {
  PlaybackHandoffCandidate,
  PodcastChannel,
  PodcastEpisode,
  RadioStation,
  SyncStateKind,
} from '../types/models';
import {
  buildBackupPayload,
  LOCAL_STATE_KEY,
  mergeRemoteBackup,
  type LocalPersistedState,
} from './appStateHelpers';
import { completeRedirectSignIn, subscribeAuthUser } from './authService';
import {
  deleteAudioBlob,
  listDownloadedMeta,
  saveAudioBlob,
  type OfflineAudioMeta,
} from './offlineStore';
import { fetchWithCorsFallback } from './rssAndProxy';
import {
  fetchCuratedFeedsFromFirestore,
  fetchCuratedRadiosFromFirestore,
  loadUserBackup,
  saveUserBackup,
  snapshotToEpisode,
  subscribeCuratedFeeds,
  subscribeCuratedRadios,
  subscribeUserBackup,
} from './syncService';

const LIBRARY_SYNC_DEBOUNCE_MS = 1800;
const PLAYBACK_SYNC_DEBOUNCE_MS = 12_000;

export function useOfflineAndSync(
  state: LocalPersistedState,
  setState: Dispatch<SetStateAction<LocalPersistedState>>,
  showToast: (msg: string) => void
) {
  const [firestoreRadios, setFirestoreRadios] = useState<RadioStation[]>([]);
  const [firestoreChannels, setFirestoreChannels] = useState<PodcastChannel[]>([]);
  const [downloadedMap, setDownloadedMap] = useState<Record<string, OfflineAudioMeta>>({});
  const [downloadingIds, setDownloadingIds] = useState<Record<string, boolean>>({});
  const [user, setUser] = useState<User | null>(null);
  const [authError, setAuthError] = useState<string | null>(null);
  const [syncState, setSyncState] = useState<SyncStateKind>('local');
  const [syncStatus, setSyncStatus] = useState('Apenas local');
  const [lastSyncedAtMs, setLastSyncedAtMs] = useState<number | null>(null);
  const [handoffCandidate, setHandoffCandidate] = useState<PlaybackHandoffCandidate | null>(null);

  const stateRef = useRef<LocalPersistedState>(state);
  const userRef = useRef<User | null>(null);
  const applyingRemoteRef = useRef(false);
  const initialRemoteLoadedRef = useRef(false);
  const syncTimerRef = useRef<number | null>(null);
  const lastProgressJsonRef = useRef('');
  const lastNonProgressKeyRef = useRef('');
  const unsubUserDocRef = useRef<(() => void) | null>(null);

  stateRef.current = state;
  userRef.current = user;

  // Apply theme preference cleanly (light / dark / system).
  useEffect(() => {
    const apply = () => {
      const prefersDark = window.matchMedia('(prefers-color-scheme: dark)').matches;
      document.documentElement.dataset.theme =
        state.themePreference === 'system'
          ? prefersDark
            ? 'dark'
            : 'light'
          : state.themePreference;
    };
    apply();
    if (state.themePreference === 'system') {
      const mq = window.matchMedia('(prefers-color-scheme: dark)');
      mq.addEventListener('change', apply);
      return () => mq.removeEventListener('change', apply);
    }
    return undefined;
  }, [state.themePreference]);

  // Persist local state immediately on every update.
  useEffect(() => {
    try {
      window.localStorage.setItem(LOCAL_STATE_KEY, JSON.stringify(state));
    } catch {
      // Ignore quota errors.
    }
  }, [state]);

  // Track browser connectivity for accurate Offline badge.
  useEffect(() => {
    const onOffline = () => {
      setSyncState('offline');
      setSyncStatus('Offline');
    };
    const onOnline = () => {
      if (userRef.current) {
        setSyncState('synced');
        setSyncStatus('Sincronizado');
      } else {
        setSyncState('local');
        setSyncStatus('Apenas local');
      }
    };
    if (typeof navigator !== 'undefined' && !navigator.onLine) onOffline();
    window.addEventListener('offline', onOffline);
    window.addEventListener('online', onOnline);
    return () => {
      window.removeEventListener('offline', onOffline);
      window.removeEventListener('online', onOnline);
    };
  }, []);

  // Load offline blobs & attach real-time listeners for public curated collections.
  useEffect(() => {
    listDownloadedMeta().then((list) => {
      const map: Record<string, OfflineAudioMeta> = {};
      list.forEach((item) => {
        map[item.episodeId] = item;
      });
      setDownloadedMap(map);
    });
    const unsubRadios = subscribeCuratedRadios(setFirestoreRadios);
    const unsubFeeds = subscribeCuratedFeeds(setFirestoreChannels);
    completeRedirectSignIn().then(({ error }) => {
      if (error) setAuthError(error);
    });
    return () => {
      unsubRadios();
      unsubFeeds();
    };
  }, []);

  const performUpload = useCallback(
    async (
      targetState: LocalPersistedState,
      activeEp?: PodcastEpisode | string | null,
      activePosMs?: number | null,
      withToast = false
    ) => {
      const currentUser = userRef.current;
      if (!currentUser) return;
      if (typeof navigator !== 'undefined' && !navigator.onLine) {
        setSyncState('offline');
        setSyncStatus('Offline');
        return;
      }
      setSyncState('syncing');
      setSyncStatus('A sincronizar...');
      try {
        await saveUserBackup(currentUser.uid, buildBackupPayload(targetState, activeEp, activePosMs));
        setSyncState('synced');
        setSyncStatus('Sincronizado');
        setLastSyncedAtMs(Date.now());
        if (withToast) showToast('Biblioteca sincronizada com Firestore.');
      } catch {
        setSyncState('error');
        setSyncStatus('Erro ao sincronizar');
        if (withToast) showToast('Falha na sincronização com Firestore.');
      }
    },
    [showToast]
  );

  // Subscribe to auth state & attach real-time `users/{uid}` listener matching Android.
  useEffect(() => {
    const teardownUserListener = () => {
      if (unsubUserDocRef.current) {
        unsubUserDocRef.current();
        unsubUserDocRef.current = null;
      }
      if (syncTimerRef.current) {
        window.clearTimeout(syncTimerRef.current);
        syncTimerRef.current = null;
      }
      initialRemoteLoadedRef.current = false;
    };

    const unsubAuth = subscribeAuthUser((u) => {
      teardownUserListener();
      setUser(u);
      setHandoffCandidate(null);
      if (!u) {
        setSyncState(typeof navigator !== 'undefined' && !navigator.onLine ? 'offline' : 'local');
        setSyncStatus(typeof navigator !== 'undefined' && !navigator.onLine ? 'Offline' : 'Apenas local');
        return;
      }
      setAuthError(null);
      setSyncState('syncing');
      setSyncStatus('A sincronizar...');

      unsubUserDocRef.current = subscribeUserBackup(
        u.uid,
        (remote, exists) => {
          if (!exists) {
            initialRemoteLoadedRef.current = true;
            performUpload(stateRef.current);
            return;
          }
          if (remote) {
            const remoteUpdatedAt = Math.trunc(Number(remote.lastUpdated) || 0);
            const localUpdatedAt = Math.trunc(Number(stateRef.current.lastUpdated) || 0);
            if (!initialRemoteLoadedRef.current || remoteUpdatedAt > localUpdatedAt) {
              applyingRemoteRef.current = true;
              setState((prev) => mergeRemoteBackup(prev, remote));
              window.setTimeout(() => {
                applyingRemoteRef.current = false;
              }, 120);
            }
            if (
              remote.activeEpisodeId &&
              remote.lastDeviceId &&
              remote.lastDeviceId !== 'lydra-web-pwa'
            ) {
              const remotePlaybackAt = Math.trunc(Number(remote.activePlaybackUpdatedAt) || remoteUpdatedAt);
              if (remotePlaybackAt > (stateRef.current.activePlaybackUpdatedAt || 0)) {
                setHandoffCandidate({
                  episodeId: remote.activeEpisodeId,
                  positionMs: Number(remote.lastPlaybackPositionMs) || 0,
                  updatedAtMs: remotePlaybackAt,
                  deviceName: remote.lastDeviceName || 'Android',
                  snapshotEpisode: snapshotToEpisode(remote.activeEpisodeSnapshot),
                });
              }
            }
          }
          initialRemoteLoadedRef.current = true;
          setSyncState('synced');
          setSyncStatus('Sincronizado');
          setLastSyncedAtMs(Date.now());
        },
        () => {
          setSyncState('error');
          setSyncStatus('Erro ao sincronizar');
        }
      );
    });

    return () => {
      unsubAuth();
      teardownUserListener();
    };
  }, [performUpload, setState]);

  // Debounced auto-sync: 1.8s for library/queue/prefs changes, 12s for playback progress ticks.
  useEffect(() => {
    if (!user || !initialRemoteLoadedRef.current || applyingRemoteRef.current) return;
    if (state.lastUpdated <= 0) return;

    const progressJson = JSON.stringify(state.episodeProgress);
    const nonProgressKey = JSON.stringify({
      subs: state.subscribedChannels.map((c) => c.feedUrl || c.id),
      queue: state.queue,
      likes: state.likedEpisodeIds,
      done: state.completedEpisodeIds,
      bm: state.bookmarks.length,
      sf: state.smartFolders.length,
      cf: state.collectionFolders.length,
      theme: state.themePreference,
      speed: state.playbackSpeed,
      intro: state.skipIntroMs,
      outro: state.skipOutroMs,
      auto: state.autoPlayNext,
    });

    const onlyProgressChanged =
      progressJson !== lastProgressJsonRef.current &&
      nonProgressKey === lastNonProgressKeyRef.current;

    lastProgressJsonRef.current = progressJson;
    lastNonProgressKeyRef.current = nonProgressKey;

    if (syncTimerRef.current) window.clearTimeout(syncTimerRef.current);
    const delay = onlyProgressChanged ? PLAYBACK_SYNC_DEBOUNCE_MS : LIBRARY_SYNC_DEBOUNCE_MS;
    syncTimerRef.current = window.setTimeout(() => {
      performUpload(stateRef.current);
    }, delay);

    return () => {
      if (syncTimerRef.current) window.clearTimeout(syncTimerRef.current);
    };
  }, [state, user, performUpload]);

  const flushSync = useCallback(
    async (
      activeEp?: PodcastEpisode | string | null,
      activePosMs?: number | null,
      overrideState?: LocalPersistedState,
      withToast = false
    ) => {
      if (syncTimerRef.current) {
        window.clearTimeout(syncTimerRef.current);
        syncTimerRef.current = null;
      }
      await performUpload(overrideState ?? stateRef.current, activeEp, activePosMs, withToast);
    },
    [performUpload]
  );

  const syncNow = useCallback(
    async (activeEp?: PodcastEpisode | string | null, activePosMs?: number | null) => {
      await flushSync(activeEp, activePosMs, undefined, true);
    },
    [flushSync]
  );

  const refreshLibrary = useCallback(async () => {
    fetchCuratedRadiosFromFirestore().then(setFirestoreRadios);
    fetchCuratedFeedsFromFirestore().then(setFirestoreChannels);
    if (!userRef.current) {
      showToast('Catálogo atualizado.');
      return;
    }
    setSyncState('syncing');
    setSyncStatus('A sincronizar...');
    try {
      const remote = await loadUserBackup(userRef.current.uid);
      if (remote) {
        applyingRemoteRef.current = true;
        setState((prev) => mergeRemoteBackup(prev, remote));
        window.setTimeout(() => {
          applyingRemoteRef.current = false;
        }, 120);
      }
      setSyncState('synced');
      setSyncStatus('Sincronizado');
      setLastSyncedAtMs(Date.now());
      showToast('Biblioteca sincronizada com o Android.');
    } catch {
      setSyncState('error');
      setSyncStatus('Erro ao sincronizar');
      showToast('Não foi possível atualizar a biblioteca.');
    }
  }, [setState, showToast]);

  const downloadEpisode = useCallback(
    async (episode: PodcastEpisode) => {
      setDownloadingIds((prev) => ({ ...prev, [episode.id]: true }));
      try {
        const res = await fetchWithCorsFallback(episode.audioUrl);
        if (!res.ok) throw new Error('Falha ao transferir áudio.');
        const meta = await saveAudioBlob(episode.id, await res.blob());
        setDownloadedMap((prev) => ({ ...prev, [episode.id]: meta }));
        showToast('Episódio guardado offline.');
      } catch {
        showToast('Não foi possível descarregar o episódio.');
      } finally {
        setDownloadingIds((prev) => ({ ...prev, [episode.id]: false }));
      }
    },
    [showToast]
  );

  const removeDownload = useCallback(
    async (episodeId: string) => {
      await deleteAudioBlob(episodeId);
      setDownloadedMap((prev) => {
        const next = { ...prev };
        delete next[episodeId];
        return next;
      });
      showToast('Download removido.');
    },
    [showToast]
  );

  return {
    firestoreRadios,
    firestoreChannels,
    downloadedMap,
    downloadingIds,
    user,
    authError,
    setAuthError,
    syncState,
    syncStatus,
    lastSyncedAtMs,
    handoffCandidate,
    dismissHandoff: useCallback(() => setHandoffCandidate(null), []),
    downloadEpisode,
    removeDownload,
    flushSync,
    syncNow,
    refreshLibrary,
  };
}
