import { collection, getDocs, query, where } from 'firebase/firestore';
import type { DiscoveryRegion } from '../types/models';
import { normalizeArtworkUrl } from './artworkRecoveryService';
import { ensureFirebase } from './authService';
import {
  buildCatalogFromSheetItems,
  buildFallbackCatalog,
  fetchMultiTabSheetItems,
  fetchSingleCsvSheetItems,
  type SheetCatalog,
  type SheetFeedItem,
} from './lydraSheetService';
import { isSafeHttpUrl } from './rssAndProxy';
import { normalizeFeedUrlKey } from './subscriptionMatch';

export interface DiscoveryRegionOption {
  code: DiscoveryRegion;
  label: string;
}

export const DISCOVERY_REGION_OPTIONS: DiscoveryRegionOption[] = [
  { code: 'ALL', label: 'Todas' },
  { code: 'BR', label: 'Brasil' },
  { code: 'PT', label: 'Portugal' },
  { code: 'EN', label: 'English' },
  { code: 'FR', label: 'Français' },
];

export const DISCOVERY_REGION_STORAGE_KEY = 'lydra_discovery_region_v1';
const REGION_CACHE_PREFIX = 'lydra_curated_region_cache_v1_';
const REGION_CACHE_TTL_MS = 30 * 60 * 1000;

interface StoredRegionCache {
  items: SheetFeedItem[];
  source: 'firestore' | 'sheet';
  fetchedAtMs: number;
}

export function normalizeDiscoveryRegion(raw: unknown): DiscoveryRegion {
  if (typeof raw !== 'string') return 'ALL';
  const clean = raw.trim().toLowerCase();
  if (clean === 'br' || clean === 'brasil' || clean === 'brazil') return 'BR';
  if (clean === 'pt' || clean === 'portugal') return 'PT';
  if (clean === 'en' || clean === 'english' || clean === 'inglês' || clean === 'ingles') return 'EN';
  if (clean === 'fr' || clean === 'français' || clean === 'francais' || clean === 'french' || clean === 'frança') return 'FR';
  return 'ALL';
}

export function normalizeSpecificRegion(raw: unknown): 'BR' | 'PT' | 'EN' | 'FR' | undefined {
  const norm = normalizeDiscoveryRegion(raw);
  return norm === 'ALL' ? undefined : norm;
}

export function getRegionLabel(region: DiscoveryRegion): string {
  return DISCOVERY_REGION_OPTIONS.find((opt) => opt.code === region)?.label ?? 'Todas';
}

export function getSavedDiscoveryRegion(): DiscoveryRegion {
  try {
    return normalizeDiscoveryRegion(window.localStorage.getItem(DISCOVERY_REGION_STORAGE_KEY));
  } catch {
    return 'ALL';
  }
}

export function saveDiscoveryRegion(region: DiscoveryRegion): void {
  try {
    window.localStorage.setItem(DISCOVERY_REGION_STORAGE_KEY, region);
  } catch {
    // Ignore storage quota errors.
  }
}

function getCacheKey(region: DiscoveryRegion): string {
  return `${REGION_CACHE_PREFIX}${region}`;
}

export function readCachedRegionCatalog(
  region: DiscoveryRegion
): (SheetCatalog & { source: 'firestore' | 'sheet' }) | null {
  try {
    const raw = window.localStorage.getItem(getCacheKey(region));
    if (!raw) return null;
    const parsed = JSON.parse(raw) as StoredRegionCache;
    if (!Array.isArray(parsed.items) || parsed.items.length === 0) return null;
    const prepared = region === 'ALL' ? interleaveByRegion(parsed.items) : parsed.items;
    return {
      ...buildCatalogFromSheetItems(prepared, parsed.fetchedAtMs || Date.now(), false),
      source: parsed.source || 'firestore',
    };
  } catch {
    return null;
  }
}

function writeCachedRegionItems(
  region: DiscoveryRegion,
  items: SheetFeedItem[],
  source: 'firestore' | 'sheet'
): number {
  const now = Date.now();
  try {
    const payload: StoredRegionCache = { items, source, fetchedAtMs: now };
    window.localStorage.setItem(getCacheKey(region), JSON.stringify(payload));
  } catch {
    // Ignore quota errors.
  }
  return now;
}

/** Deterministic round-robin interleaving across BR, PT, EN, FR so "Todas" never groups by country. */
export function interleaveByRegion(items: SheetFeedItem[]): SheetFeedItem[] {
  if (items.length <= 1) return items;
  const buckets: Record<'BR' | 'PT' | 'EN' | 'FR' | 'OTHER', SheetFeedItem[]> = {
    BR: [],
    PT: [],
    EN: [],
    FR: [],
    OTHER: [],
  };
  for (const item of items) {
    const code = normalizeSpecificRegion(item.region);
    if (code) buckets[code].push(item);
    else buckets.OTHER.push(item);
  }

  const orderedKeys: Array<keyof typeof buckets> = ['BR', 'PT', 'EN', 'FR', 'OTHER'];
  const out: SheetFeedItem[] = [];
  const seen = new Set<string>();
  let added = true;
  let round = 0;

  while (added) {
    added = false;
    for (const key of orderedKeys) {
      const candidate = buckets[key][round];
      if (!candidate) continue;
      added = true;
      const dedupeKey = normalizeFeedUrlKey(candidate.rssUrl) || candidate.rssUrl;
      if (!seen.has(dedupeKey)) {
        seen.add(dedupeKey);
        out.push(candidate);
      }
    }
    round += 1;
  }
  return out;
}

