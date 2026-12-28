import type { PodcastChannel, PodcastEpisode } from '../types/models';

export interface ForYouBehaviorProfile {
  categoryWeights: Record<string, number>;
  authorWeights: Record<string, number>;
  playCount: Record<string, number>;
  blacklistedShows: string[];
  skippedEpisodeIds: string[];
  completedEpisodeIds: string[];
  likedEpisodeIds: string[];
  sessionCount: number;
  lastActiveMs: number;
}

const BEHAVIOR_STORAGE_PREFIX = 'lydra_foryou_profile_v2_';
const CATEGORY_ORDER_STORAGE_PREFIX = 'lydra_foryou_cat_order_v2_';

function getBehaviorKey(uid?: string | null): string {
  return `${BEHAVIOR_STORAGE_PREFIX}${uid || 'guest'}`;
}

function getCatOrderKey(uid?: string | null): string {
  return `${CATEGORY_ORDER_STORAGE_PREFIX}${uid || 'guest'}`;
}

const DEFAULT_PROFILE: ForYouBehaviorProfile = {
  categoryWeights: {},
  authorWeights: {},
  playCount: {},
  blacklistedShows: [],
  skippedEpisodeIds: [],
  completedEpisodeIds: [],
  likedEpisodeIds: [],
  sessionCount: 0,
  lastActiveMs: 0,
};

export function clamp01(n: number): number {
  return Math.max(0, Math.min(1, n));
}

