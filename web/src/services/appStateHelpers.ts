import { useCallback, useState } from 'react';
import { CURATED_CHANNELS, SEED_EPISODES } from '../data/curatedData';
import type {
  Bookmark,
  ByokProviderEntry,
  ByokProviderId,
  PodcastChannel,
  PodcastEpisode,
  RadioStation,
  StudyExportOptions,
  ThemePreference,
  UserBackupPayload,
} from '../types/models';
import {
  loadActiveProvider,
  loadByokEntries,
  saveActiveProvider,
  saveByokEntries,
} from './byokVault';

export const LOCAL_STATE_KEY = 'lydra_web_state_v1';

export interface LocalPersistedState {
  themePreference: ThemePreference;
  subscribedChannels: PodcastChannel[];
  customRadios: RadioStation[];
  favoriteRadioIds: string[];
  episodes: PodcastEpisode[];
  episodeProgress: Record<string, number>;
  likedEpisodeIds: string[];
  historyEpisodeIds: string[];
  completedEpisodeIds: string[];
  queue: string[];
  bookmarks: Bookmark[];
  categoryOverrides: Record<string, string>;
  forYouCountry: string;
  forYouCategory: string;
  playbackSpeed: number;
  skipIntroMs: number;
  skipOutroMs: number;
  autoPlayNext: boolean;
  defaultExportOptions: StudyExportOptions;
}

const DEFAULT_EXPORT_OPTS: StudyExportOptions = {
  format: 'md',
  includeSummary: true,
  includeBookmarks: true,
  includeChapters: true,
  includeShowNotes: true,
  includeTranscript: true,
};

export function loadInitialState(): LocalPersistedState {
  const base: LocalPersistedState = {
    themePreference: 'system',
    subscribedChannels: CURATED_CHANNELS.slice(0, 3),
    customRadios: [],
    favoriteRadioIds: ['rna_canal_a', 'antena_1_pt'],
    episodes: SEED_EPISODES,
    episodeProgress: {},
    likedEpisodeIds: [],
    historyEpisodeIds: [],
    completedEpisodeIds: [],
    queue: [],
    bookmarks: [],
    categoryOverrides: {},
    forYouCountry: 'Todos',
    forYouCategory: 'Todos',
    playbackSpeed: 1,
    skipIntroMs: 0,
    skipOutroMs: 0,
    autoPlayNext: true,
    defaultExportOptions: DEFAULT_EXPORT_OPTS,
  };
  try {
    const raw = window.localStorage.getItem(LOCAL_STATE_KEY);
    if (!raw) return base;
    const saved = JSON.parse(raw) as Partial<LocalPersistedState>;
    return {
      ...base,
      ...saved,
      defaultExportOptions: { ...DEFAULT_EXPORT_OPTS, ...(saved.defaultExportOptions ?? {}) },
      episodes:
        Array.isArray(saved.episodes) && saved.episodes.length > 0
          ? saved.episodes
          : base.episodes,
      subscribedChannels: Array.isArray(saved.subscribedChannels)
        ? saved.subscribedChannels
        : base.subscribedChannels,
    };
  } catch {
    return base;
  }
}

export function buildBackupPayload(s: LocalPersistedState): UserBackupPayload {
  return {
    subscribedPodcastIds: s.subscribedChannels.map((c) => c.id),
    subscribedChannels: s.subscribedChannels,
    episodeProgress: s.episodeProgress,
    likedEpisodeIds: s.likedEpisodeIds,
    savedEpisodeIds: [],
    historyEpisodeIds: s.historyEpisodeIds,
    completedEpisodeIds: s.completedEpisodeIds,
    queue: s.queue,
    bookmarks: s.bookmarks,
    themePreference: s.themePreference,
    playbackSpeed: s.playbackSpeed,
    skipIntroMs: s.skipIntroMs,
    skipOutroMs: s.skipOutroMs,
    autoPlayNext: s.autoPlayNext,
    lastUpdated: Date.now(),
    lastDeviceId: 'lydra-web-pwa',
    lastDeviceName: 'Lydra Web',
  };
}

export function mergeRemoteBackup(
  prev: LocalPersistedState,
  remote: Partial<UserBackupPayload>
): LocalPersistedState {
  return {
    ...prev,
    subscribedChannels:
      Array.isArray(remote.subscribedChannels) && remote.subscribedChannels.length > 0
        ? remote.subscribedChannels
        : prev.subscribedChannels,
    episodeProgress: { ...prev.episodeProgress, ...(remote.episodeProgress ?? {}) },
    likedEpisodeIds: Array.from(
      new Set([...prev.likedEpisodeIds, ...(remote.likedEpisodeIds ?? [])])
    ),
    historyEpisodeIds: Array.from(
      new Set([...prev.historyEpisodeIds, ...(remote.historyEpisodeIds ?? [])])
    ),
    completedEpisodeIds: Array.from(
      new Set([...prev.completedEpisodeIds, ...(remote.completedEpisodeIds ?? [])])
    ),
    queue: Array.isArray(remote.queue) ? remote.queue : prev.queue,
    bookmarks:
      Array.isArray(remote.bookmarks) && remote.bookmarks.length > 0
        ? remote.bookmarks
        : prev.bookmarks,
    themePreference: remote.themePreference ?? prev.themePreference,
    playbackSpeed: remote.playbackSpeed ?? prev.playbackSpeed,
    skipIntroMs: remote.skipIntroMs ?? prev.skipIntroMs,
    skipOutroMs: remote.skipOutroMs ?? prev.skipOutroMs,
    autoPlayNext: remote.autoPlayNext ?? prev.autoPlayNext,
  };
}

export function useByokVaultState(showToast: (msg: string) => void) {
  const [byokEntries, setByokEntries] = useState<Record<ByokProviderId, ByokProviderEntry>>(() =>
    loadByokEntries()
  );
  const [activeByokProvider, setActiveProviderState] = useState<ByokProviderId>(() =>
    loadActiveProvider()
  );

  const updateByokEntry = useCallback((entry: ByokProviderEntry) => {
    setByokEntries((prev) => {
      const next = { ...prev, [entry.provider]: entry };
      saveByokEntries(next);
      return next;
    });
  }, []);

  const removeByokKey = useCallback(
    (provider: ByokProviderId) => {
      setByokEntries((prev) => {
        const next = {
          ...prev,
          [provider]: {
            ...prev[provider],
            apiKey: '',
            status: 'unconfigured' as const,
            lastCheckedMs: undefined,
            lastError: undefined,
          },
        };
        saveByokEntries(next);
        return next;
      });
      showToast('Chave removida deste navegador.');
    },
    [showToast]
  );

  const setActiveByokProvider = useCallback((provider: ByokProviderId) => {
    setActiveProviderState(provider);
    saveActiveProvider(provider);
  }, []);

  return {
    byokEntries,
    activeByokProvider,
    updateByokEntry,
    removeByokKey,
    setActiveByokProvider,
  };
}
