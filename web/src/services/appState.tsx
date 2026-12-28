import {
  createContext,
  useCallback,
  useContext,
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
  ChannelPlaybackProfile,
  ForYouDurationFilter,
  PlaybackHandoffCandidate,
  PodcastChannel,
  PodcastEpisode,
  RadioStation,
  StudyExportOptions,
  SyncStateKind,
  ThemePreference,
} from '../types/models';
import {
  loadInitialState,
  useByokVaultState,
  type LocalPersistedState,
} from './appStateHelpers';
import type { OfflineAudioMeta } from './offlineStore';
import { fetchAndParseRss, isSafeHttpUrl } from './rssAndProxy';
import { useOfflineAndSync } from './useOfflineAndSync';
import { useOrganizationActions } from './useOrganizationState';

type OrgActions = ReturnType<typeof useOrganizationActions>;

interface AppStateContextValue extends OrgActions {
  state: LocalPersistedState;
  allRadios: RadioStation[];
  allChannels: PodcastChannel[];
  downloadedMap: Record<string, OfflineAudioMeta>;
  downloadingIds: Record<string, boolean>;
  user: User | null;
  authError: string | null;
  clearAuthError: () => void;
  syncState: SyncStateKind;
  syncStatus: string;
  lastSyncedAtMs: number | null;
  toast: string | null;
  handoffCandidate: PlaybackHandoffCandidate | null;
  dismissHandoff: () => void;
  byokEntries: Record<ByokProviderId, ByokProviderEntry>;
  activeByokProvider: ByokProviderId;
  vaultEncrypted: boolean;
  showToast: (msg: string) => void;
  setThemePreference: (pref: ThemePreference) => void;
  setPodcastGridMode: (mode: 'grid3' | 'grid2' | 'list') => void;
  setForYouFilter: (
    country: string,
    category: string,
    language?: string,
    duration?: ForYouDurationFilter
  ) => void;
  setCategoryOverride: (channelId: string, category: string) => void;
  setChannelPlaybackProfile: (channelKey: string, profile: ChannelPlaybackProfile) => void;
  resetChannelPlaybackProfile: (channelKey: string) => void;
  getChannelPlaybackProfile: (channelKey: string) => ChannelPlaybackProfile | undefined;
  toggleQueue: (episodeId: string) => void;
  toggleLike: (episodeId: string) => void;
  toggleFavoriteRadio: (radioId: string) => void;
  addCustomRadio: (station: Omit<RadioStation, 'id' | 'isCustom'>) => void;
  removeCustomRadio: (radioId: string) => void;
  toggleSubscribeChannel: (channel: PodcastChannel) => void;
  importRssFeed: (feedUrl: string, country?: string, category?: string) => Promise<void>;
  mergeEpisodes: (episodes: PodcastEpisode[]) => void;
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
  clearAllKeys: () => void;
  setActiveByokProvider: (provider: ByokProviderId) => void;
  flushSync: (
    activeEp?: PodcastEpisode | string | null,
    activePosMs?: number | null
  ) => Promise<void>;
  syncNow: (activeEp?: PodcastEpisode | string | null, activePosMs?: number | null) => Promise<void>;
  refreshLibrary: () => Promise<void>;
  getEffectiveCategory: (channelId: string, fallback: string) => string;
}

const AppStateContext = createContext<AppStateContextValue | null>(null);

