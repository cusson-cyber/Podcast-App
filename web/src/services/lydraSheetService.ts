import { CURATED_CHANNELS } from '../data/curatedData';
import type { PodcastChannel } from '../types/models';
import { getCachedRecoveredArtwork, normalizeArtworkUrl } from './artworkRecoveryService';
import { fetchWithCorsFallback, isSafeHttpUrl } from './rssAndProxy';
import { normalizeFeedUrlKey } from './subscriptionMatch';

export { normalizeFeedUrlKey };

export const LYDRA_SHEET_ID = '1eF_d9jVFSVQoPFJPClUX4MtoO4pF_ZJ-wU-HcQ45-zY';

export const LYDRA_SHEET_CSV_URL =
  `https://docs.google.com/spreadsheets/d/${LYDRA_SHEET_ID}/export?format=csv`;

export const LYDRA_REGION_TABS: Array<{ tab: string; region: 'BR' | 'PT' | 'EN' | 'FR' }> = [
  { tab: 'Brasil', region: 'BR' },
  { tab: 'Portugal', region: 'PT' },
  { tab: 'EN', region: 'EN' },
  { tab: 'FR', region: 'FR' },
];

export function buildSheetTabCsvUrl(tabName: string): string {
  return `https://docs.google.com/spreadsheets/d/${LYDRA_SHEET_ID}/gviz/tq?tqx=out:csv&sheet=${encodeURIComponent(tabName)}`;
}

const SHEET_CACHE_KEY = 'lydra_sheet_catalog_v1';
const CACHE_TTL_MS = 30 * 60 * 1000;

export interface SheetFeedItem {
  categoryKey: string;
  categoryName: string;
  podcastName: string;
  author: string;
  sectionPlacement: string;
  rssUrl: string;
  imageUrl: string;
  region?: 'BR' | 'PT' | 'EN' | 'FR';
}

export interface SheetCatalog {
  items: SheetFeedItem[];
  categories: string[];
  allChannels: PodcastChannel[];
  curadoria: PodcastChannel[];
  destaquesLocais: PodcastChannel[];
  destaques: PodcastChannel[];
  novosNotaveis: PodcastChannel[];
  topCharts: PodcastChannel[];
  fetchedAtMs: number;
  fromFallback: boolean;
}

interface StoredSheetCache {
  items: SheetFeedItem[];
  fetchedAtMs: number;
}

function stableChannelId(feedUrl: string): string {
  let hash = 2166136261;
  for (let i = 0; i < feedUrl.length; i += 1) {
    hash ^= feedUrl.charCodeAt(i);
    hash = Math.imul(hash, 16777619);
  }
  return `sheet-${(hash >>> 0).toString(36)}`;
}

function inferLanguageAndCountry(item: SheetFeedItem): { language: string; country: string } {
  if (item.region === 'BR') return { language: 'PT', country: 'Brasil' };
  if (item.region === 'PT') return { language: 'PT', country: 'Portugal' };
  if (item.region === 'EN') return { language: 'EN', country: 'Internacional' };
  if (item.region === 'FR') return { language: 'FR', country: 'Internacional' };
  const hay = `${item.podcastName} ${item.author} ${item.rssUrl}`.toLowerCase();
  if (hay.includes('.ao') || hay.includes('angola') || hay.includes('luanda')) {
    return { language: 'PT', country: 'Angola' };
  }
  if (hay.includes('.pt') || hay.includes('rtp.pt') || hay.includes('sic') || hay.includes('tsf') || hay.includes('observador') || hay.includes('expresso') || hay.includes('publico')) {
    return { language: 'PT', country: 'Portugal' };
  }
  if (hay.includes('.br') || hay.includes('globo') || hay.includes('cbn') || hay.includes('jovempan') || hay.includes('uol') || hay.includes('folha')) {
    return { language: 'PT', country: 'Brasil' };
  }
  if (hay.includes('radiofrance') || hay.includes('franceinter') || hay.includes('.fr')) {
    return { language: 'FR', country: 'Internacional' };
  }
  if (hay.includes('bbc') || hay.includes('npr.org') || hay.includes('nytimes') || hay.includes('ted.com')) {
    return { language: 'EN', country: 'Internacional' };
  }
  return { language: 'PT', country: 'Internacional' };
}

function sheetItemToChannel(item: SheetFeedItem): PodcastChannel {
  const meta = inferLanguageAndCountry(item);
  const cachedArt = getCachedRecoveredArtwork(item.rssUrl, item.podcastName);
  const normalizedArt = item.imageUrl ? normalizeArtworkUrl(item.imageUrl) : '';
  return {
    id: stableChannelId(item.rssUrl),
    title: item.podcastName,
    author: item.author,
    description: item.author ? `Por ${item.author}` : undefined,
    feedUrl: item.rssUrl,
    imageUrl: cachedArt || normalizedArt || '/lydracast-icon.jpg',
    category: item.categoryName || 'Geral',
    language: meta.language,
    country: meta.country,
  };
}

