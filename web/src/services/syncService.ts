import {
  collection,
  doc,
  getDoc,
  getDocs,
  onSnapshot,
  setDoc,
  type Unsubscribe,
} from 'firebase/firestore';
import type {
  ActiveEpisodeSnapshot,
  DiscoveryCategoryMode,
  DiscoveryRegion,
  PodcastChannel,
  PodcastEpisode,
  RadioStation,
  SubscribedChannelSummary,
  UserBackupPayload,
} from '../types/models';
import { ensureFirebase } from './authService';
import { isSafeHttpUrl } from './rssAndProxy';
import { sanitizeRemoteOrStoredArtwork } from './subscriptionMatch';

/** Canonical podcast ID matching Android `PodcastChannel.getCanonicalId()`. */
export function getCanonicalPodcastId(ch: { id?: string; feedUrl?: string; title?: string }): string {
  const feedUrl = (ch.feedUrl || '').trim();
  if (feedUrl) return feedUrl;
  const raw = (ch.id || '').trim();
  if (raw) return `urn:podcast:${raw}`;
  return `urn:podcast:${(ch.title || 'podcast').toLowerCase().replace(/\s+/g, '_')}`;
}

export function toSubscribedChannelSummary(
  ch: PodcastChannel | SubscribedChannelSummary
): SubscribedChannelSummary {
  return {
    feedUrl: String(ch.feedUrl || '').trim(),
    title: String(ch.title || '').trim(),
    imageUrl: isSafeHttpUrl(ch.imageUrl) ? String(ch.imageUrl) : '',
    description: String(ch.description || '').slice(0, 600),
    category: String(ch.category || 'Podcast').slice(0, 80),
    language: String(ch.language || 'Português').slice(0, 60),
  };
}

export function normalizeRemoteChannel(
  raw: Partial<PodcastChannel & SubscribedChannelSummary>,
  index = 0
): PodcastChannel | null {
  const feedUrl = String(raw.feedUrl || '').trim();
  const title = String(raw.title || '').trim();
  if (!title && !feedUrl) return null;
  const safeFeedUrl = isSafeHttpUrl(feedUrl) ? feedUrl : feedUrl;
  const canonicalId =
    (typeof raw.id === 'string' && raw.id.trim()) ||
    getCanonicalPodcastId({ feedUrl: safeFeedUrl, title }) ||
    `ch_${index}`;
  return {
    id: canonicalId,
    title: title || 'Podcast',
    author: (typeof raw.author === 'string' && raw.author.trim()) || title || 'Podcast',
    feedUrl: safeFeedUrl,
    imageUrl: isSafeHttpUrl(raw.imageUrl) ? sanitizeRemoteOrStoredArtwork(String(raw.imageUrl), '') : '',
    category: String(raw.category || 'Podcast'),
    language: String(raw.language || 'Português'),
    country: (typeof raw.country === 'string' && raw.country.trim()) || 'Internacional',
    description: raw.description ? String(raw.description) : undefined,
  };
}

export function toActiveEpisodeSnapshot(ep: PodcastEpisode): ActiveEpisodeSnapshot {
  const safeArt = sanitizeRemoteOrStoredArtwork(ep.creatorAvatar, '');
  return {
    id: String(ep.id || '').slice(0, 500),
    title: String(ep.title || 'Episódio').slice(0, 300),
    creatorName: String(ep.creatorName || 'Podcast').slice(0, 180),
    creatorAvatar: isSafeHttpUrl(safeArt) ? safeArt.slice(0, 600) : '',
    audioUrl: isSafeHttpUrl(ep.audioUrl) ? String(ep.audioUrl).slice(0, 800) : '',
    feedUrl: isSafeHttpUrl(ep.feedUrl) ? String(ep.feedUrl).slice(0, 600) : '',
    topic: String(ep.topic || 'Podcast').slice(0, 100),
    fullDurationMs: Math.max(0, Math.trunc(Number(ep.fullDurationMs) || 0)),
    description: String(ep.description || '').slice(0, 600),
    chaptersUrl: isSafeHttpUrl(ep.chaptersUrl) ? String(ep.chaptersUrl).slice(0, 600) : '',
  };
}

