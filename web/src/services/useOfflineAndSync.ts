import { useCallback, useEffect, useRef, useState, type Dispatch, type SetStateAction } from 'react';
import type { User } from 'firebase/auth';
import type { PlaybackHandoffCandidate, PodcastChannel, PodcastEpisode, RadioStation } from '../types/models';
import {
  buildBackupPayload,
  LOCAL_STATE_KEY,
  mergeRemoteBackup,
  type LocalPersistedState,
} from './appStateHelpers';
import {
  fetchCuratedFeedsFromFirestore,
  fetchCuratedRadiosFromFirestore,
  loadUserBackup,
  saveUserBackup,
  subscribeAuthUser,
} from './firebaseClient';
import {
  deleteAudioBlob,
  listDownloadedMeta,
  saveAudioBlob,
  type OfflineAudioMeta,
} from './offlineStore';
import { fetchWithCorsFallback } from './rssAndProxy';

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
  const [syncStatus, setSyncStatus] = useState('Apenas local');
  const [lastSyncedAtMs, setLastSyncedAtMs] = useState<number | null>(null);
  const [handoffCandidate, setHandoffCandidate] = useState<PlaybackHandoffCandidate | null>(null);
  const syncTimerRef = useRef<number | null>(null);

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

  useEffect(() => {
    try {
      window.localStorage.setItem(LOCAL_STATE_KEY, JSON.stringify(state));
    } catch {
      // Ignore quota errors.
    }
  }, [state]);

  useEffect(() => {
    listDownloadedMeta().then((list) => {
      const map: Record<string, OfflineAudioMeta> = {};
      list.forEach((item) => {
        map[item.episodeId] = item;
      });
      setDownloadedMap(map);
    });
    fetchCuratedRadiosFromFirestore().then(setFirestoreRadios);
    fetchCuratedFeedsFromFirestore().then(setFirestoreChannels);
  }, []);

  useEffect(() => {
    return subscribeAuthUser(async (u) => {
      setUser(u);
      if (!u) {
        setSyncStatus('Apenas local');
        return;
      }
      setSyncStatus('A sincronizar...');
      try {
        const remote = await loadUserBackup(u.uid);
        if (remote) {
          setState((prev) => mergeRemoteBackup(prev, remote));
          if (
            remote.activeEpisodeId &&
            remote.lastDeviceId &&
            remote.lastDeviceId !== 'lydra-web-pwa'
          ) {
            setHandoffCandidate({
              episodeId: remote.activeEpisodeId,
              positionMs: Number(remote.lastPlaybackPositionMs) || 0,
              updatedAtMs: Number(remote.activePlaybackUpdatedAt) || Date.now(),
              deviceName: remote.lastDeviceName || 'Android',
            });
          }
        }
        setSyncStatus('Sincronizado');
        setLastSyncedAtMs(Date.now());
      } catch {
        setSyncStatus('Erro ao sincronizar');
      }
    });
  }, [setState]);

  useEffect(() => {
    if (!user) return;
    if (syncTimerRef.current) window.clearTimeout(syncTimerRef.current);
    syncTimerRef.current = window.setTimeout(() => {
      saveUserBackup(user.uid, buildBackupPayload(state))
        .then(() => {
          setSyncStatus('Sincronizado');
          setLastSyncedAtMs(Date.now());
        })
        .catch(() => setSyncStatus('Falha ao guardar na nuvem'));
    }, 2500);
    return () => {
      if (syncTimerRef.current) window.clearTimeout(syncTimerRef.current);
    };
  }, [state, user]);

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

  const syncNow = useCallback(
    async (activeEpId?: string | null, activePosMs?: number | null) => {
      if (!user) return;
      setSyncStatus('A sincronizar...');
      try {
        await saveUserBackup(user.uid, buildBackupPayload(state, activeEpId, activePosMs));
        setSyncStatus('Sincronizado');
        setLastSyncedAtMs(Date.now());
        showToast('Backup sincronizado com Firestore.');
      } catch {
        setSyncStatus('Erro ao sincronizar');
        showToast('Falha na sincronização.');
      }
    },
    [showToast, state, user]
  );

  const refreshLibrary = useCallback(async () => {
    fetchCuratedRadiosFromFirestore().then(setFirestoreRadios);
    fetchCuratedFeedsFromFirestore().then(setFirestoreChannels);
    if (!user) {
      showToast('Catálogo atualizado.');
      return;
    }
    setSyncStatus('A atualizar...');
    try {
      const remote = await loadUserBackup(user.uid);
      if (remote) setState((prev) => mergeRemoteBackup(prev, remote));
      setSyncStatus('Sincronizado');
      setLastSyncedAtMs(Date.now());
      showToast('Biblioteca sincronizada com o Android.');
    } catch {
      setSyncStatus('Erro ao sincronizar');
      showToast('Não foi possível atualizar a biblioteca.');
    }
  }, [setState, showToast, user]);

  return {
    firestoreRadios,
    firestoreChannels,
    downloadedMap,
    downloadingIds,
    user,
    syncStatus,
    lastSyncedAtMs,
    handoffCandidate,
    dismissHandoff: useCallback(() => setHandoffCandidate(null), []),
    downloadEpisode,
    removeDownload,
    syncNow,
    refreshLibrary,
  };
}
