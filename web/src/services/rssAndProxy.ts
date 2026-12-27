import type { EpisodeChapter, PodcastChannel, PodcastEpisode } from '../types/models';

const PROXY_BASE = (import.meta.env.VITE_CORS_PROXY_URL ?? '/api/proxy').replace(/\/$/, '');

export function isSafeHttpUrl(raw: string | undefined | null): boolean {
  if (!raw) return false;
  try {
    const parsed = new URL(raw.trim());
    if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') return false;
    const host = parsed.hostname.toLowerCase();
    if (
      host === 'localhost' ||
      host === '0.0.0.0' ||
      host === '::1' ||
      host.startsWith('127.') ||
      host.startsWith('10.') ||
      host.startsWith('192.168.') ||
      host.startsWith('169.254.') ||
      /^172\.(1[6-9]|2\d|3[01])\./.test(host) ||
      host.endsWith('.local')
    ) {
      return false;
    }
    return true;
  } catch {
    return false;
  }
}

export function buildProxyUrl(targetUrl: string): string {
  return `${PROXY_BASE}?url=${encodeURIComponent(targetUrl)}`;
}

export async function fetchWithCorsFallback(
  targetUrl: string,
  options?: { signal?: AbortSignal; forceProxy?: boolean }
): Promise<Response> {
  if (!isSafeHttpUrl(targetUrl)) {
    throw new Error('URL inválida ou não permitida.');
  }
  if (options?.forceProxy) {
    return fetch(buildProxyUrl(targetUrl), { signal: options?.signal });
  }
  try {
    const direct = await fetch(targetUrl, { signal: options?.signal });
    if (direct.ok) return direct;
  } catch {
    // Expected for CORS-restricted feeds/audio; retry via optional proxy endpoint.
  }
  try {
    const proxied = await fetch(buildProxyUrl(targetUrl), { signal: options?.signal });
    if (proxied.ok) return proxied;
  } catch {
    // Proxy unavailable (e.g. static Hosting / Spark plan).
  }
  throw new Error(
    'Este feed bloqueou o acesso direto do browser (CORS). Tente abrir diretamente ou usar um feed compatível.'
  );
}

export function stripHtmlToText(raw: string): string {
  if (!raw) return '';
  try {
    const doc = new DOMParser().parseFromString(raw, 'text/html');
    const blocks = doc.querySelectorAll('p, br, li, div');
    blocks.forEach((el) => {
      if (el.tagName === 'BR') el.replaceWith('\n');
    });
    return (doc.body.textContent ?? '')
      .replace(/\r/g, '')
      .replace(/[ \t]+\n/g, '\n')
      .replace(/\n{3,}/g, '\n\n')
      .trim();
  } catch {
    return raw.replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ').trim();
  }
}