export function snapshotToEpisode(
  snap: Partial<ActiveEpisodeSnapshot> | null | undefined
): PodcastEpisode | undefined {
  if (!snap || (!snap.id && !snap.title)) return undefined;
  const audioUrl = isSafeHttpUrl(snap.audioUrl) ? String(snap.audioUrl) : '';
  if (!audioUrl) return undefined;
  const durMs = Math.max(0, Math.trunc(Number(snap.fullDurationMs) || 0));
  const mins = Math.floor(durMs / 60000);
  const secs = Math.floor((durMs % 60000) / 1000);
  const fullDuration = durMs > 0 ? `${mins}:${String(secs).padStart(2, '0')}` : '0:00';
  const safeArt = sanitizeRemoteOrStoredArtwork(snap.creatorAvatar, '');
  return {
    id: String(snap.id || snap.title),
    title: String(snap.title || 'Episódio'),
    description: String(snap.description || ''),
    creatorName: String(snap.creatorName || 'Podcast'),
    creatorAvatar: isSafeHttpUrl(safeArt) ? safeArt : '',
    channelId: String(snap.feedUrl || snap.creatorName || 'handoff'),
    feedUrl: isSafeHttpUrl(snap.feedUrl) ? String(snap.feedUrl) : '',
    topic: String(snap.topic || 'Podcast'),
    language: 'PT',
    country: 'Internacional',
    audioUrl,
    fullDuration,
    fullDurationMs: durMs,
    chaptersUrl: isSafeHttpUrl(snap.chaptersUrl) ? String(snap.chaptersUrl) : undefined,
  };
}

function sanitizeProgressMap(raw: Record<string, number>): Record<string, number> {
  const out: Record<string, number> = {};
  for (const [id, val] of Object.entries(raw || {})) {
    const n = Math.trunc(Number(val));
    if (id && Number.isFinite(n) && n >= 0) out[id] = n;
  }
  return out;
}

/**
 * Builds the exact Firestore document allowlisted in `firestore.rules` (`users/{uid}`).
 * Strictly excludes any BYOK AI keys or web-only keys so Android parity and rules pass.
 */
