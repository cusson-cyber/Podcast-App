import type { DiscoveryCategoryMode, PodcastChannel } from '../types/models';
import type { SheetCatalog } from './lydraSheetService';
import { normalizeFeedUrlKey } from './subscriptionMatch';

export const DISCOVERY_CAT_PREFS_STORAGE_KEY = 'lydra_discovery_cat_prefs_v1';

export interface DiscoveryCategoryOption {
  key: string;
  name: string;
}

export interface DiscoveryCategoryPrefs {
  mode: DiscoveryCategoryMode;
  selectedKeys: string[];
}

export function toCategoryKey(raw: string): string {
  const normalized = (raw || '')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '_')
    .replace(/^_+|_+$/g, '');
  return normalized || 'geral';
}

export function normalizeCategoryMode(raw: unknown): DiscoveryCategoryMode {
  if (raw === 'expanded' || raw === 'multi' || raw === 'mixed') return raw;
  return 'mixed';
}

export function normalizeCategoryKeys(raw: unknown): string[] {
  if (!Array.isArray(raw)) return [];
  const seen = new Set<string>();
  const out: string[] = [];
  for (const entry of raw) {
    if (typeof entry !== 'string') continue;
    const key = toCategoryKey(entry);
    if (!key || key === 'todos' || seen.has(key)) continue;
    seen.add(key);
    out.push(key);
    if (out.length >= 50) break;
  }
  return out;
}

export function getSavedCategoryPrefs(): DiscoveryCategoryPrefs {
  try {
    const raw = window.localStorage.getItem(DISCOVERY_CAT_PREFS_STORAGE_KEY);
    if (!raw) return { mode: 'mixed', selectedKeys: [] };
    const parsed = JSON.parse(raw) as Partial<DiscoveryCategoryPrefs>;
    return {
      mode: normalizeCategoryMode(parsed.mode),
      selectedKeys: normalizeCategoryKeys(parsed.selectedKeys),
    };
  } catch {
    return { mode: 'mixed', selectedKeys: [] };
  }
}

export function saveCategoryPrefs(prefs: DiscoveryCategoryPrefs): void {
  try {
    const payload: DiscoveryCategoryPrefs = {
      mode: normalizeCategoryMode(prefs.mode),
      selectedKeys: normalizeCategoryKeys(prefs.selectedKeys),
    };
    window.localStorage.setItem(DISCOVERY_CAT_PREFS_STORAGE_KEY, JSON.stringify(payload));
  } catch {
    // Ignore storage quota errors.
  }
}

/** Builds distinct `{ key, name }` options from `curated_rss_feeds` / sheet items (excluding "Todos"). */
export function buildCategoryOptions(catalog: SheetCatalog): DiscoveryCategoryOption[] {
  const map = new Map<string, string>();
  for (const item of catalog.items) {
    const name = item.categoryName.trim();
    if (!name || name.toLowerCase() === 'todos') continue;
    const key = item.categoryKey.trim() ? toCategoryKey(item.categoryKey) : toCategoryKey(name);
    if (!key || key === 'todos' || map.has(key)) continue;
    map.set(key, name);
  }
  if (map.size === 0) {
    for (const cat of catalog.categories) {
      const name = cat.trim();
      if (!name || name.toLowerCase() === 'todos') continue;
      const key = toCategoryKey(name);
      if (!map.has(key)) map.set(key, name);
    }
  }
  return Array.from(map.entries())
    .map(([key, name]) => ({ key, name }))
    .sort((a, b) => a.name.localeCompare(b.name, 'pt'));
}

/** Maps normalized feedUrl -> categoryKey so filtering strictly respects `curated_rss_feeds.categoryKey`. */
export function buildFeedCategoryKeyMap(catalog: SheetCatalog): Map<string, string> {
  const map = new Map<string, string>();
  for (const item of catalog.items) {
    const feedKey = normalizeFeedUrlKey(item.rssUrl);
    if (!feedKey) continue;
    const catKey = item.categoryKey.trim()
      ? toCategoryKey(item.categoryKey)
      : toCategoryKey(item.categoryName);
    if (catKey && !map.has(feedKey)) {
      map.set(feedKey, catKey);
    }
  }
  return map;
}

export function resolveChannelCategoryKey(
  channel: PodcastChannel,
  feedKeyMap: Map<string, string>
): string {
  const feedKey = normalizeFeedUrlKey(channel.feedUrl);
  return (feedKey && feedKeyMap.get(feedKey)) || toCategoryKey(channel.category);
}

/** Round-robin interleaving across categoryKeys so "Todas as categorias (misto)" mixes themes evenly. */
export function interleaveByCategory(
  channels: PodcastChannel[],
  feedKeyMap: Map<string, string>
): PodcastChannel[] {
  if (channels.length <= 1) return channels;
  const buckets = new Map<string, PodcastChannel[]>();
  for (const ch of channels) {
    const key = resolveChannelCategoryKey(ch, feedKeyMap);
    const list = buckets.get(key);
    if (list) list.push(ch);
    else buckets.set(key, [ch]);
  }
  const bucketLists = Array.from(buckets.values());
  const out: PodcastChannel[] = [];
  const seen = new Set<string>();
  let round = 0;
  let added = true;

  while (added) {
    added = false;
    for (const bucket of bucketLists) {
      const candidate = bucket[round];
      if (!candidate) continue;
      added = true;
      const dedupeKey = normalizeFeedUrlKey(candidate.feedUrl) || candidate.feedUrl;
      if (!seen.has(dedupeKey)) {
        seen.add(dedupeKey);
        out.push(candidate);
      }
    }
    round += 1;
  }
  return out;
}

export function filterChannelsByCategoryKeys(
  channels: PodcastChannel[],
  selectedKeys: string[],
  feedKeyMap: Map<string, string>
): PodcastChannel[] {
  if (selectedKeys.length === 0) return channels;
  const keySet = new Set(selectedKeys.map(toCategoryKey));
  return channels.filter((ch) => keySet.has(resolveChannelCategoryKey(ch, feedKeyMap)));
}
