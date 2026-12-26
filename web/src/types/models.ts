export type TabId = 'home' | 'foryou' | 'radios' | 'library' | 'ai';

export type ThemePreference = 'system' | 'light' | 'dark';

export type ByokProviderId = 'gemini' | 'openai' | 'groq';

export type TranscriptSource = 'AUTHOR_RSS' | 'AI_STREAMING' | 'AI_GENERATED' | 'CACHED';

export type TranscriptStatus = 'IDLE' | 'LOADING' | 'PARTIAL' | 'READY' | 'NO_KEY' | 'FAILED';

export interface RadioProgram {
  title: string;
  time: string;
  host: string;
  description?: string;
}

export interface RadioStation {
  id: string;
  name: string;
  region: string;
  streamUrl: string;
  imageUrl: string;
  description?: string;
  category: string;
  websiteUrl?: string;
  programs?: RadioProgram[];
  isCustom?: boolean;
}

export interface EpisodeChapter {
  title: string;
  startTimeMs: number;
  endTimeMs?: number;
  shortSummary?: string;
}

export interface TranscriptCue {
  index: number;
  startMs: number;
  endMs: number;
  speaker?: string;
  text: string;
}

export interface EpisodeTranscript {
  episodeId: string;
  source: TranscriptSource;
  status: TranscriptStatus;
  language: string;
  hasExactTimestamps: boolean;
  cues: TranscriptCue[];
}

export interface EpisodeSmartSummary {
  executiveSummary: string;
  keyTakeaways: string[];
  updatedAtMs: number;
  provider: ByokProviderId;
}

export interface QaMessage {
  id: string;
  role: 'user' | 'assistant';
  text: string;
  createdAtMs: number;
}

export interface Bookmark {
  id: string;
  episodeId: string;
  episodeTitle: string;
  creatorName: string;
  timestampMs: number;
  note: string;
  createdAtMs: number;
}

export interface PodcastChannel {
  id: string;
  title: string;
  author: string;
  feedUrl: string;
  imageUrl: string;
  category: string;
  language: string;
  country: string;
  description?: string;
}

export interface PodcastEpisode {
  id: string;
  title: string;
  description: string;
  creatorName: string;
  creatorAvatar: string;
  channelId: string;
  feedUrl: string;
  topic: string;
  language: string;
  country: string;
  audioUrl: string;
  fullDuration: string;
  fullDurationMs: number;
  publishedAt?: string;
  transcriptUrl?: string;
  transcriptType?: string;
  chaptersUrl?: string;
  chapters?: EpisodeChapter[];
  summaryText?: string;
}

export interface ByokProviderEntry {
  provider: ByokProviderId;
  apiKey: string;
  model: string;
  status: 'unconfigured' | 'valid' | 'invalid';
  lastCheckedMs?: number;
  lastError?: string;
}

export type PlayableItem =
  | { kind: 'episode'; episode: PodcastEpisode }
  | { kind: 'radio'; station: RadioStation };

export interface StudyExportOptions {
  format: 'md' | 'txt';
  includeSummary: boolean;
  includeBookmarks: boolean;
  includeChapters: boolean;
  includeShowNotes: boolean;
  includeTranscript: boolean;
}

export interface UserBackupPayload {
  subscribedPodcastIds: string[];
  subscribedChannels: PodcastChannel[];
  episodeProgress: Record<string, number>;
  likedEpisodeIds: string[];
  savedEpisodeIds: string[];
  historyEpisodeIds: string[];
  completedEpisodeIds: string[];
  queue: string[];
  bookmarks: Bookmark[];
  themePreference: ThemePreference;
  playbackSpeed: number;
  skipIntroMs: number;
  skipOutroMs: number;
  autoPlayNext: boolean;
  lastUpdated: number;
  lastDeviceId: string;
  lastDeviceName: string;
}
