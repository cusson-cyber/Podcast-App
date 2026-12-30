import {
  createContext,
  useCallback,
  useContext,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from 'react';
import { CURATED_CHANNELS, CURATED_RADIOS } from '../data/curatedData';
import type {
  Bookmark,
  ChannelPlaybackProfile,
  ForYouDurationFilter,
  PodcastChannel,
  PodcastEpisode,
  RadioStation,
  StudyExportOptions,
  ThemePreference,
} from '../types/models';
import {
  clearGuestLocalState,
  loadInitialState,
  MAX_HISTORY_ITEMS,
  type LocalPersistedState,
} from './appStateHelpers';
import type { AppStateContextValue } from './appStateTypes';
import { signOutAccount } from './authService';
import { useByokVaultState } from './useByokVaultState';
import { clearGuestForYouStorage } from './forYouProfileStore';
import { fetchAndParseRss, isSafeHttpUrl } from './rssAndProxy';
import {
  isChannelSubscribed,
  normalizeFeedUrlKey,
  stripFictitiousChannels,
  stripFictitiousEpisodes,
  stripFictitiousRadios,
} from './subscriptionMatch';
import { toActiveEpisodeSnapshot } from './syncService';
import { useOfflineAndSync } from './useOfflineAndSync';
import { useOrganizationActions } from './useOrganizationState';

const AppStateContext = createContext<AppStateContextValue | null>(null);

export function AppStateProvider({ children }: { children: ReactNode }) {
  const [state, setState] = useState<LocalPersistedState>(() => loadInitialState(null));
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
    stripFictitiousRadios([...CURATED_RADIOS, ...cloud.firestoreRadios, ...state.customRadios]).forEach(
      (r) => map.set(r.id, r)
    );
    return Array.from(map.values());
  }, [cloud.firestoreRadios, state.customRadios]);

  const allChannels = useMemo(() => {
    const map = new Map<string, PodcastChannel>();
    stripFictitiousChannels([
      ...CURATED_CHANNELS,
      ...cloud.firestoreChannels,
      ...state.subscribedChannels,
    ]).forEach((c) => {
      const key = normalizeFeedUrlKey(c.feedUrl) || c.id;
      map.set(key, c);
    });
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
        imageUrl: isSafeHttpUrl(station.imageUrl) ? station.imageUrl : '/lydracast-icon.jpg',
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
      const exists = isChannelSubscribed(prev.subscribedChannels, channel);
      const targetFeed = normalizeFeedUrlKey(channel.feedUrl);
      showToast(exists ? 'Subscrição removida.' : `Subscrito: ${channel.title}`);
      const next: LocalPersistedState = {
        ...prev,
        subscribedChannels: exists
          ? prev.subscribedChannels.filter((c) => {
              const subFeed = normalizeFeedUrlKey(c.feedUrl);
              if (targetFeed && subFeed) return subFeed !== targetFeed;
              return c.id !== channel.id;
            })
          : [...stripFictitiousChannels([channel]), ...prev.subscribedChannels],
        lastUpdated: Date.now(),
      };
      stateRef.current = next;
      setState(next);
      cloud.flushSync(undefined, undefined, next);
    },
    [cloud, showToast]
  );

  const mergeEpisodes = useCallback((incoming: PodcastEpisode[]) => {
    const clean = stripFictitiousEpisodes(incoming);
    if (clean.length === 0) return;
    setState((prev) => {
      const seen = new Set(prev.episodes.map((e) => e.id));
      const added = clean.filter((e) => !seen.has(e.id));
      return added.length > 0 ? { ...prev, episodes: [...added, ...prev.episodes] } : prev;
    });
  }, []);

  const importRssFeed = useCallback(
    async (feedUrl: string, country?: string, category?: string) => {
      const parsed = await fetchAndParseRss(feedUrl, { country, category });
      const prev = stateRef.current;
      const existingEpIds = new Set(prev.episodes.map((e) => e.id));
      const newEps = stripFictitiousEpisodes(parsed.episodes).filter((e) => !existingEpIds.has(e.id));
      const hasChannel = isChannelSubscribed(prev.subscribedChannels, parsed.channel);
      const next: LocalPersistedState = {
        ...prev,
        subscribedChannels: hasChannel
          ? prev.subscribedChannels
          : [...stripFictitiousChannels([parsed.channel]), ...prev.subscribedChannels],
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
      setState((prev) => ({
        ...prev,
        bookmarks: [bm, ...prev.bookmarks],
        lastUpdated: Date.now(),
      }));
      showToast('Marcador guardado.');
    },
    [showToast]
  );

  const removeBookmark = useCallback((bookmarkId: string) => {
    setState((prev) => ({
      ...prev,
      bookmarks: prev.bookmarks.filter((b) => b.id !== bookmarkId),
      lastUpdated: Date.now(),
    }));
  }, []);

  const recordProgress = useCallback(
    (episodeId: string, positionMs: number, episode?: PodcastEpisode) => {
      const now = Date.now();
      const pos = Math.max(0, Math.trunc(positionMs));
      setState((prev) => {
        const resolvedEp = episode ?? prev.episodes.find((e) => e.id === episodeId);
        const snap = resolvedEp
          ? toActiveEpisodeSnapshot(resolvedEp)
          : prev.activeEpisodeSnapshot?.id === episodeId
            ? prev.activeEpisodeSnapshot
            : null;
        return {
          ...prev,
          episodeProgress: { ...prev.episodeProgress, [episodeId]: pos },
          episodePlayedAt: { ...prev.episodePlayedAt, [episodeId]: now },
          historyEpisodeIds: [
            episodeId,
            ...prev.historyEpisodeIds.filter((id) => id !== episodeId),
          ].slice(0, MAX_HISTORY_ITEMS),
          activeEpisodeId: episodeId,
          activePlaybackPositionMs: pos,
          activeEpisodeSnapshot: snap,
          localPlaybackUpdatedAt: now,
          lastUpdated: now,
          activePlaybackUpdatedAt: now,
        };
      });
    },
    []
  );

  const markCompleted = useCallback(
    (episodeId: string) => {
      const prev = stateRef.current;
      const now = Date.now();
      const clearingActive = prev.activeEpisodeId === episodeId;
      const next: LocalPersistedState = {
        ...prev,
        completedEpisodeIds: Array.from(new Set([episodeId, ...prev.completedEpisodeIds])),
        queue: prev.queue.filter((id) => id !== episodeId),
        activeEpisodeId: clearingActive ? null : prev.activeEpisodeId,
        activePlaybackPositionMs: clearingActive ? null : prev.activePlaybackPositionMs,
        activeEpisodeSnapshot: clearingActive ? null : prev.activeEpisodeSnapshot,
        localPlaybackUpdatedAt: clearingActive ? now : prev.localPlaybackUpdatedAt,
        lastUpdated: now,
      };
      stateRef.current = next;
      setState(next);
      cloud.flushSync(clearingActive ? null : undefined, clearingActive ? null : undefined, next);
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

  const clearAllDownloads = useCallback(async () => {
    const ids = Object.keys(cloud.downloadedMap);
    for (const id of ids) {
      await cloud.removeDownload(id);
    }
    showToast('Todos os downloads removidos.');
  }, [cloud]);

  const signOutUser = useCallback(
    async (beforeSignOut?: () => void) => {
      beforeSignOut?.();
      clearGuestLocalState();
      clearGuestForYouStorage();
      await signOutAccount();
      showToast('Sessão terminada. Dados isolados.');
    },
    [showToast]
  );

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
        clearAllDownloads,
        recordProgress,
        markCompleted,
        setPlaybackPrefs,
        setDefaultExportOptions,
        flushSync: cloud.flushSync,
        syncNow: cloud.syncNow,
        refreshLibrary: cloud.refreshLibrary,
        signOutUser,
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
