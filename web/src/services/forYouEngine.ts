import type { ForYouDurationFilter, PodcastChannel, PodcastEpisode } from '../types/models';
import {
  clamp01,
  normalizeShowKey,
  normalizeTextKey,
  type ForYouBehaviorProfile,
} from './forYouProfileStore';
import { isEpisodeFromSubscribedChannel, isFictitiousEpisode } from './subscriptionMatch';

export {
  clearGuestForYouStorage,
  learnBoostSimilar,
  learnOnDislike,
  learnOnLike,
  learnOnProgress,
  learnOnSubscribe,
  loadBehaviorProfile,
  loadCategoryOrder,
  mergeOrderedCategories,
  saveCategoryOrder,
  type ForYouBehaviorProfile,
} from './forYouProfileStore';

export type RecommendationSourceType = 'library' | 'lydracast' | 'external';

export interface ForYouRecommendation {
  episode: PodcastEpisode;
  category: string;
  score: number;
  sourceType: RecommendationSourceType;
  isExternalSource: boolean;
  recommendationReason: string;
  keyMomentMs: number;
}

export interface ForYouAiHook {
  episodeId: string;
  hookLine: string;
  keyPoints: string[];
  suggestedStartMs: number;
  fromCloudAi: boolean;
}

export function computeKeyMomentMs(ep: PodcastEpisode): number {
  const ch = ep.chapters?.find((c) => c.startTimeMs >= 15000);
  if (ch) return Math.min(86_400_000, ch.startTimeMs);
  const dur = Math.max(0, Math.min(86_400_000, ep.fullDurationMs || 0));
  if (dur <= 0) return 35_000;
  if (dur < 180_000) return Math.max(10_000, Math.round(dur * 0.15));
  if (dur < 900_000) return 45_000;
  return 90_000;
}

export function buildLocalAiHook(rec: ForYouRecommendation): ForYouAiHook {
  const cleanDesc = rec.episode.description.replace(/<[^>]*>/g, ' ').replace(/\s+/g, ' ').trim();
  const firstGood =
    cleanDesc.split(/(?<=[.!?])\s+/).find((s) => s.length >= 22) ||
    cleanDesc.slice(0, 180) ||
    `Episódio de ${rec.category} por ${rec.episode.creatorName}.`;
  const durMin =
    rec.episode.fullDurationMs > 0 ? Math.max(1, Math.round(rec.episode.fullDurationMs / 60000)) : 15;
  return {
    episodeId: rec.episode.id,
    hookLine: firstGood,
    keyPoints: [
      `Tema central: ${rec.category}`,
      `Duração estimada: ${durMin} min · ${rec.episode.language || 'PT'}`,
      rec.isExternalSource ? 'Descoberto fora do repositório LydraCast' : rec.recommendationReason,
    ],
    suggestedStartMs: rec.keyMomentMs,
    fromCloudAi: false,
  };
}

export function matchesDurationFilter(durationMs: number, filter: ForYouDurationFilter): boolean {
  if (filter === 'all') return true;
  if (!durationMs || durationMs <= 0) return filter === 'medium';
  const min = durationMs / 60000;
  if (filter === 'short') return min <= 15;
  if (filter === 'medium') return min > 15 && min <= 45;
  return min > 45;
}

export function matchesCategorySmart(
  itemCategory: string,
  filterCategory: string,
  secondaryText = ''
): boolean {
  if (!filterCategory || filterCategory.toLowerCase() === 'todos') return true;
  const target = normalizeTextKey(filterCategory);
  const primary = normalizeTextKey(itemCategory);
  const hay = `${primary} ${normalizeTextKey(secondaryText)}`;
  if (!target) return true;
  if (primary === target || primary.includes(target) || target.includes(primary)) return true;
  const tokens = target.split(' ').filter((w) => w.length >= 4);
  return tokens.length > 0 && tokens.some((tok) => hay.includes(tok));
}

function contextualBoost(category: string): number {
  const hour = new Date().getHours();
  const key = normalizeTextKey(category);
  if (hour >= 5 && hour <= 9 && (key.includes('notic') || key.includes('negoc') || key.includes('econom'))) {
    return 0.2;
  }
  if (hour >= 10 && hour <= 17 && (key.includes('tecnolog') || key.includes('cienc') || key.includes('educ') || key.includes('geopolit'))) {
    return 0.16;
  }
  if (hour >= 18 && hour <= 22 && (key.includes('cultur') || key.includes('music') || key.includes('relig') || key.includes('saud'))) {
    return 0.2;
  }
  return 0;
}

function freshnessScore(publishedAt?: string): number {
  if (!publishedAt) return 0.5;
  const ts = Date.parse(publishedAt);
  if (!Number.isFinite(ts) || ts <= 0) return 0.5;
  const ageHours = Math.max(0, (Date.now() - ts) / 3_600_000);
  return Math.max(0.08, Math.min(1, 1 / (1 + 0.014 * ageHours)));
}

