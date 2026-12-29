const PODCAST_NS = 'https://podcastindex.org/namespace/1.0';

export interface SelectedPodcastTranscriptTag {
  url: string;
  type?: string;
  language?: string;
}

function normalizeLang(raw: string | null | undefined): string {
  return (raw ?? '').trim().toLowerCase().slice(0, 2);
}

function inferTypeFromUrl(url: string): string {
  const clean = url.split('?')[0].split('#')[0].toLowerCase();
  if (clean.endsWith('.vtt')) return 'text/vtt';
  if (clean.endsWith('.srt')) return 'application/x-subrip';
  if (clean.endsWith('.json')) return 'application/json';
  if (clean.endsWith('.html') || clean.endsWith('.htm')) return 'text/html';
  if (clean.endsWith('.txt')) return 'text/plain';
  return '';
}

/**
 * Priority order required for Podcasting 2.0 <podcast:transcript>:
 * 1. text/vtt (WebVTT) -> 4
 * 2. application/x-subrip / application/srt (SRT) -> 3
 * 3. application/json (Podcasting 2.0 JSON) -> 2
 * 4. text/plain / text/html fallback -> 1
 */
export function transcriptMimePriority(typeAttr: string | undefined, url: string): number {
  const t = (typeAttr ?? '').trim().toLowerCase() || inferTypeFromUrl(url);
  if (t.includes('vtt')) return 4;
  if (t.includes('subrip') || t.includes('srt')) return 3;
  if (t.includes('json')) return 2;
  if (t.includes('plain') || t.includes('html') || t.startsWith('text/')) return 1;
  return 0;
}

function collectTranscriptElements(item: Element): Element[] {
  const seen = new Set<Element>();
  const collected: Element[] = [];
  const push = (nodes: HTMLCollectionOf<Element>) => {
    for (let i = 0; i < nodes.length; i += 1) {
      const el = nodes[i];
      if (!seen.has(el)) {
        seen.add(el);
        collected.push(el);
      }
    }
  };

  if (typeof item.getElementsByTagNameNS === 'function') {
    push(item.getElementsByTagNameNS(PODCAST_NS, 'transcript'));
  }
  push(item.getElementsByTagName('podcast:transcript'));
  push(item.getElementsByTagName('transcript'));
  return collected;
}

export function selectBestPodcastTranscript(
  item: Element,
  feedLanguage: string,
  isSafeUrl: (url: string | undefined | null) => boolean
): SelectedPodcastTranscriptTag | null {
  const elements = collectTranscriptElements(item);
  if (elements.length === 0) return null;

  const targetLang = normalizeLang(feedLanguage) || 'pt';
  let best: SelectedPodcastTranscriptTag | null = null;
  let bestPriority = -1;
  let bestLangScore = -1;

  for (const el of elements) {
    const rawUrl = el.getAttribute('url')?.trim();
    if (!rawUrl || !isSafeUrl(rawUrl)) continue;

    const typeAttr = el.getAttribute('type')?.trim() || undefined;
    const langAttr = el.getAttribute('language')?.trim() || undefined;
    const priority = transcriptMimePriority(typeAttr, rawUrl);
    const normCandLang = normalizeLang(langAttr);
    const langScore =
      normCandLang && normCandLang === targetLang
        ? 2
        : normCandLang === 'pt'
        ? 1
        : 0;

    if (
      priority > bestPriority ||
      (priority === bestPriority && langScore > bestLangScore)
    ) {
      best = {
        url: rawUrl,
        type: typeAttr || inferTypeFromUrl(rawUrl) || undefined,
        language: langAttr ? langAttr.toUpperCase() : undefined,
      };
      bestPriority = priority;
      bestLangScore = langScore;
    }
  }

  return best;
}