function buildFirestoreUserDoc(payload: UserBackupPayload): Record<string, unknown> {
  const cleanChannels = (payload.subscribedChannels || [])
    .filter((c) => Boolean(c && (c.feedUrl || c.title)))
    .slice(0, 2000)
    .map(toSubscribedChannelSummary);

  const canonicalIds = Array.from(
    new Set(cleanChannels.map((c) => getCanonicalPodcastId({ feedUrl: c.feedUrl, title: c.title })))
  ).slice(0, 2000);

  const cleanDoc: Record<string, unknown> = {
    subscribedPodcastIds: canonicalIds,
    subscribedChannels: cleanChannels,
    episodeProgress: sanitizeProgressMap(payload.episodeProgress),
    likedEpisodeIds: Array.from(new Set(payload.likedEpisodeIds || [])).slice(0, 5000),
    savedEpisodeIds: Array.from(new Set(payload.savedEpisodeIds || [])).slice(0, 5000),
    historyEpisodeIds: Array.from(new Set(payload.historyEpisodeIds || [])).slice(0, 5000),
    completedEpisodeIds: Array.from(new Set(payload.completedEpisodeIds || [])).slice(0, 5000),
    queue: (payload.queue || []).slice(0, 1000),
    bookmarks: (payload.bookmarks || []).slice(0, 2000),
    smartFolders: (payload.smartFolders || []).slice(0, 500),
    smartFolderCrossRefs: (payload.smartFolderCrossRefs || []).slice(0, 5000),
    collectionFolders: (payload.collectionFolders || []).slice(0, 500),
    listeningStats: {
      totalMinutesListened: Math.max(0, Number(payload.listeningStats?.totalMinutesListened) || 0),
      dailyListeningMinutes: payload.listeningStats?.dailyListeningMinutes || {},
    },
    streakDays: Math.max(0, Math.trunc(Number(payload.streakDays) || 0)),
    lastStreakDateMs: Math.max(0, Math.trunc(Number(payload.lastStreakDateMs) || 0)),
    activeEpisodeId: payload.activeEpisodeId ? String(payload.activeEpisodeId).slice(0, 500) : null,
    lastPlaybackPositionMs:
      payload.lastPlaybackPositionMs != null
        ? Math.max(0, Math.trunc(Number(payload.lastPlaybackPositionMs)))
        : null,
    activePlaybackUpdatedAt:
      payload.activePlaybackUpdatedAt != null
        ? Math.max(0, Math.trunc(Number(payload.activePlaybackUpdatedAt)))
        : null,
    activeEpisodeSnapshot: payload.activeEpisodeSnapshot ?? null,
    themePreference: String(payload.themePreference || 'system').toUpperCase(),
    playbackSpeed: Math.min(4.0, Math.max(0.25, Number(payload.playbackSpeed) || 1.0)),
    skipIntroMs: Math.max(0, Math.trunc(Number(payload.skipIntroMs) || 0)),
    skipOutroMs: Math.max(0, Math.trunc(Number(payload.skipOutroMs) || 0)),
    autoPlayNext: Boolean(payload.autoPlayNext),
    lastUpdated: Math.max(0, Math.trunc(Number(payload.lastUpdated) || Date.now())),
    lastDeviceId: String(payload.lastDeviceId || 'lydra-web-pwa').slice(0, 128),
    lastDeviceName: String(payload.lastDeviceName || 'Lydra Web').slice(0, 100),
  };
  if (
    payload.discoveryRegion === 'ALL' ||
    payload.discoveryRegion === 'BR' ||
    payload.discoveryRegion === 'PT' ||
    payload.discoveryRegion === 'EN' ||
    payload.discoveryRegion === 'FR'
  ) {
    cleanDoc.discoveryRegion = payload.discoveryRegion;
  }
  if (
    payload.discoveryCategoryMode === 'mixed' ||
    payload.discoveryCategoryMode === 'expanded' ||
    payload.discoveryCategoryMode === 'multi'
  ) {
    cleanDoc.discoveryCategoryMode = payload.discoveryCategoryMode;
  }
  if (Array.isArray(payload.discoveryCategoryKeys)) {
    cleanDoc.discoveryCategoryKeys = Array.from(
      new Set(payload.discoveryCategoryKeys.filter((k) => typeof k === 'string' && k.trim().length > 0))
    ).slice(0, 50);
  }
  return cleanDoc;
}

export async function loadUserBackup(uid: string): Promise<Partial<UserBackupPayload> | null> {
  const fb = ensureFirebase();
  if (!fb) return null;
  const snap = await getDoc(doc(fb.db, 'users', uid));
  if (!snap.exists()) return null;
  return snap.data() as Partial<UserBackupPayload>;
}

/**
 * Real-time listener on `users/{uid}` matching Android's `CloudSyncRepository.startRealTimeSync()`.
 */
export function subscribeUserBackup(
  uid: string,
  onData: (data: Partial<UserBackupPayload> | null, exists: boolean) => void,
  onError?: (err: Error) => void
): Unsubscribe {
  const fb = ensureFirebase();
  if (!fb) {
    onData(null, false);
    return () => undefined;
  }
  return onSnapshot(
    doc(fb.db, 'users', uid),
    (snap) => {
      if (!snap.exists()) {
        onData(null, false);
        return;
      }
      onData(snap.data() as Partial<UserBackupPayload>, true);
    },
    (err) => {
      onError?.(err);
    }
  );
}

/**
 * Saves strictly non-secret user library, progress, queue, and preferences to `users/{uid}`.
 * BYOK AI keys are NEVER accepted or written to Firestore.
 */
export async function saveUserBackup(uid: string, payload: UserBackupPayload): Promise<void> {
  const fb = ensureFirebase();
  if (!fb) return;
  await setDoc(doc(fb.db, 'users', uid), buildFirestoreUserDoc(payload), { merge: true });
}

export async function updateDiscoveryRegionInFirestore(
  uid: string,
  region: DiscoveryRegion
): Promise<void> {
  const fb = ensureFirebase();
  if (!fb || !uid) return;
  await setDoc(
    doc(fb.db, 'users', uid),
    { discoveryRegion: region, lastUpdated: Date.now() },
    { merge: true }
  );
}

