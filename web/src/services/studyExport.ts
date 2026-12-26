import type {
  Bookmark,
  EpisodeSmartSummary,
  EpisodeTranscript,
  PodcastEpisode,
  StudyExportOptions,
} from '../types/models';
import { formatDurationMs } from './rssAndProxy';

export function buildStudyExportContent(
  episode: PodcastEpisode,
  summary: EpisodeSmartSummary | null,
  bookmarks: Bookmark[],
  transcript: EpisodeTranscript | null,
  options: StudyExportOptions
): string {
  const isMd = options.format === 'md';
  const lines: string[] = [];
  const dateIso = new Date().toISOString().slice(0, 10);

  if (isMd) {
    lines.push('---');
    lines.push(`titulo: "${episode.title.replace(/"/g, '\\"')}"`);
    lines.push(`criador: "${episode.creatorName.replace(/"/g, '\\"')}"`);
    lines.push(`tema: "${episode.topic}"`);
    lines.push(`duracao: "${episode.fullDuration}"`);
    lines.push(`exportado_em: "${dateIso}"`);
    lines.push('---', '');
    lines.push(`# ${episode.title}`);
    lines.push(`**${episode.creatorName}** · ${episode.topic} · ${episode.fullDuration}`);
  } else {
    lines.push(episode.title.toUpperCase());
    lines.push(`${episode.creatorName} | ${episode.topic} | ${episode.fullDuration}`);
    lines.push(`Exportado em: ${dateIso}`);
  }

  if (options.includeSummary && (summary?.executiveSummary || episode.summaryText)) {
    lines.push('', isMd ? '## Resumo Inteligente' : '--- RESUMO INTELIGENTE ---');
    lines.push(summary?.executiveSummary || episode.summaryText || '');
    if (summary?.keyTakeaways?.length) {
      lines.push('');
      summary.keyTakeaways.forEach((item) => {
        lines.push(isMd ? `- ${item}` : `* ${item}`);
      });
    }
  }

  if (options.includeChapters && episode.chapters?.length) {
    lines.push('', isMd ? '## Capítulos' : '--- CAPÍTULOS ---');
    episode.chapters.forEach((ch) => {
      const ts = formatDurationMs(ch.startTimeMs);
      lines.push(isMd ? `- **${ts}** — ${ch.title}` : `[${ts}] ${ch.title}`);
    });
  }

  if (options.includeBookmarks && bookmarks.length > 0) {
    lines.push('', isMd ? '## Marcadores e Notas' : '--- MARCADORES E NOTAS ---');
    bookmarks
      .slice()
      .sort((a, b) => a.timestampMs - b.timestampMs)
      .forEach((bm) => {
        const ts = formatDurationMs(bm.timestampMs);
        const note = bm.note.trim() || 'Marcador guardado';
        lines.push(isMd ? `- **${ts}** — ${note}` : `[${ts}] ${note}`);
      });
  }

  if (options.includeShowNotes && episode.description.trim()) {
    lines.push('', isMd ? '## Notas do Episódio' : '--- NOTAS DO EPISÓDIO ---');
    lines.push(episode.description.trim());
  }

  if (options.includeTranscript && transcript?.cues?.length) {
    lines.push('', isMd ? '## Transcrição' : '--- TRANSCRIÇÃO ---');
    transcript.cues.forEach((cue) => {
      const ts = formatDurationMs(cue.startMs);
      const speaker = cue.speaker ? `${cue.speaker}: ` : '';
      lines.push(isMd ? `**[${ts}]** ${speaker}${cue.text}` : `[${ts}] ${speaker}${cue.text}`);
    });
  }

  lines.push('');
  return lines.join('\n');
}

export function buildExportFileName(episode: PodcastEpisode, format: 'md' | 'txt'): string {
  const slug = episode.title
    .toLowerCase()
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-|-$/g, '')
    .slice(0, 48);
  return `lydra-${slug || 'episodio'}.${format}`;
}

export function downloadTextFile(filename: string, content: string, format: 'md' | 'txt'): void {
  const mime = format === 'md' ? 'text/markdown;charset=utf-8' : 'text/plain;charset=utf-8';
  const blob = new Blob([content], { type: mime });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}