export function parseDurationToMs(raw: string | null | undefined): number {
  if (!raw) return 0;
  const trimmed = raw.trim();
  if (/^\d+$/.test(trimmed)) return Number(trimmed) * 1000;
  const parts = trimmed.split(':').map((p) => Number(p) || 0);
  if (parts.length === 3) return (parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000;
  if (parts.length === 2) return (parts[0] * 60 + parts[1]) * 1000;
  return 0;
}

export function formatDurationMs(ms: number): string {
  const totalSec = Math.max(0, Math.floor(ms / 1000));
  const h = Math.floor(totalSec / 3600);
  const m = Math.floor((totalSec % 3600) / 60);
  const s = totalSec % 60;
  if (h > 0) return `${h}:${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
  return `${m}:${String(s).padStart(2, '0')}`;
}

export function parseChaptersFromDescription(description: string): EpisodeChapter[] {
  const chapters: EpisodeChapter[] = [];
  const regex = /(?:^|\n)\s*(?:\[?(\d{1,2}:)?(\d{1,2}):(\d{2})\]?)\s*[-–—:]?\s*([^\n]{2,90})/g;
  let match: RegExpExecArray | null;
  while ((match = regex.exec(description)) !== null) {
    const h = match[1] ? Number(match[1].replace(':', '')) : 0;
    const m = Number(match[2]) || 0;
    const s = Number(match[3]) || 0;
    const title = match[4].trim();
    if (!title) continue;
    chapters.push({ title, startTimeMs: (h * 3600 + m * 60 + s) * 1000 });
  }
  return chapters.slice(0, 20);
}

function stableHash(input: string): string {
  let hash = 2166136261;
  for (let i = 0; i < input.length; i += 1) {
    hash ^= input.charCodeAt(i);
    hash = Math.imul(hash, 16777619);
  }
  return (hash >>> 0).toString(36);
}

function getTagText(parent: Element | Document, names: string[]): string {
  for (const name of names) {
    const el = parent.getElementsByTagName(name)[0];
    if (el?.textContent?.trim()) return el.textContent.trim();
  }
  return '';
}

export interface ParsedFeedResult {
  channel: PodcastChannel;
  episodes: PodcastEpisode[];
}

export function parseRssFeed(
  xmlText: string,
  feedUrl: string,
  defaults?: { country?: string; category?: string }
): ParsedFeedResult {
  const parser = new DOMParser();
  const doc = parser.parseFromString(xmlText, 'application/xml');
  if (doc.querySelector('parsererror')) {
    throw new Error('O feed RSS não está em formato XML válido.');
  }
  const channelEl = doc.getElementsByTagName('channel')[0];
  if (!channelEl) {
    throw new Error('Estrutura de canal RSS não encontrada.');
  }

  const title = getTagText(channelEl, ['title']) || 'Podcast sem título';
  const author = getTagText(channelEl, ['itunes:author', 'author']) || title;
  const language = (getTagText(channelEl, ['language']) || 'pt').slice(0, 2).toUpperCase();
  const desc = stripHtmlToText(getTagText(channelEl, ['description', 'itunes:summary']));

  const itunesImg = channelEl.getElementsByTagName('itunes:image')[0]?.getAttribute('href') ?? '';
  const rssImg = getTagText(channelEl.getElementsByTagName('image')[0] ?? channelEl, ['url']);
  const imageUrl = isSafeHttpUrl(itunesImg) ? itunesImg : isSafeHttpUrl(rssImg) ? rssImg : '/lydracast-icon.jpg';

  const catEl = channelEl.getElementsByTagName('itunes:category')[0];
  const category = defaults?.category || catEl?.getAttribute('text')?.trim() || 'Notícias';
  const country = defaults?.country || (language === 'PT' ? 'Portugal' : 'Internacional');
  const channelId = `rss-${stableHash(feedUrl)}`;

  const items = Array.from(channelEl.getElementsByTagName('item')).slice(0, 30);
  const episodes: PodcastEpisode[] = items
    .map((item, idx) => {
      const enclosure = item.getElementsByTagName('enclosure')[0];
      const audioUrl = enclosure?.getAttribute('url')?.trim() ?? '';
      if (!isSafeHttpUrl(audioUrl)) return null;

      const guid = getTagText(item, ['guid']) || `${feedUrl}#${idx}`;
      const epTitle = getTagText(item, ['title']) || `Episódio ${idx + 1}`;
      const rawDesc =
        getTagText(item, ['content:encoded', 'description', 'itunes:summary']) || '';
      const cleanDesc = stripHtmlToText(rawDesc);
      const rawDuration = getTagText(item, ['itunes:duration']);
      const durationMs = parseDurationToMs(rawDuration) || 1800000;
      const pubDate = getTagText(item, ['pubDate']);
      const epImg = item.getElementsByTagName('itunes:image')[0]?.getAttribute('href') ?? '';

      const transcriptEl = item.getElementsByTagName('podcast:transcript')[0];
      const transcriptUrl = transcriptEl?.getAttribute('url')?.trim();
      const transcriptType = transcriptEl?.getAttribute('type')?.trim();

      const chaptersEl = item.getElementsByTagName('podcast:chapters')[0];
      const chaptersUrl = chaptersEl?.getAttribute('url')?.trim();
      const descChapters = parseChaptersFromDescription(cleanDesc);

      const ep: PodcastEpisode = {
        id: `ep-${stableHash(guid)}`,
        title: epTitle,
        description: cleanDesc,
        creatorName: author,
        creatorAvatar: isSafeHttpUrl(epImg) ? epImg : imageUrl,
        channelId,
        feedUrl,
        topic: category,
        language,
        country,
        audioUrl,
        fullDuration: formatDurationMs(durationMs),
        fullDurationMs: durationMs,
        publishedAt: pubDate || undefined,
        transcriptUrl: isSafeHttpUrl(transcriptUrl) ? transcriptUrl : undefined,
        transcriptType: transcriptType || undefined,
        chaptersUrl: isSafeHttpUrl(chaptersUrl) ? chaptersUrl : undefined,
        chapters: descChapters.length > 0 ? descChapters : undefined,
      };
      return ep;
    })
    .filter((item): item is PodcastEpisode => item !== null);

  return {
    channel: {
      id: channelId,
      title,
      author,
      feedUrl,
      imageUrl,
      category,
      language,
      country,
      description: desc,
    },
    episodes,
  };
}

