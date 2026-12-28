import type { PodcastEpisode } from '../types/models';
import type { ForYouAiHook, ForYouRecommendation } from './forYouEngine';
import { buildLocalAiHook } from './forYouEngine';
import { generateEpisodeAiHook } from './byokAiClient';
import { hasAnyByokKey } from './byokVault';
import { fetchWithCorsFallback, formatDurationMs, isSafeHttpUrl } from './rssAndProxy';

interface AppleEpisodeResult {
  trackId?: number;
  collectionId?: number;
  trackName?: string;
  collectionName?: string;
  artistName?: string;
  description?: string;
  episodeUrl?: string;
  previewUrl?: string;
  feedUrl?: string;
  artworkUrl600?: string;
  artworkUrl160?: string;
  artworkUrl100?: string;
  trackTimeMillis?: number;
  releaseDate?: string;
  primaryGenreName?: string;
}

const COUNTRY_CODE_MAP: Record<string, { code: string; label: string; lang: string }> = {
  Portugal: { code: 'PT', label: 'Portugal', lang: 'PT' },
  Angola: { code: 'PT', label: 'Angola', lang: 'PT' },
  PALOP: { code: 'PT', label: 'PALOP', lang: 'PT' },
  Brasil: { code: 'BR', label: 'Brasil', lang: 'PT' },
  Internacional: { code: 'US', label: 'Internacional', lang: 'EN' },
};

function buildSearchTerm(category: string, language: string): string {
  const cat = !category || category === 'Todos' ? '' : category;
  if (language === 'EN') return cat ? `${cat} podcast` : 'science culture news podcast';
  if (language === 'FR') return cat ? `${cat} podcast francais` : 'actualites culture podcast';
  return cat ? `${cat} podcast` : 'noticias tecnologia cultura podcast';
}

function resolveCountryTargets(
  countryFilter: string,
  languageFilter: string
): Array<{ store: string; countryLabel: string; lang: string }> {
  if (countryFilter !== 'Todos' && COUNTRY_CODE_MAP[countryFilter]) {
    const m = COUNTRY_CODE_MAP[countryFilter];
    const lang = languageFilter && languageFilter !== 'Todas' ? languageFilter : m.lang;
    return [{ store: m.code, countryLabel: m.label, lang }];
  }
  if (languageFilter === 'EN') return [{ store: 'US', countryLabel: 'Internacional', lang: 'EN' }];
  if (languageFilter === 'FR') return [{ store: 'FR', countryLabel: 'Internacional', lang: 'FR' }];
  if (languageFilter === 'PT') {
    return [
      { store: 'PT', countryLabel: 'Portugal', lang: 'PT' },
      { store: 'BR', countryLabel: 'Brasil', lang: 'PT' },
    ];
  }
  return [
    { store: 'PT', countryLabel: 'Portugal', lang: 'PT' },
    { store: 'US', countryLabel: 'Internacional', lang: 'EN' },
  ];
}

function stableExternalId(seed: string): string {
  let h = 2166136261;
  for (let i = 0; i < seed.length; i += 1) {
    h ^= seed.charCodeAt(i);
    h = Math.imul(h, 16777619);
  }
  return `ext-${(h >>> 0).toString(36)}`;
}

export async function searchExternalForYouEpisodes(params: {
  category: string;
  country: string;
  language: string;
  limit?: number;
}): Promise<PodcastEpisode[]> {
  const targets = resolveCountryTargets(params.country, params.language);
  const limitPerStore = Math.max(6, Math.ceil((params.limit ?? 14) / targets.length));

  const batches = await Promise.all(
    targets.map(async (target) => {
      try {
        const term = buildSearchTerm(params.category, target.lang);
        const url = `https://itunes.apple.com/search?media=podcast&entity=podcastEpisode&country=${encodeURIComponent(
          target.store
        )}&limit=${limitPerStore}&term=${encodeURIComponent(term)}`;
        const res = await fetchWithCorsFallback(url);
        if (!res.ok) return [] as PodcastEpisode[];
        const json = (await res.json()) as { results?: AppleEpisodeResult[] };
        const items = Array.isArray(json.results) ? json.results : [];
        return items
          .map((item): PodcastEpisode | null => {
            const audioUrl = (item.episodeUrl || item.previewUrl || '').trim();
            if (!isSafeHttpUrl(audioUrl)) return null;
            const title = (item.trackName || item.collectionName || '').trim();
            if (!title) return null;
            const collectionId = item.collectionId || 0;
            const feedUrl =
              item.feedUrl && isSafeHttpUrl(item.feedUrl)
                ? item.feedUrl.trim()
                : collectionId > 0
                  ? `https://podcasts.apple.com/podcast/id${collectionId}`
                  : '';
            const artwork = item.artworkUrl600 || item.artworkUrl160 || item.artworkUrl100 || '';
            const durMs = Math.max(
              120_000,
              Math.min(86_400_000, Number(item.trackTimeMillis) || 900_000)
            );
            const topic =
              params.category && params.category !== 'Todos'
                ? params.category
                : (item.primaryGenreName || 'Podcast').trim();
            const creatorName = (item.artistName || item.collectionName || 'Podcast Externo').trim();

            return {
              id: item.trackId ? `ext_apple_${item.trackId}` : `ext_apple_${title.length}_${durMs}`,
              title,
              description: (item.description || item.collectionName || title)
                .replace(/<[^>]*>/g, ' ')
                .replace(/\s+/g, ' ')
                .trim()
                .slice(0, 500),
              creatorName,
              creatorAvatar: isSafeHttpUrl(artwork) ? artwork : '/lydracast-icon.jpg',
              channelId: collectionId
                ? `apple-${collectionId}`
                : stableExternalId(`${feedUrl}|${creatorName}|${title}`),
              feedUrl,
              topic,
              language: target.lang,
              country: target.countryLabel,
              audioUrl,
              fullDuration: formatDurationMs(durMs),
              fullDurationMs: durMs,
              publishedAt: item.releaseDate ? item.releaseDate.slice(0, 10) : undefined,
            };
          })
          .filter((ep): ep is PodcastEpisode => ep !== null);
      } catch {
        return [] as PodcastEpisode[];
      }
    })
  );

  const seenAudio = new Set<string>();
  const out: PodcastEpisode[] = [];
  for (const ep of batches.flat()) {
    const audioKey = ep.audioUrl.split('?')[0].toLowerCase();
    if (seenAudio.has(audioKey)) continue;
    seenAudio.add(audioKey);
    out.push(ep);
  }
  return out;
}

export async function generateForYouHook(rec: ForYouRecommendation): Promise<ForYouAiHook> {
  const local = buildLocalAiHook(rec);
  if (!hasAnyByokKey()) return local;
  try {
    const cloud = await generateEpisodeAiHook(rec.episode);
    if (!cloud) return local;
    return {
      episodeId: rec.episode.id,
      hookLine: cloud.hookLine,
      keyPoints: cloud.keyPoints.length > 0 ? cloud.keyPoints : local.keyPoints,
      suggestedStartMs:
        rec.episode.chapters && rec.episode.chapters.length > 0
          ? rec.keyMomentMs
          : cloud.skipIntroSeconds * 1000,
      fromCloudAi: true,
    };
  } catch {
    return local;
  }
}
