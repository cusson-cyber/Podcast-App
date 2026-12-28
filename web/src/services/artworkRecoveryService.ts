import { isSafeHttpUrl } from './rssAndProxy';
import { findAlternateAppleMatch } from './rssFallbacks';

const ARTWORK_CACHE_KEY = 'lydra_artwork_cache_v1';
const CACHE_TTL_MS = 7 * 24 * 60 * 60 * 1000;
const FALLBACK_ICON = '/lydracast-icon.jpg';

interface CachedArtworkEntry {
  url: string;
  ts: number;
}

const memoryCache = new Map<string, string>();
const inFlightLookups = new Map<string, Promise<string | null>>();

let activeLookups = 0;
const pendingQueue: Array<() => void> = [];

function runQueued<T>(task: () => Promise<T>): Promise<T> {
  return new Promise((resolve, reject) => {
    const start = () => {
      activeLookups += 1;
      task()
        .then(resolve, reject)
        .finally(() => {
          activeLookups = Math.max(0, activeLookups - 1);
          const next = pendingQueue.shift();
          if (next) next();
        });
    };
    if (activeLookups < 4) start();
    else pendingQueue.push(start);
  });
}

function loadStore(): Record<string, CachedArtworkEntry> {
  try {
    const raw = window.localStorage.getItem(ARTWORK_CACHE_KEY);
    if (!raw) return {};
    const parsed = JSON.parse(raw) as Record<string, CachedArtworkEntry>;
    return parsed && typeof parsed === 'object' ? parsed : {};
  } catch {
    return {};
  }
}

function writeStore(key: string, url: string): void {
  try {
    const store = loadStore();
    const keys = Object.keys(store);
    if (keys.length > 420) {
      keys
        .sort((a, b) => (store[a]?.ts || 0) - (store[b]?.ts || 0))
        .slice(0, 80)
        .forEach((k) => delete store[k]);
    }
    store[key] = { url, ts: Date.now() };
    window.localStorage.setItem(ARTWORK_CACHE_KEY, JSON.stringify(store));
  } catch {
    // Ignore storage quota errors.
  }
}

export function isPlaceholderArtwork(url?: string | null): boolean {
  if (!url) return true;
  const trimmed = url.trim().toLowerCase();
  return !trimmed || trimmed === '/lydracast-icon.jpg' || trimmed === '/icon.svg';
}

export function normalizeArtworkUrl(raw?: string | null): string {
  if (!raw) return FALLBACK_ICON;
  const trimmed = raw.trim();
  if (isPlaceholderArtwork(trimmed)) return FALLBACK_ICON;

  // Rewrite Google Drive share links into direct CDN image endpoints.
  const driveFileMatch = trimmed.match(/drive\.google\.com\/file\/d\/([a-zA-Z0-9_-]+)/i);
  const driveIdParam = trimmed.match(/drive\.google\.com\/(?:open|uc)\?[^#]*id=([a-zA-Z0-9_-]+)/i);
  const driveId = driveFileMatch?.[1] || driveIdParam?.[1];
  if (driveId) {
    return `https://lh3.googleusercontent.com/d/${driveId}=s600`;
  }

  if (!isSafeHttpUrl(trimmed)) return FALLBACK_ICON;
  if (trimmed.startsWith('http://')) {
    return `https://${trimmed.slice(7)}`;
  }
  return trimmed;
}

export function buildImageProxyFallbackUrl(rawUrl: string): string | null {
  const cleaned = rawUrl.trim();
  if (!isSafeHttpUrl(cleaned)) return null;
  if (cleaned.includes('wsrv.nl') || cleaned.includes('lh3.googleusercontent.com')) return null;
  return `https://wsrv.nl/?url=${encodeURIComponent(cleaned)}&w=480&h=480&fit=cover&n=-1`;
}

export function buildArtworkCacheKey(feedUrl?: string, title?: string): string {
  if (feedUrl && isSafeHttpUrl(feedUrl)) {
    return `feed:${feedUrl.trim().toLowerCase().replace(/^https?:\/\//, '').replace(/\/+$/, '')}`;
  }
  return `title:${(title || '').trim().toLowerCase()}`;
}

export function getCachedRecoveredArtwork(feedUrl?: string, title?: string): string | null {
  const key = buildArtworkCacheKey(feedUrl, title);
  if (!key || key === 'title:') return null;
  const mem = memoryCache.get(key);
  if (mem) return mem;
  const store = loadStore();
  const entry = store[key];
  if (entry && entry.url && Date.now() - entry.ts < CACHE_TTL_MS) {
    memoryCache.set(key, entry.url);
    return entry.url;
  }
  return null;
}

export function cacheRecoveredArtwork(feedUrl: string | undefined, title: string | undefined, url: string): void {
  const norm = normalizeArtworkUrl(url);
  if (isPlaceholderArtwork(norm)) return;
  const key = buildArtworkCacheKey(feedUrl, title);
  if (!key || key === 'title:') return;
  memoryCache.set(key, norm);
  writeStore(key, norm);
}

export async function recoverPodcastArtwork(params: {
  title?: string;
  author?: string;
  feedUrl?: string;
}): Promise<string | null> {
  const cached = getCachedRecoveredArtwork(params.feedUrl, params.title);
  if (cached) return cached;

  const key = buildArtworkCacheKey(params.feedUrl, params.title);
  if (!key || key === 'title:') return null;

  const existing = inFlightLookups.get(key);
  if (existing) return existing;

  const promise = runQueued(async () => {
    const queryTitle = (params.title || '').trim();
    if (queryTitle && queryTitle.toLowerCase() !== 'podcast') {
      const apple = await findAlternateAppleMatch(queryTitle, params.author);
      if (apple?.imageUrl) {
        const clean = normalizeArtworkUrl(apple.imageUrl);
        if (!isPlaceholderArtwork(clean)) {
          cacheRecoveredArtwork(params.feedUrl, params.title, clean);
          return clean;
        }
      }
    }
    return null;
  }).finally(() => {
    inFlightLookups.delete(key);
  });

  inFlightLookups.set(key, promise);
  return promise;
}