export async function updateDiscoveryCategoryPrefsInFirestore(
  uid: string,
  mode: DiscoveryCategoryMode,
  selectedKeys: string[]
): Promise<void> {
  const fb = ensureFirebase();
  if (!fb || !uid) return;
  const cleanKeys = Array.from(
    new Set(selectedKeys.filter((k) => typeof k === 'string' && k.trim().length > 0))
  ).slice(0, 50);
  await setDoc(
    doc(fb.db, 'users', uid),
    {
      discoveryCategoryMode: mode,
      discoveryCategoryKeys: cleanKeys,
      lastUpdated: Date.now(),
    },
    { merge: true }
  );
}

function parseCuratedRadios(
  forEachDoc: (cb: (id: string, d: Partial<RadioStation>) => void) => void
): RadioStation[] {
  const stations: RadioStation[] = [];
  forEachDoc((id, d) => {
    if (d.name && d.streamUrl && isSafeHttpUrl(d.streamUrl)) {
      stations.push({
        id,
        name: String(d.name),
        region: String(d.region || 'Internacional'),
        streamUrl: String(d.streamUrl),
        imageUrl: isSafeHttpUrl(d.imageUrl) ? String(d.imageUrl) : '/lydracast-icon.jpg',
        description: d.description ? String(d.description) : undefined,
        category: String(d.category || 'Geral'),
        websiteUrl: isSafeHttpUrl(d.websiteUrl) ? String(d.websiteUrl) : undefined,
      });
    }
  });
  return stations;
}

function parseCuratedFeeds(
  forEachDoc: (cb: (id: string, d: Partial<PodcastChannel>) => void) => void
): PodcastChannel[] {
  const channels: PodcastChannel[] = [];
  forEachDoc((id, d) => {
    if (d.title && d.feedUrl && isSafeHttpUrl(d.feedUrl)) {
      channels.push({
        id,
        title: String(d.title),
        author: String(d.author || d.title),
        feedUrl: String(d.feedUrl),
        imageUrl: isSafeHttpUrl(d.imageUrl) ? String(d.imageUrl) : '/lydracast-icon.jpg',
        category: String(d.category || 'Notícias'),
        language: String(d.language || 'PT'),
        country: String(d.country || 'Internacional'),
        description: d.description ? String(d.description) : undefined,
      });
    }
  });
  return channels;
}

export async function fetchCuratedRadiosFromFirestore(): Promise<RadioStation[]> {
  const fb = ensureFirebase();
  if (!fb) return [];
  try {
    const snap = await getDocs(collection(fb.db, 'curated_radios'));
    return parseCuratedRadios((cb) => snap.forEach((ds) => cb(ds.id, ds.data() as Partial<RadioStation>)));
  } catch {
    return [];
  }
}

export function subscribeCuratedRadios(onData: (radios: RadioStation[]) => void): Unsubscribe {
  const fb = ensureFirebase();
  if (!fb) return () => undefined;
  return onSnapshot(
    collection(fb.db, 'curated_radios'),
    (snap) => {
      onData(parseCuratedRadios((cb) => snap.forEach((ds) => cb(ds.id, ds.data() as Partial<RadioStation>))));
    },
    () => undefined
  );
}

export async function fetchCuratedFeedsFromFirestore(): Promise<PodcastChannel[]> {
  const fb = ensureFirebase();
  if (!fb) return [];
  try {
    const snap = await getDocs(collection(fb.db, 'curated_rss_feeds'));
    return parseCuratedFeeds((cb) => snap.forEach((ds) => cb(ds.id, ds.data() as Partial<PodcastChannel>)));
  } catch {
    return [];
  }
}

export function subscribeCuratedFeeds(onData: (channels: PodcastChannel[]) => void): Unsubscribe {
  const fb = ensureFirebase();
  if (!fb) return () => undefined;
  return onSnapshot(
    collection(fb.db, 'curated_rss_feeds'),
    (snap) => {
      onData(parseCuratedFeeds((cb) => snap.forEach((ds) => cb(ds.id, ds.data() as Partial<PodcastChannel>))));
    },
    () => undefined
  );
}
