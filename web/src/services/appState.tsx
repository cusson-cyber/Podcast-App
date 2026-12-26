import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from 'react';
import type { User } from 'firebase/auth';
import { CURATED_CHANNELS, CURATED_RADIOS } from '../data/curatedData';
import type {
  Bookmark,
  ByokProviderEntry,
  ByokProviderId,
  PodcastChannel,
  PodcastEpisode,
  RadioStation,
  StudyExportOptions,
  ThemePreference,
} from '../types/models';
import {
  buildBackupPayload,
  loadInitialState,
  LOCAL_STATE_KEY,
  mergeRemoteBackup,
  useByokVaultState,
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
import { fetchAndParseRss, fetchWithCorsFallback, isSafeHttpUrl } from './rssAndProxy';

interface AppStateContextValue {
  state: LocalPersistedState;
  allRadios: RadioStation[];
  allChannels: PodcastChannel[];
  downloadedMap: Record<string, OfflineAudioMeta>;
  downloadingIds: Record<string, boolean>;
  user: User | null;
  syncStatus: string;
  toast: string | null;
  byokEntries: Record<ByokProviderId, ByokProviderEntry>;
  activeByokProvider: ByokProviderId;
  showToast: (msg: string) => void;
  setThemePreference: (pref: ThemePreference) => void;
  setForYouFilter: (country: string, category: string) => void;
  setCategoryOverride: (channelId: string, category: string) => void;
  toggleQueue: (episodeId: string) => void;
  toggleLike: (episodeId: string) => void;
  toggleFavoriteRadio: (radioId: string) => void;
  addCustomRadio: (station: Omit<RadioStation, 'id' | 'isCustom'>) => void;
  removeCustomRadio: (radioId: string) => void;
  toggleSubscribeChannel: (channel: PodcastChannel) => void;
  importRssFeed: (feedUrl: string, country?: string, category?: string) => Promise<void>;
  addBookmark: (episode: PodcastEpisode, timestampMs: number, note: string) => void;
  removeBookmark: (bookmarkId: string) => void;
  downloadEpisode: (episode: PodcastEpisode) => Promise<void>;
  removeDownload: (episodeId: string) => Promise<void>;
  recordProgress: (episodeId: string, positionMs: number) => void;
  markCompleted: (episodeId: string) => void;
  setPlaybackPrefs: (prefs: {
    playbackSpeed?: number;
    skipIntroMs?: number;
    skipOutroMs?: number;
    autoPlayNext?: boolean;
  }) => void;
  setDefaultExportOptions: (opts: StudyExportOptions) => void;
  updateByokEntry: (entry: ByokProviderEntry) => void;
  removeByokKey: (provider: ByokProviderId) => void;
  setActiveByokProvider: (provider: ByokProviderId) => void;
  syncNow: () => Promise<void>;
  getEffectiveCategory: (channelId: string, fallback: string) => string;
}

const AppStateContext = createContext<AppStateContextValue | null>(null);

export function AppStateProvider({ children }: { children: ReactNode }) {
  const [state, setState] = useState<LocalPersistedState>(() => loadInitialState());
  const [firestoreRadios, setFirestoreRadios] = useState<RadioStation[]>([]);
  const [firestoreChannels, setFirestoreChannels] = useState<PodcastChannel[]>([]);
  const [downloadedMap, setDownloadedMap] = useState<Record<string, OfflineAudioMeta>>({});
  const [downloadingIds, setDownloadingIds] = useState<Record<string, boolean>>({});
  const [user, setUser] = useState<User | null>(null);
  const [syncStatus, setSyncStatus] = useState('Apenas local');
  const [toast, setToast] = useState<string | null>(null);
  const syncTimerRef = useRef<number | null>(null);
  const toastTimerRef = useRef<number | null>(null);

  const showToast = useCallback((msg: string) => {
    setToast(msg);
    if (toastTimerRef.current) window.clearTimeout(toastTimerRef.current);
    toastTimerRef.current = window.setTimeout(() => setToast(null), 2800);
  }, []);

  const byok = useByokVaultState(showToast);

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
        if (remote) setState((prev) => mergeRemoteBackup(prev, remote));
        setSyncStatus('Sincronizado');
      } catch {
        setSyncStatus('Erro ao sincronizar');
      }
    });
  }, []);

  useEffect(() => {
    if (!user) return;
    if (syncTimerRef.current) window.clearTimeout(syncTimerRef.current);
    syncTimerRef.current = window.setTimeout(() => {
      saveUserBackup(user.uid, buildBackupPayload(state))
        .then(() => setSyncStatus('Sincronizado'))
        .catch(() => setSyncStatus('Falha ao guardar na nuvem'));
    }, 2500);
    return () => {
      if (syncTimerRef.current) window.clearTimeout(syncTimerRef.current);
    };
  }, [state, user]);

  const allRadios = useMemo(() => {
    const map = new Map<string, RadioStation>();
    [...CURATED_RADIOS, ...firestoreRadios, ...state.customRadios].forEach((r) => map.set(r.id, r));
    return Array.from(map.values());
  }, [firestoreRadios, state.customRadios]);

  const allChannels = useMemo(() => {
    const map = new Map<string, PodcastChannel>();
    [...CURATED_CHANNELS, ...firestoreChannels, ...state.subscribedChannels].forEach((c) =>
      map.set(c.id, c)
    );
    return Array.from(map.values());
  }, [firestoreChannels, state.subscribedChannels]);

  const setThemePreference = useCallback((themePreference: ThemePreference) => {
    setState((prev) => ({ ...prev, themePreference }));
  }, []);

  const setForYouFilter = useCallback((forYouCountry: string, forYouCategory: string) => {
    setState((prev) => ({ ...prev, forYouCountry, forYouCategory }));
  }, []);

  const setCategoryOverride = useCallback(
    (channelId: string, category: string) => {
      setState((prev) => ({
        ...prev,
        categoryOverrides: { ...prev.categoryOverrides, [channelId]: category },
      }));
      showToast(`Categoria atualizada para "${category}".`);
    },
    [showToast]
  );

  const toggleQueue = useCallback(
    (episodeId: string) => {
      setState((prev) => {
        const exists = prev.queue.includes(episodeId);
        showToast(exists ? 'Removido da fila.' : 'Adicionado à fila.');
        return {
          ...prev,
          queue: exists ? prev.queue.filter((id) => id !== episodeId) : [...prev.queue, episodeId],
        };
      });
    },
    [showToast]
  );

  const toggleLike = useCallback(
    (episodeId: string) => {
      setState((prev) => {
        const exists = prev.likedEpisodeIds.includes(episodeId);
        showToast(exists ? 'Gosto removido.' : 'Guardado nos gostos.');
        return {
          ...prev,
          likedEpisodeIds: exists
            ? prev.likedEpisodeIds.filter((id) => id !== episodeId)
            : [episodeId, ...prev.likedEpisodeIds],
        };
      });
    },
    [showToast]
  );

  const toggleFavoriteRadio = useCallback(
    (radioId: string) => {
      setState((prev) => {
        const exists = prev.favoriteRadioIds.includes(radioId);
        showToast(exists ? 'Rádio removida das favoritas.' : 'Rádio adicionada às favoritas.');
        return {
          ...prev,
          favoriteRadioIds: exists
            ? prev.favoriteRadioIds.filter((id) => id !== radioId)
            : [radioId, ...prev.favoriteRadioIds],
        };
      });
    },
    [showToast]
  );

  const addCustomRadio = useCallback(
    (station: Omit<RadioStation, 'id' | 'isCustom'>) => {
      if (!isSafeHttpUrl(station.streamUrl)) {
        showToast('URL de stream inválida.');
        return;
      }
      const created: RadioStation = {
        ...station,
        id: `custom_${Date.now().toString(36)}`,
        imageUrl: isSafeHttpUrl(station.imageUrl) ? station.imageUrl : '/icon.svg',
        isCustom: true,
      };
      setState((prev) => ({
        ...prev,
        customRadios: [created, ...prev.customRadios],
        favoriteRadioIds: [created.id, ...prev.favoriteRadioIds],
      }));
      showToast(`"${created.name}" adicionada.`);
    },
    [showToast]
  );

  const removeCustomRadio = useCallback(
    (radioId: string) => {
      setState((prev) => ({
        ...prev,
        customRadios: prev.customRadios.filter((r) => r.id !== radioId),
        favoriteRadioIds: prev.favoriteRadioIds.filter((id) => id !== radioId),
      }));
      showToast('Estação removida.');
    },
    [showToast]
  );

  const toggleSubscribeChannel = useCallback(
    (channel: PodcastChannel) => {
      setState((prev) => {
        const exists = prev.subscribedChannels.some((c) => c.id === channel.id);
        showToast(exists ? 'Subscrição removida.' : `Subscrito: ${channel.title}`);
        return {
          ...prev,
          subscribedChannels: exists
            ? prev.subscribedChannels.filter((c) => c.id !== channel.id)
            : [channel, ...prev.subscribedChannels],
        };
      });
    },
    [showToast]
  );

  const importRssFeed = useCallback(
    async (feedUrl: string, country?: string, category?: string) => {
      const parsed = await fetchAndParseRss(feedUrl, { country, category });
      setState((prev) => {
        const existingEpIds = new Set(prev.episodes.map((e) => e.id));
        const newEps = parsed.episodes.filter((e) => !existingEpIds.has(e.id));
        const hasChannel = prev.subscribedChannels.some((c) => c.id === parsed.channel.id);
        return {
          ...prev,
          subscribedChannels: hasChannel
            ? prev.subscribedChannels
            : [parsed.channel, ...prev.subscribedChannels],
          episodes: [...newEps, ...prev.episodes],
        };
      });
      showToast(`Feed "${parsed.channel.title}" importado (${parsed.episodes.length} episódios).`);
    },
    [showToast]
  );

  const addBookmark = useCallback(
    (episode: PodcastEpisode, timestampMs: number, note: string) => {
      const bm: Bookmark = {
        id: `bm_${Date.now().toString(36)}`,
        episodeId: episode.id,
        episodeTitle: episode.title,
        creatorName: episode.creatorName,
        timestampMs,
        note: note.trim() || 'Marcador guardado',
        createdAtMs: Date.now(),
      };
      setState((prev) => ({ ...prev, bookmarks: [bm, ...prev.bookmarks] }));
      showToast('Marcador guardado.');
    },
    [showToast]
  );

  const removeBookmark = useCallback((bookmarkId: string) => {
    setState((prev) => ({ ...prev, bookmarks: prev.bookmarks.filter((b) => b.id !== bookmarkId) }));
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

  const recordProgress = useCallback((episodeId: string, positionMs: number) => {
    setState((prev) => ({
      ...prev,
      episodeProgress: { ...prev.episodeProgress, [episodeId]: positionMs },
      historyEpisodeIds: [episodeId, ...prev.historyEpisodeIds.filter((id) => id !== episodeId)].slice(
        0,
        60
      ),
    }));
  }, []);

  const markCompleted = useCallback((episodeId: string) => {
    setState((prev) => ({
      ...prev,
      completedEpisodeIds: Array.from(new Set([episodeId, ...prev.completedEpisodeIds])),
      queue: prev.queue.filter((id) => id !== episodeId),
    }));
  }, []);

  const setPlaybackPrefs = useCallback(
    (prefs: {
      playbackSpeed?: number;
      skipIntroMs?: number;
      skipOutroMs?: number;
      autoPlayNext?: boolean;
    }) => {
      setState((prev) => ({ ...prev, ...prefs }));
    },
    []
  );

  const setDefaultExportOptions = useCallback((defaultExportOptions: StudyExportOptions) => {
    setState((prev) => ({ ...prev, defaultExportOptions }));
  }, []);

  const syncNow = useCallback(async () => {
    if (!user) return;
    setSyncStatus('A sincronizar...');
    try {
      await saveUserBackup(user.uid, buildBackupPayload(state));
      setSyncStatus('Sincronizado');
      showToast('Backup sincronizado com Firestore.');
    } catch {
      setSyncStatus('Erro ao sincronizar');
      showToast('Falha na sincronização.');
    }
  }, [showToast, state, user]);

  const getEffectiveCategory = useCallback(
    (channelId: string, fallback: string) => state.categoryOverrides[channelId] || fallback,
    [state.categoryOverrides]
  );

  return (
    <AppStateContext.Provider
      value={{
        state,
        allRadios,
        allChannels,
        downloadedMap,
        downloadingIds,
        user,
        syncStatus,
        toast,
        ...byok,
        showToast,
        setThemePreference,
        setForYouFilter,
        setCategoryOverride,
        toggleQueue,
        toggleLike,
        toggleFavoriteRadio,
        addCustomRadio,
        removeCustomRadio,
        toggleSubscribeChannel,
        importRssFeed,
        addBookmark,
        removeBookmark,
        downloadEpisode,
        removeDownload,
        recordProgress,
        markCompleted,
        setPlaybackPrefs,
        setDefaultExportOptions,
        syncNow,
        getEffectiveCategory,
      }}
    >
      {children}
    </AppStateContext.Provider>
  );
}

export function useAppState(): AppStateContextValue {
  const ctx = useContext(AppStateContext);
  if (!ctx) throw new Error('useAppState deve ser usado dentro de AppStateProvider.');
  return ctx;
}