const RSS_CACHE_PREFIX = 'lydra_rss_cache_v1:';
const RSS_CACHE_TTL_MS = 30 * 60 * 1000;

export function clearRssCache(): number {
  let cleared = 0;
  try {
    const keys: string[] = [];
    for (let i = 0; i < window.localStorage.length; i += 1) {
      const k = window.localStorage.key(i);
      if (k && k.startsWith(RSS_CACHE_PREFIX)) keys.push(k);
    }
    keys.forEach((k) => {
      window.localStorage.removeItem(k);
      cleared += 1;
    });
  } catch {
    // Ignore storage access errors.
  }
  return cleared;
}

export async function fetchAndParseRss(
  feedUrl: string,
  defaults?: { country?: string; category?: string; forceRefresh?: boolean }
): Promise<ParsedFeedResult> {
  const cacheKey = `${RSS_CACHE_PREFIX}${feedUrl}`;
  if (!defaults?.forceRefresh) {
    try {
      const raw = window.localStorage.getItem(cacheKey);
      if (raw) {
        const cached = JSON.parse(raw) as { ts: number; data: ParsedFeedResult };
        if (Date.now() - cached.ts < RSS_CACHE_TTL_MS && cached.data?.channel) {
          return cached.data;
        }
      }
    } catch {
      // Ignore corrupt cache entries.
    }
  }
  const res = await fetchWithCorsFallback(feedUrl);
  if (!res.ok) throw new Error(`Não foi possível carregar o feed (HTTP ${res.status}).`);
  const xml = await res.text();
  const parsed = parseRssFeed(xml, feedUrl, defaults);
  try {
    window.localStorage.setItem(cacheKey, JSON.stringify({ ts: Date.now(), data: parsed }));
  } catch {
    // Ignore quota errors while still returning parsed episodes.
  }
  return parsed;
}

export async function fetchExternalChaptersJson(url: string): Promise<EpisodeChapter[]> {
  if (!isSafeHttpUrl(url)) return [];
  const res = await fetchWithCorsFallback(url);
  if (!res.ok) return [];
  const json = (await res.json()) as {
    chapters?: Array<{ title?: string; startTime?: number; endTime?: number }>;
  };
  if (!Array.isArray(json.chapters)) return [];
  return json.chapters
    .filter((c) => typeof c.title === 'string' && c.title.trim())
    .map((c) => ({
      title: c.title!.trim(),
      startTimeMs: Math.max(0, Math.round((Number(c.startTime) || 0) * 1000)),
      endTimeMs: typeof c.endTime === 'number' ? Math.round(c.endTime * 1000) : undefined,
    }));
}
