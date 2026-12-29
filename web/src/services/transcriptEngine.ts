import type { EpisodeTranscript, PodcastEpisode, TranscriptCue } from '../types/models';
import { getActiveByokEntry } from './byokVault';
import { transcribeAudioChunk } from './byokAiClient';
import { getAudioBlob, getCachedTranscript, saveCachedTranscript } from './offlineStore';
import { fetchWithCorsFallback, isSafeHttpUrl, stripHtmlToText } from './rssAndProxy';

function parseTimestampToMs(raw: string): number {
  const cleaned = raw.trim().replace(',', '.');
  const parts = cleaned.split(':').map((p) => Number(p));
  if (parts.some((n) => Number.isNaN(n))) return 0;
  if (parts.length === 3) return Math.round((parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000);
  if (parts.length === 2) return Math.round((parts[0] * 60 + parts[1]) * 1000);
  return Math.round((parts[0] || 0) * 1000);
}

export function parseVttOrSrt(raw: string): TranscriptCue[] {
  const cues: TranscriptCue[] = [];
  const normalized = raw
    .replace(/^\uFEFF/, '')
    .replace(/\r\n?/g, '\n')
    .replace(/^WEBVTT[^\n]*\n+/i, '');
  const blocks = normalized.split(/\n{2,}/);
  let idx = 0;

  for (const block of blocks) {
    const lines = block
      .split('\n')
      .map((l) => l.trim())
      .filter(Boolean);
    if (lines.length < 2) continue;
    const head = lines[0].toUpperCase();
    if (
      head.startsWith('NOTE') ||
      head.startsWith('STYLE') ||
      head.startsWith('REGION') ||
      head.startsWith('KIND:') ||
      head.startsWith('LANGUAGE:')
    ) {
      continue;
    }

    const timeLineIdx = lines.findIndex((l) => l.includes('-->'));
    if (timeLineIdx === -1) continue;
    const timeParts = lines[timeLineIdx].split('-->');
    if (timeParts.length < 2) continue;
    const startRaw = timeParts[0].trim().split(/\s+/)[0];
    const endRaw = timeParts[1].trim().split(/\s+/)[0];

    const rawText = lines.slice(timeLineIdx + 1).join(' ');
    const voiceMatch = rawText.match(/^<v(?:\.[^>\s]+)*\s+([^>]+)>(.*)$/i);
    let speaker: string | undefined;
    let body = rawText;
    if (voiceMatch) {
      speaker = voiceMatch[1].trim();
      body = voiceMatch[2].replace(/<\/v>/gi, '').trim();
    }

    const cleanTags = body.replace(/<[^>]+>/g, '').replace(/\s+/g, ' ').trim();
    if (!cleanTags) continue;

    let cleanText = cleanTags;
    if (!speaker) {
      const spMatch = cleanTags.match(/^([A-Za-zÀ-ÿ0-9 ._-]{2,28}):\s+(.+)$/);
      if (spMatch) {
        speaker = spMatch[1].trim();
        cleanText = spMatch[2].trim();
      }
    }

    const startMs = parseTimestampToMs(startRaw);
    const parsedEndMs = parseTimestampToMs(endRaw);
    cues.push({
      index: idx++,
      startMs,
      endMs: parsedEndMs >= startMs ? parsedEndMs : startMs + 4000,
      speaker,
      text: cleanText,
    });
  }
  return cues;
}

export function parseTranscriptJson(raw: string): TranscriptCue[] {
  try {
    const data = JSON.parse(raw) as {
      segments?: Array<{ startTime?: number; endTime?: number; speaker?: string; body?: string; text?: string }>;
    };
    const segments = Array.isArray(data.segments) ? data.segments : [];
    return segments
      .map((seg, i) => ({
        index: i,
        startMs: Math.round((Number(seg.startTime) || 0) * 1000),
        endMs: Math.round((Number(seg.endTime) || (Number(seg.startTime) || 0) + 5) * 1000),
        speaker: seg.speaker ? String(seg.speaker).trim() : undefined,
        text: String(seg.body ?? seg.text ?? '').trim(),
      }))
      .filter((c) => c.text.length > 0);
  } catch {
    return [];
  }
}

export function parsePlainTextTranscript(raw: string, durationMs: number): TranscriptCue[] {
  const paragraphs = raw
    .replace(/\r/g, '')
    .split(/\n{2,}|(?<=[.!?])\s+(?=[A-ZÀ-Ý])/)
    .map((p) => p.trim())
    .filter((p) => p.length > 8)
    .slice(0, 400);
  if (paragraphs.length === 0) return [];
  const stepMs = durationMs > 0 ? Math.max(4000, Math.floor(durationMs / paragraphs.length)) : 12000;
  return paragraphs.map((text, idx) => ({
    index: idx,
    startMs: idx * stepMs,
    endMs: (idx + 1) * stepMs,
    text,
  }));
}

export function parseCreatorTranscript(
  raw: string,
  mimeType: string | undefined,
  durationMs: number
): { cues: TranscriptCue[]; hasExactTimestamps: boolean } {
  const t = (mimeType ?? '').toLowerCase();
  const trimmed = raw.trim();
  if (t.includes('json') || trimmed.startsWith('{')) {
    const cues = parseTranscriptJson(raw);
    if (cues.length > 0) return { cues, hasExactTimestamps: true };
  }
  if (t.includes('vtt') || t.includes('srt') || t.includes('subrip') || raw.includes('-->')) {
    const cues = parseVttOrSrt(raw);
    if (cues.length > 0) return { cues, hasExactTimestamps: true };
  }
  const plainInput =
    t.includes('html') || /<\/?(?:p|div|br|html|body|article|section)\b/i.test(trimmed)
      ? stripHtmlToText(raw)
      : raw;
  return { cues: parsePlainTextTranscript(plainInput, durationMs), hasExactTimestamps: false };
}

export async function resolveCreatorTranscript(
  episode: PodcastEpisode,
  signal?: AbortSignal
): Promise<EpisodeTranscript | null> {
  const cached = await getCachedTranscript(episode.id);
  if (cached && cached.cues.length > 0) {
    return { ...cached, status: 'READY' };
  }
  if (!episode.transcriptUrl || !isSafeHttpUrl(episode.transcriptUrl)) {
    return null;
  }
  try {
    const res = await fetchWithCorsFallback(episode.transcriptUrl, { signal });
    if (!res.ok) return null;
    const raw = await res.text();
    const { cues, hasExactTimestamps } = parseCreatorTranscript(
      raw,
      episode.transcriptType ?? res.headers.get('content-type') ?? undefined,
      episode.fullDurationMs
    );
    if (cues.length === 0) return null;
    const transcript: EpisodeTranscript = {
      episodeId: episode.id,
      source: 'AUTHOR_RSS',
      status: 'READY',
      language: episode.transcriptLanguage || episode.language || 'PT',
      hasExactTimestamps,
      cues,
    };
    await saveCachedTranscript(transcript);
    return transcript;
  } catch {
    return null;
  }
}

export async function runProgressiveByokTranscription(
  episode: PodcastEpisode,
  onUpdate: (transcript: EpisodeTranscript) => void,
  signal: AbortSignal
): Promise<void> {
  const entry = getActiveByokEntry();
  if (!entry) {
    onUpdate({
      episodeId: episode.id,
      source: 'AI_STREAMING',
      status: 'NO_KEY',
      language: episode.language || 'PT',
      hasExactTimestamps: false,
      cues: [],
    });
    return;
  }

  onUpdate({
    episodeId: episode.id,
    source: 'AI_STREAMING',
    status: 'LOADING',
    language: episode.language || 'PT',
    hasExactTimestamps: true,
    cues: [],
  });

  let fullBlob = await getAudioBlob(episode.id);
  if (!fullBlob) {
    if (!isSafeHttpUrl(episode.audioUrl)) {
      throw new Error('URL de áudio inválida para transcrição.');
    }
    const res = await fetchWithCorsFallback(episode.audioUrl, { signal });
    if (!res.ok) {
      throw new Error('Não foi possível obter o áudio para transcrição progressiva.');
    }
    fullBlob = await res.blob();
  }

  const chunkSize = 512 * 1024;
  const maxChunks = 6;
  const totalChunks = Math.min(maxChunks, Math.max(1, Math.ceil(fullBlob.size / chunkSize)));
  const estDurationSec = Math.max(60, episode.fullDurationMs / 1000 || 300);
  const estChunkSec = estDurationSec / Math.max(1, Math.ceil(fullBlob.size / chunkSize));
  const collected: TranscriptCue[] = [];

  for (let i = 0; i < totalChunks; i += 1) {
    if (signal.aborted) return;
    const startByte = i * chunkSize;
    const endByte = Math.min(fullBlob.size, startByte + chunkSize);
    const slice = fullBlob.slice(startByte, endByte, fullBlob.type || 'audio/mpeg');
    const offsetSec = i * estChunkSec;

    const segs = await transcribeAudioChunk(
      slice,
      episode.language || 'PT',
      fullBlob.type || 'audio/mpeg',
      entry,
      signal
    );

    for (const seg of segs) {
      collected.push({
        index: collected.length,
        startMs: Math.round((offsetSec + seg.startSec) * 1000),
        endMs: Math.round((offsetSec + seg.endSec) * 1000),
        text: seg.text,
      });
    }

    const partial: EpisodeTranscript = {
      episodeId: episode.id,
      source: 'AI_STREAMING',
      status: i === totalChunks - 1 ? 'READY' : 'PARTIAL',
      language: episode.language || 'PT',
      hasExactTimestamps: true,
      cues: collected.slice(),
    };
    onUpdate(partial);
    if (i === totalChunks - 1) {
      await saveCachedTranscript({ ...partial, source: 'AI_GENERATED' });
    }
  }
}

export function formatTranscriptForContext(transcript: EpisodeTranscript | null, fallbackDesc: string): string {
  if (transcript && transcript.cues.length > 0) {
    return transcript.cues.map((c) => c.text).join(' ');
  }
  return fallbackDesc;
}