function parseCsvRows(csvText: string): string[][] {
  const rows: string[][] = [];
  let currentRow: string[] = [];
  let currentField = '';
  let inQuotes = false;

  for (let i = 0; i < csvText.length; i += 1) {
    const c = csvText[i];
    if (c === '"') {
      if (inQuotes && i + 1 < csvText.length && csvText[i + 1] === '"') {
        currentField += '"';
        i += 1;
      } else {
        inQuotes = !inQuotes;
      }
    } else if (c === ',' && !inQuotes) {
      currentRow.push(currentField);
      currentField = '';
    } else if ((c === '\r' || c === '\n') && !inQuotes) {
      if (c === '\r' && i + 1 < csvText.length && csvText[i + 1] === '\n') {
        i += 1;
      }
      currentRow.push(currentField);
      currentField = '';
      if (currentRow.some((cell) => cell.trim().length > 0)) {
        rows.push(currentRow);
      }
      currentRow = [];
    } else {
      currentField += c;
    }
  }

  if (currentField.length > 0 || currentRow.length > 0) {
    currentRow.push(currentField);
    if (currentRow.some((cell) => cell.trim().length > 0)) {
      rows.push(currentRow);
    }
  }
  return rows;
}

export function parseLydraSheetCsv(
  csvText: string,
  defaultRegion?: 'BR' | 'PT' | 'EN' | 'FR'
): SheetFeedItem[] {
  const rows = parseCsvRows(csvText);
  if (rows.length < 2) return [];

  const headerMap = new Map<string, number>();
  rows[0].forEach((name, idx) => {
    headerMap.set(name.trim().toLowerCase().replace(/[\s_-]+/g, ''), idx);
  });

  const col = (key: string, fallback: number) => headerMap.get(key) ?? fallback;
  const catKeyIdx = col('categorykey', 1);
  const catNameIdx = col('categoryname', 2);
  const podNameIdx = col('podcastname', 3);
  const authorIdx = col('author', 4);
  const sectionIdx = col('sectionplacement', 5);
  const rssIdx = col('rssurl', 6);
  const regionIdx = headerMap.get('region') ?? headerMap.get('regiao');
  const imgIdx =
    headerMap.get('imageurl') ??
    headerMap.get('image') ??
    headerMap.get('artworkurl') ??
    headerMap.get('artwork') ??
    headerMap.get('coverurl') ??
    headerMap.get('cover') ??
    headerMap.get('thumbnail') ??
    headerMap.get('logo') ??
    headerMap.get('foto') ??
    7;

  const parseRegionCode = (raw: string): 'BR' | 'PT' | 'EN' | 'FR' | undefined => {
    const clean = raw.trim().toUpperCase();
    if (clean === 'BR' || clean === 'BRASIL') return 'BR';
    if (clean === 'PT' || clean === 'PORTUGAL') return 'PT';
    if (clean === 'EN' || clean === 'ENGLISH') return 'EN';
    if (clean === 'FR' || clean === 'FRANÇAIS' || clean === 'FRANCAIS') return 'FR';
    return defaultRegion;
  };

  const items: SheetFeedItem[] = [];
  for (let i = 1; i < rows.length; i += 1) {
    const row = rows[i];
    const rssUrl = (row[rssIdx] ?? '').trim();
    if (!isSafeHttpUrl(rssUrl)) continue;
    const rawImg = (row[imgIdx] ?? '').trim();
    items.push({
      categoryKey: (row[catKeyIdx] ?? '').trim() || 'geral',
      categoryName: (row[catNameIdx] ?? '').trim() || 'Geral',
      podcastName: (row[podNameIdx] ?? '').trim() || 'Podcast',
      author: (row[authorIdx] ?? '').trim() || 'Autor',
      sectionPlacement: ((row[sectionIdx] ?? '').trim() || 'curadoria').toLowerCase(),
      rssUrl,
      imageUrl: isSafeHttpUrl(rawImg) ? normalizeArtworkUrl(rawImg) : '',
      region: regionIdx !== undefined ? parseRegionCode(row[regionIdx] ?? '') : defaultRegion,
    });
  }
  return items;
}

function dedupeChannels(channels: PodcastChannel[]): PodcastChannel[] {
  const seen = new Set<string>();
  const out: PodcastChannel[] = [];
  for (const ch of channels) {
    const key = normalizeFeedUrlKey(ch.feedUrl);
    if (!key || seen.has(key)) continue;
    seen.add(key);
    out.push(ch);
  }
  return out;
}

