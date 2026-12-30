import type {
  PlaybackHandoffCandidate,
  PodcastChannel,
  PodcastEpisode,
  UserBackupPayload,
} from '../types/models';
import { getDismissedHandoffKey, type LocalPersistedState } from './appStateHelpers';
import { fetchAndParseRss, isSafeHttpUrl } from './rssAndProxy';
import {
  isEpisodeFromSubscribedChannel,
  normalizeFeedUrlKey,
  stripFictitiousEpisodes,
} from './subscriptionMatch';
import { snapshotToEpisode } from './syncService';

export function buildNonProgressSyncKey(s: LocalPersistedState): string {
  return JSON.stringify({
    subs: s.subscribedChannels.map((c) => c.feedUrl || c.id),
    queue: s.queue,
    likes: s.likedEpisodeIds,
    saved: s.savedEpisodeIds,
    done: s.completedEpisodeIds,
    bm: s.bookmarks.length,
    sf: s.smartFolders.length,
    cf: s.collectionFolders.length,
    theme: s.themePreference,
    speed: s.playbackSpeed,
    intro: s.skipIntroMs,
    outro: s.skipOutroMs,
    auto: s.autoPlayNext,
  });
}

export function resolveRemoteHandoffCandidate(
  remote: Partial<UserBackupPayload>,
  uid: string,
  targetState: LocalPersistedState,
  activeEpisodeId?: string | null,
  isPlayingLocally?: boolean
): PlaybackHandoffCandidate | null {
  if (!remote.activeEpisodeId || !remote.lastDeviceId || remote.lastDeviceId === 'lydra-web-pwa') {
    return null;
  }
  const posMs = Math.max(0, Math.trunc(Number(remote.lastPlaybackPositionMs) || 0));
  if (posMs <= 0) return null;
  if (targetState.completedEpisodeIds.includes(remote.activeEpisodeId)) return null;
  if (isPlayingLocally && activeEpisodeId === remote.activeEpisodeId) return null;

  const remoteUpdatedAt = Math.trunc(Number(remote.lastUpdated) || 0);
  const remotePlaybackAt = Math.trunc(Number(remote.activePlaybackUpdatedAt) || remoteUpdatedAt);
  if (remotePlaybackAt <= (targetState.localPlaybackUpdatedAt || 0)) return null;

  const signature = `${remote.activeEpisodeId}:${remote.lastDeviceId}:${remotePlaybackAt}`;
  try {
    if (window.localStorage.getItem(getDismissedHandoffKey(uid)) === signature) return null;
  } catch {
    // Ignore storage errors.
  }

  const snapEp = snapshotToEpisode(remote.activeEpisodeSnapshot);
  const resolvedEp = targetState.episodes.find((e) => e.id === remote.activeEpisodeId) ?? snapEp;
  if (!resolvedEp) return null;

  const durationMs = Math.max(0, resolvedEp.fullDurationMs || 0);
  if (durationMs > 0 && posMs >= durationMs - 10_000) return null;

  return {
    episodeId: remote.activeEpisodeId,
    positionMs: posMs,
    updatedAtMs: remotePlaybackAt,
    deviceName: remote.lastDeviceName || 'Android',
    sourceDeviceId: remote.lastDeviceId,
    snapshotEpisode: snapEp,
  };
}

export async function hydrateChannelsEpisodes(
  channels: PodcastChannel[],
  ownerUid: string | null,
  currentEpisodes: PodcastEpisode[],
  hydratedFeeds: Set<string>,
  isStillOwner: () => boolean,
  onNewEpisodes: (eps: PodcastEpisode[]) => void
): Promise<void> {
  const missing = channels.filter((ch) => {
    if (!isSafeHttpUrl(ch.feedUrl)) return false;
    const key = `${ownerUid || 'guest'}::${normalizeFeedUrlKey(ch.feedUrl)}`;
    if (hydratedFeeds.has(key)) return false;
    return !currentEpisodes.some((ep) => isEpisodeFromSubscribedChannel([ch], ep));
  });
  if (missing.length === 0) return;

  const queue = missing.slice(0, 12);
  const workers = Array.from({ length: Math.min(3, queue.length) }, async () => {
    while (queue.length > 0) {
      const ch = queue.shift();
      if (!ch) break;
      const key = `${ownerUid || 'guest'}::${normalizeFeedUrlKey(ch.feedUrl)}`;
      hydratedFeeds.add(key);
      try {
        const parsed = await fetchAndParseRss(ch.feedUrl, {
          channelTitle: ch.title,
          author: ch.author,
          channelId: ch.id,
          country: ch.country,
          category: ch.category,
        });
        if (!isStillOwner()) return;
        const cleanEps = stripFictitiousEpisodes(parsed.episodes);
        if (cleanEps.length > 0) onNewEpisodes(cleanEps);
      } catch {
        // Keep silent during background hydration.
      }
    }
  });
  await Promise.all(workers);
}
