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
  createEmptyLocalState,
  getDismissedHandoffKey,
  getLocalStateKey,
  loadInitialState,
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
  stripFictitiousChannels,
  stripFictitiousRadios,
} from './subscriptionMatch';
import {
  buildNonProgressSyncKey,
  hydrateChannelsEpisodes,
  resolveRemoteHandoffCandidate,
} from './syncHandoffHelpers';
import {
  fetchCuratedFeedsFromFirestore,
  fetchCuratedRadiosFromFirestore,
  loadUserBackup,
  saveUserBackup,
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
  const stateOwnerUidRef = useRef<string | null>(null);
  const applyingRemoteRef = useRef(false);
  const initialRemoteLoadedRef = useRef(false);
  const syncTimerRef = useRef<number | null>(null);
  const lastProgressJsonRef = useRef('');
  const lastNonProgressKeyRef = useRef('');
  const unsubUserDocRef = useRef<(() => void) | null>(null);
  const hydratedFeedsRef = useRef<Set<string>>(new Set());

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

  // Persist local state strictly into the active owner UID namespace.
  useEffect(() => {
    const activeUid = userRef.current?.uid ?? null;
    if (stateOwnerUidRef.current !== activeUid) return;
    try {
      window.localStorage.setItem(getLocalStateKey(stateOwnerUidRef.current), JSON.stringify(state));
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
    const unsubRadios = subscribeCuratedRadios((r) => setFirestoreRadios(stripFictitiousRadios(r)));
    const unsubFeeds = subscribeCuratedFeeds((c) => setFirestoreChannels(stripFictitiousChannels(c)));
    completeRedirectSignIn().then(({ error }) => {
      if (error) setAuthError(error);
    });
    return () => {
      unsubRadios();
      unsubFeeds();
    };
  }, []);

  const hydrateSubscribedEpisodes = useCallback(
    (channels: PodcastChannel[], ownerUid: string | null) =>
      hydrateChannelsEpisodes(
        channels,
        ownerUid,
        stateRef.current.episodes,
        hydratedFeedsRef.current,
        () => (userRef.current?.uid ?? null) === ownerUid,
        (cleanEps) =>
          setState((prev) => {
            const seen = new Set(prev.episodes.map((e) => e.id));
            const added = cleanEps.filter((e) => !seen.has(e.id));
            return added.length > 0 ? { ...prev, episodes: [...added, ...prev.episodes] } : prev;
          })
      ),
    [setState]
  );

  const performUpload = useCallback(
    async (
      targetState: LocalPersistedState,
      activeEp?: PodcastEpisode | string | null,
      activePosMs?: number | null,
      withToast = false
    ) => {
      const currentUser = userRef.current;
      if (!currentUser || stateOwnerUidRef.current !== currentUser.uid) return;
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

  // Subscribe to auth state & isolate per-UID state cleanly before syncing Firestore.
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
      const nextUid = u?.uid ?? null;
      userRef.current = u;
      stateOwnerUidRef.current = nextUid;
      setUser(u);
      setHandoffCandidate(null);
      setLastSyncedAtMs(null);

      const nextLocal = loadInitialState(nextUid);
      stateRef.current = nextLocal;
      lastProgressJsonRef.current = JSON.stringify(nextLocal.episodeProgress);
      lastNonProgressKeyRef.current = buildNonProgressSyncKey(nextLocal);
      setState(nextLocal);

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
          if (userRef.current?.uid !== u.uid) return;
          if (!exists) {
            initialRemoteLoadedRef.current = true;
            if (stateRef.current.lastUpdated > 0) {
              performUpload(stateRef.current);
            } else {
              setSyncState('synced');
              setSyncStatus('Sincronizado');
            }
            return;
          }
          if (remote) {
            const remoteUpdatedAt = Math.trunc(Number(remote.lastUpdated) || 0);
            const localUpdatedAt = Math.trunc(Number(stateRef.current.lastUpdated) || 0);
            let latestState = stateRef.current;

            if (!initialRemoteLoadedRef.current || remoteUpdatedAt > localUpdatedAt) {
              applyingRemoteRef.current = true;
              const base = localUpdatedAt === 0 ? createEmptyLocalState() : stateRef.current;
              latestState = mergeRemoteBackup(base, remote);
              stateRef.current = latestState;
              lastProgressJsonRef.current = JSON.stringify(latestState.episodeProgress);
              lastNonProgressKeyRef.current = buildNonProgressSyncKey(latestState);
              setState(latestState);
              window.setTimeout(() => {
                applyingRemoteRef.current = false;
              }, 120);
            }
            if (latestState.subscribedChannels.length > 0) {
              hydrateSubscribedEpisodes(latestState.subscribedChannels, u.uid);
            }
            const candidate = resolveRemoteHandoffCandidate(remote, u.uid, latestState);
            if (candidate) setHandoffCandidate(candidate);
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
  }, [hydrateSubscribedEpisodes, performUpload, setState]);

  // Debounced auto-sync: 1.8s for library/queue/prefs changes, 12s for playback progress ticks.
  useEffect(() => {
    if (!user || stateOwnerUidRef.current !== user.uid) return;
    if (!initialRemoteLoadedRef.current || applyingRemoteRef.current) return;
    if (state.lastUpdated <= 0) return;

    const progressJson = JSON.stringify(state.episodeProgress);
    const nonProgressKey = buildNonProgressSyncKey(state);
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
    fetchCuratedRadiosFromFirestore().then((r) => setFirestoreRadios(stripFictitiousRadios(r)));
    fetchCuratedFeedsFromFirestore().then((c) => setFirestoreChannels(stripFictitiousChannels(c)));
    const activeUser = userRef.current;
    if (!activeUser) {
      showToast('Catálogo atualizado.');
      return;
    }
    setSyncState('syncing');
    setSyncStatus('A sincronizar...');
    try {
      const remote = await loadUserBackup(activeUser.uid);
      if (remote && userRef.current?.uid === activeUser.uid) {
        applyingRemoteRef.current = true;
        const merged = mergeRemoteBackup(stateRef.current, remote);
        stateRef.current = merged;
        setState(merged);
        window.setTimeout(() => {
          applyingRemoteRef.current = false;
        }, 120);
        if (merged.subscribedChannels.length > 0) {
          hydrateSubscribedEpisodes(merged.subscribedChannels, activeUser.uid);
        }
        const candidate = resolveRemoteHandoffCandidate(remote, activeUser.uid, merged);
        if (candidate) setHandoffCandidate(candidate);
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
  }, [hydrateSubscribedEpisodes, setState, showToast]);

  const dismissHandoff = useCallback(() => {
    setHandoffCandidate((prev) => {
      if (prev && userRef.current?.uid) {
        const sig = `${prev.episodeId}:${prev.sourceDeviceId || 'remote'}:${prev.updatedAtMs}`;
        try {
          window.localStorage.setItem(getDismissedHandoffKey(userRef.current.uid), sig);
        } catch {
          // Ignore storage errors.
        }
      }
      return null;
    });
  }, []);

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
    dismissHandoff,
    downloadEpisode,
    removeDownload,
    flushSync,
    syncNow,
    refreshLibrary,
  };
}