export function buildCatalogFromSheetItems(
  items: SheetFeedItem[],
  fetchedAtMs: number,
  fromFallback: boolean
): SheetCatalog {
  const uniqueCategories: string[] = [];
  const seenCats = new Set<string>();
  for (const item of items) {
    const cat = item.categoryName.trim();
    if (!cat || seenCats.has(cat.toLowerCase())) continue;
    seenCats.add(cat.toLowerCase());
    uniqueCategories.push(cat);
  }

  const bySection = (section: string) =>
    dedupeChannels(
      items
        .filter((it) => it.sectionPlacement === section)
        .map(sheetItemToChannel)
    );

  const allChannels = dedupeChannels(items.map(sheetItemToChannel));
  const destaques = bySection('destaques');
  const topCharts = bySection('top_charts');
  const novosNotaveis = bySection('novos_notaveis');
  const destaquesLocais = bySection('destaques_locais');
  const curadoria = bySection('curadoria');

  return {
    items,
    categories: ['Todos', ...uniqueCategories],
    allChannels,
    curadoria: curadoria.length > 0 ? curadoria : allChannels.slice(0, 10),
    destaquesLocais: destaquesLocais.length > 0 ? destaquesLocais : allChannels.slice(0, 8),
    destaques: destaques.length > 0 ? destaques : allChannels.slice(0, 10),
    novosNotaveis: novosNotaveis.length > 0 ? novosNotaveis : allChannels.slice(3, 13),
    topCharts: topCharts.length > 0 ? topCharts : allChannels.slice(0, 10),
    fetchedAtMs,
    fromFallback,
  };
}

export function buildFallbackCatalog(): SheetCatalog {
  const sections = ['curadoria', 'destaques_locais', 'top_charts', 'destaques', 'novos_notaveis'];
  const items: SheetFeedItem[] = CURATED_CHANNELS.map((ch, idx) => ({
    categoryKey: ch.category.toLowerCase().replace(/\s+/g, '_'),
    categoryName: ch.category,
    podcastName: ch.title,
    author: ch.author,
    sectionPlacement: sections[idx % sections.length],
    rssUrl: ch.feedUrl,
    imageUrl: ch.imageUrl,
  }));
  return buildCatalogFromSheetItems(items, Date.now(), true);
}

export function readCachedSheetCatalog(): SheetCatalog | null {
  try {
    const raw = localStorage.getItem(SHEET_CACHE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as StoredSheetCache;
    if (!Array.isArray(parsed.items) || parsed.items.length === 0) return null;
    return buildCatalogFromSheetItems(parsed.items, parsed.fetchedAtMs || Date.now(), false);
  } catch {
    return null;
  }
}

export async function fetchSingleCsvSheetItems(): Promise<SheetFeedItem[]> {
  const res = await fetchWithCorsFallback(LYDRA_SHEET_CSV_URL);
  if (!res.ok) throw new Error(`HTTP ${res.status}`);
  const csv = await res.text();
  return parseLydraSheetCsv(csv);
}

export async function fetchMultiTabSheetItems(
  targetRegion: 'ALL' | 'BR' | 'PT' | 'EN' | 'FR'
): Promise<SheetFeedItem[]> {
  const targets =
    targetRegion === 'ALL'
      ? LYDRA_REGION_TABS
      : LYDRA_REGION_TABS.filter((entry) => entry.region === targetRegion);

  const settled = await Promise.allSettled(
    targets.map(async ({ tab, region }) => {
      const res = await fetchWithCorsFallback(buildSheetTabCsvUrl(tab));
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const csv = await res.text();
      return parseLydraSheetCsv(csv, region);
    })
  );

  const all: SheetFeedItem[] = [];
  for (const result of settled) {
    if (result.status === 'fulfilled' && result.value.length > 0) {
      all.push(...result.value);
    }
  }
  return all;
}

export async function fetchLydraSheetCatalog(forceRefresh = false): Promise<SheetCatalog> {
  const cached = readCachedSheetCatalog();
  if (!forceRefresh && cached && Date.now() - cached.fetchedAtMs < CACHE_TTL_MS) {
    return cached;
  }

  try {
    const multiItems = await fetchMultiTabSheetItems('ALL');
    const items = multiItems.length > 0 ? multiItems : await fetchSingleCsvSheetItems();
    if (items.length === 0) throw new Error('Planilha sem registos válidos');

    const now = Date.now();
    try {
      const payload: StoredSheetCache = { items, fetchedAtMs: now };
      localStorage.setItem(SHEET_CACHE_KEY, JSON.stringify(payload));
    } catch {
      // Ignore quota errors.
    }
    return buildCatalogFromSheetItems(items, now, false);
  } catch {
    if (cached) return cached;
    return buildFallbackCatalog();
  }
}
