import type { PodcastEpisode } from '../types/models';
import {
  formatDurationMs,
  isSafeHttpUrl,
  parseChaptersFromDescription,
  parseDurationToMs,
  stripHtmlToText,
  type ParsedFeedResult,
} from './rssAndProxy';

interface Rss2JsonResponse {
  status?: string;
  feed?: {
    title?: string;
    author?: string;
    description?: string;
    image?: string;
  };
  items?: Array<{
    title?: string;
    pubDate?: string;
    guid?: string;
    description?: string;
    content?: string;
    thumbnail?: string;
    enclosure?: {
      link?: string;
      type?: string;
      duration?: number | string;
    };
  }>;
}

interface ItunesLookupEntry {
  collectionName?: string;
  artistName?: string;
  feedUrl?: string;
  artworkUrl600?: string;
  artworkUrl100?: string;
}

const RESOLVED_FEED_CACHE_PREFIX = 'lydra_resolved_feed_v1:';

function stableHash(input: string): string {
  let hash = 2166136261;
  for (let i = 0; i < input.length; i += 1) {
    hash ^= input.charCodeAt(i);
    hash = Math.imul(hash, 16777619);
  }
  return (hash >>> 0).toString(36);
}

export function getCachedResolvedFeedUrl(rawFeedUrl: string): string | null {
  try {
    const val = window.localStorage.getItem(`${RESOLVED_FEED_CACHE_PREFIX}${rawFeedUrl.trim()}`);
    return val && isSafeHttpUrl(val) ? val : null;
  } catch {
    return null;
  }
}

export function saveCachedResolvedFeedUrl(rawFeedUrl: string, resolvedUrl: string): void {
  if (!isSafeHttpUrl(resolvedUrl) || rawFeedUrl.trim() === resolvedUrl.trim()) return;
  try {
    window.localStorage.setItem(`${RESOLVED_FEED_CACHE_PREFIX}${rawFeedUrl.trim()}`, resolvedUrl.trim());
  } catch {
    // Ignore storage quota errors.
  }
}

export function extractAlternateRssFromHtml(html: string, baseUrl: string): string | null {
  if (!html || !html.includes('<')) return null;
  try {
    const doc = new DOMParser().parseFromString(html, 'text/html');
    const links = Array.from(doc.querySelectorAll('link[rel~="alternate"]'));
    for (const link of links) {
      const type = (link.getAttribute('type') || '').toLowerCase();
      if (type.includes('rss') || type.includes('atom') || type.includes('xml')) {
        const href = link.getAttribute('href')?.trim();
        if (!href) continue;
        const abs = new URL(href, baseUrl).toString();
        if (isSafeHttpUrl(abs)) return abs;
      }
    }
  } catch {
    // Ignore parse failures.
  }
  return null;
}

export async function fetchViaRss2Json(
  feedUrl: string,
  defaults?: { country?: string; category?: string }
): Promise<ParsedFeedResult | null> {
  if (!isSafeHttpUrl(feedUrl)) return null;
  try {
    const api = `https://api.rss2json.com/v1/api.json?rss_url=${encodeURIComponent(feedUrl)}`;
    const res = await fetch(api, { signal: AbortSignal.timeout(9000) });
    if (!res.ok) return null;
    const json = (await res.json()) as Rss2JsonResponse;
    if (json.status !== 'ok' || !Array.isArray(json.items)) return null;

    const channelId = `rss-${stableHash(feedUrl)}`;
    const title = (json.feed?.title || 'Podcast').trim();
    const author = (json.feed?.author || title).trim();
    const imageUrl = isSafeHttpUrl(json.feed?.image)
      ? json.feed!.image!.trim()
      : '/lydracast-icon.jpg';
    const category = defaults?.category || 'Notícias';
    const country = defaults?.country || 'Internacional';

    const episodes: PodcastEpisode[] = json.items
      .map((item, idx) => {
        const audioUrl = item.enclosure?.link?.trim() || '';
        if (!isSafeHttpUrl(audioUrl)) return null;
        const rawDur = item.enclosure?.duration;
        const durationMs =
          typeof rawDur === 'number' && rawDur > 0
            ? rawDur * 1000
            : parseDurationToMs(String(rawDur ?? '')) || 1800000;
        const cleanDesc = stripHtmlToText(item.content || item.description || '');
        const chapters = parseChaptersFromDescription(cleanDesc);
        const epImg = isSafeHttpUrl(item.thumbnail) ? item.thumbnail!.trim() : imageUrl;

        const ep: PodcastEpisode = {
          id: `ep-${stableHash(item.guid || `${feedUrl}#${idx}`)}`,
          title: (item.title || `Episódio ${idx + 1}`).trim(),
          description: cleanDesc,
          creatorName: author,
          creatorAvatar: epImg,
          channelId,
          feedUrl,
          topic: category,
          language: country === 'Portugal' || country === 'Brasil' || country === 'Angola' ? 'PT' : 'EN',
          country,
          audioUrl,
          fullDuration: formatDurationMs(durationMs),
          fullDurationMs: durationMs,
          publishedAt: item.pubDate || undefined,
          chapters: chapters.length > 0 ? chapters : undefined,
        };
        return ep;
      })
      .filter((item): item is PodcastEpisode => item !== null);

    if (episodes.length === 0) return null;
    return {
      channel: {
        id: channelId,
        title,
        author,
        feedUrl,
        imageUrl,
        category,
        language: country === 'Portugal' || country === 'Brasil' || country === 'Angola' ? 'PT' : 'EN',
        country,
        description: stripHtmlToText(json.feed?.description || ''),
      },
      episodes,
    };
  } catch {
    return null;
  }
}

function normalizeMatchText(raw: string): string {
  return raw
    .toLowerCase()
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/[^a-z0-9]/g, '');
}

export async function findAlternateAppleMatch(
  title: string,
  author?: string,
  excludedFeedUrl?: string
): Promise<{ feedUrl?: string; imageUrl?: string } | null> {
  const term = `${title} ${author || ''}`.trim();
  if (term.length < 2) return null;
  const targetNorm = normalizeMatchText(title);
  const authorNorm = normalizeMatchText(author || '');

  for (const cc of ['PT', 'BR', 'US']) {
    try {
      const url = `https://itunes.apple.com/search?media=podcast&entity=podcast&country=${cc}&limit=6&term=${encodeURIComponent(
        title.trim()
      )}`;
      const res = await fetch(url, { signal: AbortSignal.timeout(7000) });
      if (!res.ok) continue;
      const json = (await res.json()) as { results?: ItunesLookupEntry[] };
      const list = Array.isArray(json.results) ? json.results : [];
      const best = list.find((entry) => {
        const cNorm = normalizeMatchText(entry.collectionName || '');
        const aNorm = normalizeMatchText(entry.artistName || '');
        const titleHit =
          Boolean(targetNorm) &&
          (cNorm === targetNorm || cNorm.includes(targetNorm) || targetNorm.includes(cNorm));
        const authorHit =
          Boolean(authorNorm) && (aNorm.includes(authorNorm) || authorNorm.includes(aNorm));
        return titleHit || authorHit;
      }) || list[0];

      if (!best) continue;
      const feedUrl =
        best.feedUrl && isSafeHttpUrl(best.feedUrl) && best.feedUrl !== excludedFeedUrl
          ? best.feedUrl.trim()
          : undefined;
      const imageUrl = best.artworkUrl600 || best.artworkUrl100;
      return {
        feedUrl,
        imageUrl: imageUrl && isSafeHttpUrl(imageUrl) ? imageUrl : undefined,
      };
    } catch {
      // Try next Apple storefront.
    }
  }
  return null;
}