export function normalizeTextKey(raw: string): string {
  return raw
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .replace(/[^a-z0-9\s-]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

export function normalizeShowKey(feedUrl?: string, author?: string): string {
  const cleanFeed = (feedUrl || '').trim().toLowerCase().replace(/\/+$/, '');
  if (cleanFeed) return `url:${cleanFeed}`;
  const cleanAuth = normalizeTextKey(author || '');
  return cleanAuth && !['autor', 'podcast', 'unknown', 'desconhecido'].includes(cleanAuth)
    ? `author:${cleanAuth}`
    : '';
}

export function loadBehaviorProfile(uid?: string | null): ForYouBehaviorProfile {
  try {
    const raw = window.localStorage.getItem(getBehaviorKey(uid));
    if (!raw) return { ...DEFAULT_PROFILE };
    const parsed = JSON.parse(raw) as Partial<ForYouBehaviorProfile>;
    return {
      ...DEFAULT_PROFILE,
      ...parsed,
      categoryWeights: parsed.categoryWeights ?? {},
      authorWeights: parsed.authorWeights ?? {},
      playCount: parsed.playCount ?? {},
      blacklistedShows: Array.isArray(parsed.blacklistedShows) ? parsed.blacklistedShows : [],
      skippedEpisodeIds: Array.isArray(parsed.skippedEpisodeIds) ? parsed.skippedEpisodeIds : [],
      completedEpisodeIds: Array.isArray(parsed.completedEpisodeIds) ? parsed.completedEpisodeIds : [],
      likedEpisodeIds: Array.isArray(parsed.likedEpisodeIds) ? parsed.likedEpisodeIds : [],
    };
  } catch {
    return { ...DEFAULT_PROFILE };
  }
}

export function saveBehaviorProfile(
  profile: ForYouBehaviorProfile,
  uid?: string | null
): void {
  try {
    window.localStorage.setItem(getBehaviorKey(uid), JSON.stringify(profile));
  } catch {
    // Ignore storage quota issues.
  }
}

export function loadCategoryOrder(uid?: string | null): string[] {
  try {
    const raw = window.localStorage.getItem(getCatOrderKey(uid));
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed.filter((x): x is string => typeof x === 'string') : [];
  } catch {
    return [];
  }
}

export function saveCategoryOrder(order: string[], uid?: string | null): void {
  try {
    window.localStorage.setItem(getCatOrderKey(uid), JSON.stringify(order));
  } catch {
    // Ignore storage quota issues.
  }
}

export function clearGuestForYouStorage(): void {
  try {
    window.localStorage.removeItem(getBehaviorKey(null));
    window.localStorage.removeItem(getCatOrderKey(null));
    window.localStorage.removeItem('lydra_foryou_profile_v1');
    window.localStorage.removeItem('lydra_foryou_cat_order_v1');
  } catch {
    // Ignore storage issues.
  }
}

export function mergeOrderedCategories(base: string[], customOrder: string[]): string[] {
  const clean = Array.from(new Set(base.map((c) => c.trim()).filter(Boolean)));
  const withoutAll = clean.filter((c) => c.toLowerCase() !== 'todos');
  if (customOrder.length === 0) return ['Todos', ...withoutAll];
  const orderMap = new Map<string, number>();
  customOrder.forEach((cat, idx) => orderMap.set(cat.toLowerCase(), idx));
  const sorted = [...withoutAll].sort((a, b) => {
    const ia = orderMap.get(a.toLowerCase()) ?? Number.MAX_SAFE_INTEGER;
    const ib = orderMap.get(b.toLowerCase()) ?? Number.MAX_SAFE_INTEGER;
    return ia !== ib ? ia - ib : withoutAll.indexOf(a) - withoutAll.indexOf(b);
  });
  return ['Todos', ...sorted];
}

function updateWeights(
  profile: ForYouBehaviorProfile,
  category: string,
  showKey: string,
  catDelta: number,
  authDelta: number
) {
  return {
    categoryWeights: {
      ...profile.categoryWeights,
      [category]: clamp01((profile.categoryWeights[category] ?? 0.5) + catDelta),
    },
    authorWeights: showKey
      ? {
          ...profile.authorWeights,
          [showKey]: clamp01((profile.authorWeights[showKey] ?? 0.5) + authDelta),
        }
      : profile.authorWeights,
  };
}

export function learnOnLike(
  profile: ForYouBehaviorProfile,
  ep: PodcastEpisode,
  category: string,
  uid?: string | null
): ForYouBehaviorProfile {
  const sk = normalizeShowKey(ep.feedUrl, ep.creatorName);
  const next: ForYouBehaviorProfile = {
    ...profile,
    ...updateWeights(profile, category, sk, 0.3, 0.3),
    likedEpisodeIds: Array.from(new Set([ep.id, ...profile.likedEpisodeIds])).slice(0, 150),
    lastActiveMs: Date.now(),
  };
  saveBehaviorProfile(next, uid);
  return next;
}

export function learnOnDislike(
  profile: ForYouBehaviorProfile,
  ep: PodcastEpisode,
  category: string,
  uid?: string | null
): ForYouBehaviorProfile {
  const sk = normalizeShowKey(ep.feedUrl, ep.creatorName);
  const next: ForYouBehaviorProfile = {
    ...profile,
    ...updateWeights(profile, category, sk, -0.28, -0.5),
    blacklistedShows: sk
      ? Array.from(new Set([sk, ...profile.blacklistedShows])).slice(0, 120)
      : profile.blacklistedShows,
    skippedEpisodeIds: Array.from(new Set([ep.id, ...profile.skippedEpisodeIds])).slice(0, 200),
    lastActiveMs: Date.now(),
  };
  saveBehaviorProfile(next, uid);
  return next;
}

export function learnOnSubscribe(
  profile: ForYouBehaviorProfile,
  channel: Pick<PodcastChannel, 'feedUrl' | 'title' | 'category'>,
  uid?: string | null
): ForYouBehaviorProfile {
  const sk = normalizeShowKey(channel.feedUrl, channel.title);
  const next: ForYouBehaviorProfile = {
    ...profile,
    ...updateWeights(profile, channel.category, sk, 0.2, 0.4),
    blacklistedShows: profile.blacklistedShows.filter((s) => s !== sk),
    sessionCount: profile.sessionCount + 1,
    lastActiveMs: Date.now(),
  };
  saveBehaviorProfile(next, uid);
  return next;
}

export function learnBoostSimilar(
  profile: ForYouBehaviorProfile,
  ep: PodcastEpisode,
  category: string,
  uid?: string | null
): ForYouBehaviorProfile {
  const sk = normalizeShowKey(ep.feedUrl, ep.creatorName);
  const next: ForYouBehaviorProfile = {
    ...profile,
    ...updateWeights(profile, category, sk, 0.35, 0.35),
    lastActiveMs: Date.now(),
  };
  saveBehaviorProfile(next, uid);
  return next;
}

export function learnOnProgress(
  profile: ForYouBehaviorProfile,
  ep: PodcastEpisode,
  category: string,
  ratio: number,
  uid?: string | null
): ForYouBehaviorProfile {
  const sk = normalizeShowKey(ep.feedUrl, ep.creatorName);
  const delta = ratio >= 0.85 ? 0.02 : ratio <= 0.15 ? -0.02 : 0;
  const next: ForYouBehaviorProfile = {
    ...profile,
    ...updateWeights(profile, category, sk, delta, delta),
    playCount: sk ? { ...profile.playCount, [sk]: (profile.playCount[sk] ?? 0) + 1 } : profile.playCount,
    completedEpisodeIds:
      ratio >= 0.85
        ? Array.from(new Set([ep.id, ...profile.completedEpisodeIds])).slice(0, 200)
        : profile.completedEpisodeIds,
    lastActiveMs: Date.now(),
  };
  saveBehaviorProfile(next, uid);
  return next;
}
