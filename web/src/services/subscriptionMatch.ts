import type { PodcastChannel, PodcastEpisode, RadioStation } from '../types/models';

const GENERIC_CHANNEL_IDS = new Set([
  '',
  'podcast',
  'handoff',
  'unknown',
  'desconhecido',
  'external',
  'ext',
]);

export function normalizeFeedUrlKey(raw?: string | null): string {
  if (!raw) return '';
  const trimmed = raw.trim().toLowerCase();
  if (!trimmed.startsWith('http://') && !trimmed.startsWith('https://')) return '';
  return trimmed
    .replace(/^https?:\/\//, '')
    .replace(/^www\./, '')
    .replace(/\/+$/, '');
}

export function isGenericChannelId(id?: string | null): boolean {
  const clean = (id || '').trim().toLowerCase();
  if (GENERIC_CHANNEL_IDS.has(clean)) return true;
  if (/^ext-[a-z]{2,4}$/i.test(clean)) return true;
  return false;
}

export function isChannelSubscribed(
  subscribedChannels: PodcastChannel[],
  channel: Pick<PodcastChannel, 'id' | 'feedUrl'>
): boolean {
  const targetFeed = normalizeFeedUrlKey(channel.feedUrl);
  const targetId = (channel.id || '').trim();
  const hasSpecificId = !isGenericChannelId(targetId);

  return subscribedChannels.some((sub) => {
    const subFeed = normalizeFeedUrlKey(sub.feedUrl);
    if (targetFeed && subFeed) {
      if (targetFeed === subFeed) return true;
    }
    if (hasSpecificId && sub.id === targetId) {
      if (!targetFeed || !subFeed) return true;
    }
    return false;
  });
}

export function isEpisodeFromSubscribedChannel(
  subscribedChannels: PodcastChannel[],
  episode: Pick<PodcastEpisode, 'channelId' | 'feedUrl'>
): boolean {
  if (subscribedChannels.length === 0) return false;
  const epFeed = normalizeFeedUrlKey(episode.feedUrl);
  const epChannelId = (episode.channelId || '').trim();
  const hasSpecificId = !isGenericChannelId(epChannelId);

  return subscribedChannels.some((sub) => {
    const subFeed = normalizeFeedUrlKey(sub.feedUrl);
    if (epFeed && subFeed && epFeed === subFeed) return true;
    if (hasSpecificId && sub.id === epChannelId) {
      if (!epFeed || !subFeed || epFeed === subFeed) return true;
    }
    return false;
  });
}

export function isFictitiousEpisode(ep: Partial<PodcastEpisode>): boolean {
  const id = (ep.id || '').toLowerCase();
  const audio = (ep.audioUrl || '').toLowerCase();
  return id.startsWith('ep_seed_') || audio.includes('soundhelix.com');
}

export function sanitizeRemoteOrStoredArtwork(
  url?: string | null,
  fallback = ''
): string {
  const clean = (url || '').trim();
  if (!clean) return fallback;
  if (clean.toLowerCase().includes('picsum.photos')) return fallback;
  return clean;
}

export function stripFictitiousChannels(channels: PodcastChannel[]): PodcastChannel[] {
  return channels.map((ch) => ({
    ...ch,
    imageUrl: sanitizeRemoteOrStoredArtwork(ch.imageUrl, ''),
  }));
}

export function stripFictitiousRadios(radios: RadioStation[]): RadioStation[] {
  return radios.map((r) => ({
    ...r,
    imageUrl: sanitizeRemoteOrStoredArtwork(r.imageUrl, '/lydracast-icon.jpg'),
  }));
}

export function stripFictitiousEpisodes(episodes: PodcastEpisode[]): PodcastEpisode[] {
  return episodes
    .filter((ep) => !isFictitiousEpisode(ep))
    .map((ep) => ({
      ...ep,
      creatorAvatar: sanitizeRemoteOrStoredArtwork(ep.creatorAvatar, ''),
    }));
}
