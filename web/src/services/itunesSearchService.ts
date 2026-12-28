import type { PodcastChannel } from '../types/models';
import { fetchWithCorsFallback, isSafeHttpUrl } from './rssAndProxy';

interface ItunesResult {
  collectionId?: number;
  collectionName?: string;
  artistName?: string;
  feedUrl?: string;
  artworkUrl600?: string;
  artworkUrl100?: string;
  primaryGenreName?: string;
  country?: string;
}

function stableId(prefix: string, seed: string): string {
  let hash = 2166136261;
  for (let i = 0; i < seed.length; i += 1) {
    hash ^= seed.charCodeAt(i);
    hash = Math.imul(hash, 16777619);
  }
  return `${prefix}-${(hash >>> 0).toString(36)}`;
}

export async function searchApplePodcasts(
  query: string,
  countryCode = 'PT',
  limit = 20
): Promise<PodcastChannel[]> {
  const q = query.trim();
  if (!q) return [];
  const url = `https://itunes.apple.com/search?media=podcast&entity=podcast&country=${encodeURIComponent(
    countryCode
  )}&limit=${Math.min(30, limit)}&term=${encodeURIComponent(q)}`;

  const res = await fetchWithCorsFallback(url);
  if (!res.ok) throw new Error('Falha ao pesquisar no diretório de podcasts.');
  const json = (await res.json()) as { results?: ItunesResult[] };
  const items = Array.isArray(json.results) ? json.results : [];

  return items
    .filter((item) => Boolean(item.feedUrl && isSafeHttpUrl(item.feedUrl)))
    .map((item) => {
      const feedUrl = item.feedUrl!.trim();
      const artwork = item.artworkUrl600 || item.artworkUrl100 || '/icon.svg';
      return {
        id: item.collectionId ? `apple-${item.collectionId}` : stableId('apple', feedUrl),
        title: (item.collectionName || 'Podcast sem título').trim(),
        author: (item.artistName || item.collectionName || 'Criador').trim(),
        feedUrl,
        imageUrl: isSafeHttpUrl(artwork) ? artwork : '/icon.svg',
        category: (item.primaryGenreName || 'Notícias').trim(),
        language: countryCode === 'PT' || countryCode === 'BR' || countryCode === 'AO' ? 'PT' : 'EN',
        country:
          countryCode === 'PT'
            ? 'Portugal'
            : countryCode === 'BR'
            ? 'Brasil'
            : countryCode === 'AO'
            ? 'Angola'
            : 'Internacional',
      };
    });
}

export interface OpmlFeedEntry {
  title: string;
  feedUrl: string;
}

export function parseOpmlFeeds(opmlXml: string): OpmlFeedEntry[] {
  const parser = new DOMParser();
  const doc = parser.parseFromString(opmlXml, 'application/xml');
  if (doc.querySelector('parsererror')) {
    throw new Error('Ficheiro OPML inválido.');
  }
  const outlines = Array.from(doc.getElementsByTagName('outline'));
  const seen = new Set<string>();
  const results: OpmlFeedEntry[] = [];

  for (const el of outlines) {
    const xmlUrl = (el.getAttribute('xmlUrl') || '').trim();
    if (!isSafeHttpUrl(xmlUrl) || seen.has(xmlUrl)) continue;
    seen.add(xmlUrl);
    const title = (el.getAttribute('title') || el.getAttribute('text') || 'Podcast importado').trim();
    results.push({ title, feedUrl: xmlUrl });
  }
  return results;
}

function escapeXmlAttr(value: string): string {
  return value
    .replace(/&/g, '&amp;')
    .replace(/"/g, '&quot;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;');
}

export function buildOpmlXml(channels: PodcastChannel[]): string {
  const dateCreated = new Date().toUTCString();
  const outlines = channels
    .filter((ch) => isSafeHttpUrl(ch.feedUrl))
    .map(
      (ch) =>
        `      <outline type="rss" text="${escapeXmlAttr(ch.title)}" title="${escapeXmlAttr(
          ch.title
        )}" xmlUrl="${escapeXmlAttr(ch.feedUrl)}" />`
    )
    .join('\n');
  return [
    '<?xml version="1.0" encoding="UTF-8"?>',
    '<opml version="2.0">',
    '  <head>',
    '    <title>LydraCast Subscriptions</title>',
    `    <dateCreated>${escapeXmlAttr(dateCreated)}</dateCreated>`,
    '  </head>',
    '  <body>',
    '    <outline text="feeds">',
    outlines,
    '    </outline>',
    '  </body>',
    '</opml>',
  ].join('\n');
}

export function downloadOpmlFile(channels: PodcastChannel[]): number {
  const valid = channels.filter((ch) => isSafeHttpUrl(ch.feedUrl));
  if (valid.length === 0) return 0;
  const xml = buildOpmlXml(valid);
  const blob = new Blob([xml], { type: 'text/x-opml+xml;charset=utf-8' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = `lydracast-subscriptions-${new Date().toISOString().slice(0, 10)}.opml`;
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
  return valid.length;
}