export interface BuildFeedParams {
  localEpisodes: PodcastEpisode[];
  externalEpisodes: PodcastEpisode[];
  subscribedChannels: PodcastChannel[];
  completedIds: Set<string>;
  likedIds: Set<string>;
  profile: ForYouBehaviorProfile;
  categoryFilter: string;
  countryFilter: string;
  languageFilter: string;
  durationFilter: ForYouDurationFilter;
  getEffectiveCategory: (channelId: string, fallback: string) => string;
  refreshSalt?: number;
}

export function buildForYouFeed({
  localEpisodes,
  externalEpisodes,
  subscribedChannels,
  completedIds,
  likedIds,
  profile,
  categoryFilter,
  countryFilter,
  languageFilter,
  durationFilter,
  getEffectiveCategory,
  refreshSalt = 0,
}: BuildFeedParams): ForYouRecommendation[] {
  const blacklist = new Set(profile.blacklistedShows);
  const skipped = new Set(profile.skippedEpisodeIds);

  const scoreItem = (ep: PodcastEpisode, isExternal: boolean): ForYouRecommendation | null => {
    if (isFictitiousEpisode(ep)) return null;
    const showKey = normalizeShowKey(ep.feedUrl, ep.creatorName);
    if ((showKey && blacklist.has(showKey)) || skipped.has(ep.id)) return null;

    const category = getEffectiveCategory(ep.channelId, ep.topic || 'Geral');
    if (!matchesCategorySmart(category, categoryFilter, `${ep.title} ${ep.description}`)) return null;
    if (countryFilter !== 'Todos' && ep.country.toLowerCase() !== countryFilter.toLowerCase()) return null;
    if (
      languageFilter &&
      languageFilter !== 'Todas' &&
      languageFilter !== 'Todos' &&
      ep.language.toUpperCase() !== languageFilter.toUpperCase()
    ) {
      return null;
    }
    if (!matchesDurationFilter(ep.fullDurationMs, durationFilter)) return null;

    const isSub = isEpisodeFromSubscribedChannel(subscribedChannels, ep);
    if (completedIds.has(ep.id) && !isSub) return null;

    const freshness = freshnessScore(ep.publishedAt);
    const catWeight = profile.categoryWeights[category] ?? 0.5;
    const authWeight = showKey ? profile.authorWeights[showKey] ?? 0.5 : 0.5;
    const plays = showKey ? profile.playCount[showKey] ?? 0 : 0;
    const engagement = Math.min(1, Math.log(plays + 1) / Math.log(20));
    const jitter = refreshSalt > 0 ? ((ep.id.charCodeAt(0) + refreshSalt * 7) % 13) * 0.01 : 0;

    const score = clamp01(
      0.18 +
        freshness * 0.25 +
        (catWeight * 0.55 + authWeight * 0.45) * 0.3 +
        engagement * 0.12 +
        contextualBoost(category) +
        (isSub ? 0.22 : 0) +
        (likedIds.has(ep.id) ? 0.12 : 0) +
        jitter
    );

    const sourceType: RecommendationSourceType = isExternal ? 'external' : isSub ? 'library' : 'lydracast';
    const recommendationReason = isExternal
      ? `Fora do LydraCast · ${category}`
      : isSub
        ? 'Da tua Biblioteca'
        : freshness >= 0.7
          ? `Novo em ${category}`
          : catWeight >= 0.6
            ? `Combina com ${category}`
            : `Descobrir · ${category}`;

    return { episode: ep, category, score, sourceType, isExternalSource: isExternal, recommendationReason, keyMomentMs: computeKeyMomentMs(ep) };
  };

  const candidates = new Map<string, ForYouRecommendation>();
  localEpisodes.forEach((ep) => {
    const rec = scoreItem(ep, false);
    if (rec) candidates.set(rec.episode.id, rec);
  });
  externalEpisodes.forEach((ep) => {
    if (!candidates.has(ep.id)) {
      const rec = scoreItem(ep, true);
      if (rec) candidates.set(rec.episode.id, rec);
    }
  });

  const remaining = Array.from(candidates.values()).sort((a, b) => b.score - a.score);
  if (remaining.length <= 2) return remaining;

  const result: ForYouRecommendation[] = [];
  const recentShows: string[] = [];
  const recentCats: string[] = [];
  const showCounts = new Map<string, number>();

  const tryPick = (enforceCooldown: boolean, enforceCatCap: boolean): boolean => {
    for (let i = 0; i < remaining.length; i += 1) {
      const item = remaining[i];
      const sk = normalizeShowKey(item.episode.feedUrl, item.episode.creatorName);
      if (sk && recentShows[recentShows.length - 1] === sk) continue;
      if (enforceCooldown && sk) {
        if (recentShows.slice(-3).includes(sk)) continue;
        if ((showCounts.get(sk) ?? 0) >= 2 && remaining.length > 6) continue;
      }
      if (enforceCatCap && recentCats.slice(-8).filter((c) => c === item.category).length >= 3) continue;
      remaining.splice(i, 1);
      result.push(item);
      if (sk) {
        recentShows.push(sk);
        showCounts.set(sk, (showCounts.get(sk) ?? 0) + 1);
      }
      recentCats.push(item.category);
      return true;
    }
    return false;
  };

  while (remaining.length > 0) {
    if (!tryPick(true, true) && !tryPick(true, false) && !tryPick(false, false)) {
      result.push(...remaining);
      break;
    }
  }
  return result;
}