function parseFirestoreFeedDoc(data: Record<string, unknown>): SheetFeedItem | null {
  const rawUrl = String(data.feedUrl ?? data.rssUrl ?? '').trim();
  if (!isSafeHttpUrl(rawUrl)) return null;

  const rawTitle = String(data.title ?? data.podcastName ?? '').trim();
  if (!rawTitle) return null;

  const rawImg = String(data.imageUrl ?? data.image ?? '').trim();
  const categoryName = String(data.categoryName ?? data.category ?? 'Geral').trim() || 'Geral';
  const categoryKey =
    String(data.categoryKey ?? '').trim() ||
    categoryName.toLowerCase().replace(/[^a-z0-9]+/g, '_');
  const sectionPlacement =
    String(data.sectionPlacement ?? data.zones ?? 'curadoria')
      .split(',')[0]
      .trim()
      .toLowerCase() || 'curadoria';
  const region = normalizeSpecificRegion(data.region ?? data.country ?? data.language);

  return {
    categoryKey,
    categoryName,
    podcastName: rawTitle,
    author: String(data.author ?? rawTitle).trim() || rawTitle,
    sectionPlacement,
    rssUrl: rawUrl,
    imageUrl: isSafeHttpUrl(rawImg) ? normalizeArtworkUrl(rawImg) : '',
    region,
  };
}

async function queryFirestoreCuratedFeeds(region: DiscoveryRegion): Promise<SheetFeedItem[]> {
  const fb = ensureFirebase();
  if (!fb) return [];
  try {
    const colRef = collection(fb.db, 'curated_rss_feeds');
    const q = region === 'ALL' ? colRef : query(colRef, where('region', '==', region));
    const snap = await getDocs(q);
    const parsed: SheetFeedItem[] = [];
    snap.forEach((docSnap) => {
      const item = parseFirestoreFeedDoc(docSnap.data() as Record<string, unknown>);
      if (item) {
        parsed.push(region === 'ALL' ? item : { ...item, region });
      }
    });
    return parsed;
  } catch {
    return [];
  }
}

export interface RegionCatalogResult extends SheetCatalog {
  region: DiscoveryRegion;
  source: 'firestore' | 'sheet' | 'fallback';
}

export async function fetchCuratedFeedsByRegion(
  region: DiscoveryRegion,
  forceRefresh = false
): Promise<RegionCatalogResult> {
  const cached = readCachedRegionCatalog(region);
  if (!forceRefresh && cached && Date.now() - cached.fetchedAtMs < REGION_CACHE_TTL_MS) {
    return { ...cached, region };
  }

  // 1. Primary source: Cloud Firestore `curated_rss_feeds` filtered by `region`
  const firestoreItems = await queryFirestoreCuratedFeeds(region);
  if (firestoreItems.length > 0) {
    const prepared = region === 'ALL' ? interleaveByRegion(firestoreItems) : firestoreItems;
    const now = writeCachedRegionItems(region, prepared, 'firestore');
    return {
      ...buildCatalogFromSheetItems(prepared, now, false),
      region,
      source: 'firestore',
    };
  }

  // 2. Fallback: Google Sheets 4 tabs (Brasil -> BR, Portugal -> PT, EN -> EN, FR -> FR)
  try {
    const tabItems = await fetchMultiTabSheetItems(region);
    if (tabItems.length > 0) {
      const prepared = region === 'ALL' ? interleaveByRegion(tabItems) : tabItems;
      const now = writeCachedRegionItems(region, prepared, 'sheet');
      return {
        ...buildCatalogFromSheetItems(prepared, now, false),
        region,
        source: 'sheet',
      };
    }

    if (region === 'ALL') {
      const legacyItems = await fetchSingleCsvSheetItems();
      if (legacyItems.length > 0) {
        const prepared = interleaveByRegion(legacyItems);
        const now = writeCachedRegionItems(region, prepared, 'sheet');
        return {
          ...buildCatalogFromSheetItems(prepared, now, false),
          region,
          source: 'sheet',
        };
      }
    }
  } catch {
    // Fall through to cache or bundled fallback
  }

  if (cached) {
    return { ...cached, region };
  }

  if (region !== 'ALL') {
    return {
      ...buildCatalogFromSheetItems([], Date.now(), true),
      region,
      source: 'fallback',
    };
  }

  return {
    ...buildFallbackCatalog(),
    region,
    source: 'fallback',
  };
}
