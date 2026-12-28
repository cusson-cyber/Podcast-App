import type { User } from 'firebase/auth';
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
import type { LocalPersistedState } from './appStateHelpers';
import type { OfflineAudioMeta } from './offlineStore';
import type { useOrganizationActions } from './useOrganizationState';

type OrgActions = ReturnType<typeof useOrganizationActions>;

export interface AppStateContextValue extends OrgActions {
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
  clearAllDownloads: () => Promise<void>;
  recordProgress: (episodeId: string, positionMs: number, episode?: PodcastEpisode) => void;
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
  flushSync: (activeEp?: PodcastEpisode | string | null, activePosMs?: number | null) => Promise<void>;
  syncNow: (activeEp?: PodcastEpisode | string | null, activePosMs?: number | null) => Promise<void>;
  refreshLibrary: () => Promise<void>;
  signOutUser: (beforeSignOut?: () => void) => Promise<void>;
  getEffectiveCategory: (channelId: string, fallback: string) => string;
}