export function AppStateProvider({ children }: { children: ReactNode }) {
  const [state, setState] = useState<LocalPersistedState>(() => loadInitialState());
  const stateRef = useRef<LocalPersistedState>(state);
  stateRef.current = state;
  const [toast, setToast] = useState<string | null>(null);
  const toastTimerRef = useRef<number | null>(null);

  const showToast = useCallback((msg: string) => {
    setToast(msg);
    if (toastTimerRef.current) window.clearTimeout(toastTimerRef.current);
    toastTimerRef.current = window.setTimeout(() => setToast(null), 2800);
  }, []);

  const byok = useByokVaultState(showToast);
  const orgActions = useOrganizationActions(setState, showToast);
  const cloud = useOfflineAndSync(state, setState, showToast);

  const allRadios = useMemo(() => {
    const map = new Map<string, RadioStation>();
    [...CURATED_RADIOS, ...cloud.firestoreRadios, ...state.customRadios].forEach((r) =>
      map.set(r.id, r)
    );
    return Array.from(map.values());
  }, [cloud.firestoreRadios, state.customRadios]);

  const allChannels = useMemo(() => {
    const map = new Map<string, PodcastChannel>();
    [...CURATED_CHANNELS, ...cloud.firestoreChannels, ...state.subscribedChannels].forEach((c) =>
      map.set(c.id, c)
    );
    return Array.from(map.values());
  }, [cloud.firestoreChannels, state.subscribedChannels]);

  const setThemePreference = useCallback((themePreference: ThemePreference) => {
    setState((prev) => ({ ...prev, themePreference, lastUpdated: Date.now() }));
  }, []);

  const setPodcastGridMode = useCallback((podcastGridMode: 'grid3' | 'grid2' | 'list') => {
    setState((prev) => ({ ...prev, podcastGridMode }));
  }, []);

  const setForYouFilter = useCallback(
    (
      forYouCountry: string,
      forYouCategory: string,
      forYouLanguage?: string,
      forYouDuration?: ForYouDurationFilter
    ) => {
      setState((prev) => ({
        ...prev,
        forYouCountry,
        forYouCategory,
        forYouLanguage: forYouLanguage ?? prev.forYouLanguage,
        forYouDuration: forYouDuration ?? prev.forYouDuration,
      }));
    },
    []
  );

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

  const setChannelPlaybackProfile = useCallback(
    (channelKey: string, profile: ChannelPlaybackProfile) => {
      setState((prev) => ({
        ...prev,
        channelPlaybackProfiles: {
          ...prev.channelPlaybackProfiles,
          [channelKey]: profile,
        },
      }));
      showToast('Perfil de reprodução do canal guardado.');
    },
    [showToast]
  );

  const resetChannelPlaybackProfile = useCallback(
    (channelKey: string) => {
      setState((prev) => {
        const next = { ...prev.channelPlaybackProfiles };
        delete next[channelKey];
        return { ...prev, channelPlaybackProfiles: next };
      });
      showToast('Perfil do canal reposto para o padrão.');
    },
    [showToast]
  );

  const getChannelPlaybackProfile = useCallback(
    (channelKey: string) => stateRef.current.channelPlaybackProfiles[channelKey],
    []
  );

  const toggleQueue = useCallback(
    (episodeId: string) => {
      setState((prev) => {
        const exists = prev.queue.includes(episodeId);
        showToast(exists ? 'Removido da fila.' : 'Adicionado à fila.');
        return {
          ...prev,
          queue: exists ? prev.queue.filter((id) => id !== episodeId) : [...prev.queue, episodeId],
          lastUpdated: Date.now(),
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
          lastUpdated: Date.now(),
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
      if (!isSafeHttpUrl(station.streamUrl)) return showToast('URL de stream inválida.');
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
      const prev = stateRef.current;
      const exists = prev.subscribedChannels.some(
        (c) => c.id === channel.id || (channel.feedUrl && c.feedUrl === channel.feedUrl)
      );
      showToast(exists ? 'Subscrição removida.' : `Subscrito: ${channel.title}`);
      const next: LocalPersistedState = {
        ...prev,
        subscribedChannels: exists
          ? prev.subscribedChannels.filter(
              (c) => c.id !== channel.id && (!channel.feedUrl || c.feedUrl !== channel.feedUrl)
            )
          : [channel, ...prev.subscribedChannels],
        lastUpdated: Date.now(),
      };
      stateRef.current = next;
      setState(next);
      cloud.flushSync(undefined, undefined, next);
    },
    [cloud, showToast]
  );

  const mergeEpisodes = useCallback((incoming: PodcastEpisode[]) => {
    setState((prev) => {
      const seen = new Set(prev.episodes.map((e) => e.id));
      const added = incoming.filter((e) => !seen.has(e.id));
      return added.length > 0 ? { ...prev, episodes: [...added, ...prev.episodes] } : prev;
    });
  }, []);

  const importRssFeed = useCallback(
    async (feedUrl: string, country?: string, category?: string) => {
      const parsed = await fetchAndParseRss(feedUrl, { country, category });
      const prev = stateRef.current;
      const existingEpIds = new Set(prev.episodes.map((e) => e.id));
      const newEps = parsed.episodes.filter((e) => !existingEpIds.has(e.id));
      const hasChannel = prev.subscribedChannels.some(
        (c) => c.id === parsed.channel.id || c.feedUrl === parsed.channel.feedUrl
      );
      const next: LocalPersistedState = {
        ...prev,
        subscribedChannels: hasChannel
          ? prev.subscribedChannels
          : [parsed.channel, ...prev.subscribedChannels],
        episodes: [...newEps, ...prev.episodes],
        lastUpdated: Date.now(),
      };
      stateRef.current = next;
      setState(next);
      cloud.flushSync(undefined, undefined, next);
      showToast(`Feed "${parsed.channel.title}" importado (${parsed.episodes.length} episódios).`);
    },
    [cloud, showToast]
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

  const recordProgress = useCallback((episodeId: string, positionMs: number) => {
    const now = Date.now();
    setState((prev) => ({
      ...prev,
      episodeProgress: { ...prev.episodeProgress, [episodeId]: Math.max(0, Math.trunc(positionMs)) },
      historyEpisodeIds: [episodeId, ...prev.historyEpisodeIds.filter((id) => id !== episodeId)].slice(
        0,
        60
      ),
      lastUpdated: now,
      activePlaybackUpdatedAt: now,
    }));
  }, []);

  const markCompleted = useCallback(
    (episodeId: string) => {
      const prev = stateRef.current;
      const next: LocalPersistedState = {
        ...prev,
        completedEpisodeIds: Array.from(new Set([episodeId, ...prev.completedEpisodeIds])),
        queue: prev.queue.filter((id) => id !== episodeId),
        lastUpdated: Date.now(),
      };
      stateRef.current = next;
      setState(next);
      cloud.flushSync(null, null, next);
    },
    [cloud]
  );

  const setPlaybackPrefs = useCallback(
    (prefs: {
      playbackSpeed?: number;
      skipIntroMs?: number;
      skipOutroMs?: number;
      autoPlayNext?: boolean;
    }) => setState((prev) => ({ ...prev, ...prefs, lastUpdated: Date.now() })),
    []
  );

  const setDefaultExportOptions = useCallback((defaultExportOptions: StudyExportOptions) => {
    setState((prev) => ({ ...prev, defaultExportOptions }));
  }, []);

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
        downloadedMap: cloud.downloadedMap,
        downloadingIds: cloud.downloadingIds,
        user: cloud.user,
        authError: cloud.authError,
        clearAuthError: () => cloud.setAuthError(null),
        syncState: cloud.syncState,
        syncStatus: cloud.syncStatus,
        lastSyncedAtMs: cloud.lastSyncedAtMs,
        toast,
        handoffCandidate: cloud.handoffCandidate,
        dismissHandoff: cloud.dismissHandoff,
        ...byok,
        ...orgActions,
        showToast,
        setThemePreference,
        setPodcastGridMode,
        setForYouFilter,
        setCategoryOverride,
        setChannelPlaybackProfile,
        resetChannelPlaybackProfile,
        getChannelPlaybackProfile,
        toggleQueue,
        toggleLike,
        toggleFavoriteRadio,
        addCustomRadio,
        removeCustomRadio,
        toggleSubscribeChannel,
        importRssFeed,
        mergeEpisodes,
        addBookmark,
        removeBookmark,
        downloadEpisode: cloud.downloadEpisode,
        removeDownload: cloud.removeDownload,
        recordProgress,
        markCompleted,
        setPlaybackPrefs,
        setDefaultExportOptions,
        flushSync: cloud.flushSync,
        syncNow: cloud.syncNow,
        refreshLibrary: cloud.refreshLibrary,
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
