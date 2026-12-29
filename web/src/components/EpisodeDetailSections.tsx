import { BookmarkPlus, Sparkles } from 'lucide-react';
import { useState } from 'react';
import { PlayerTranscriptPanel } from './PlayerTranscriptPanel';
import { formatDurationMs } from '../services/rssAndProxy';
import type {
  Bookmark,
  EpisodeChapter,
  EpisodeSmartSummary,
  EpisodeTranscript,
  PodcastEpisode,
} from '../types/models';

interface EpisodeDetailSectionsProps {
  episode: PodcastEpisode;
  positionMs: number;
  summary: EpisodeSmartSummary | null;
  chapters: EpisodeChapter[];
  bookmarks: Bookmark[];
  transcript: EpisodeTranscript | null;
  aiBusy: boolean;
  onGenerateSummary: () => void;
  onGenerateChapters: () => void;
  onTranscriptChange: (transcript: EpisodeTranscript | null) => void;
  onOpenSettings: () => void;
  onAddBookmark: (note: string) => void;
  onTapSeek: (ms: number) => void;
  onToast: (msg: string) => void;
}

export function EpisodeDetailSections({
  episode,
  positionMs,
  summary,
  chapters,
  bookmarks,
  transcript,
  aiBusy,
  onGenerateSummary,
  onGenerateChapters,
  onTranscriptChange,
  onOpenSettings,
  onAddBookmark,
  onTapSeek,
  onToast,
}: EpisodeDetailSectionsProps) {
  const [bookmarkNote, setBookmarkNote] = useState('');
  const [transcriptOpen, setTranscriptOpen] = useState(false);

  return (
    <>
      {/* Smart Summary (BYOK) */}
      <section className="card" style={{ marginBottom: 14, display: 'grid', gap: 10 }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8 }}>
          <h2 className="section-title">Resumo Inteligente</h2>
          <button type="button" className="btn-secondary" disabled={aiBusy} onClick={onGenerateSummary}>
            <Sparkles size={16} color="var(--ai)" /> {aiBusy ? 'A gerar...' : 'Gerar (BYOK)'}
          </button>
        </div>
        {summary ? (
          <div style={{ display: 'grid', gap: 8, fontSize: 14, lineHeight: 1.5 }}>
            <p style={{ margin: 0 }}>{summary.executiveSummary}</p>
            {summary.keyTakeaways.length > 0 && (
              <ul style={{ margin: 0, paddingLeft: 18, color: 'var(--text-secondary)' }}>
                {summary.keyTakeaways.map((item, i) => (
                  <li key={i}>{item}</li>
                ))}
              </ul>
            )}
          </div>
        ) : (
          <p style={{ margin: 0, fontSize: 13, color: 'var(--text-secondary)' }}>
            Gere um resumo executivo usando a sua própria chave Gemini, OpenAI ou Groq.
          </p>
        )}
      </section>

      {/* Functional Chapters (tap-to-seek) */}
      <section className="card" style={{ marginBottom: 14, display: 'grid', gap: 10 }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8 }}>
          <h2 className="section-title">Capítulos ({chapters.length})</h2>
          <button type="button" className="btn-secondary" disabled={aiBusy} onClick={onGenerateChapters}>
            <Sparkles size={16} color="var(--ai)" /> Gerar (BYOK)
          </button>
        </div>
        {chapters.length === 0 ? (
          <p style={{ margin: 0, fontSize: 13, color: 'var(--text-secondary)' }}>
            Sem capítulos neste feed. Pode gerá-los com a sua chave de IA.
          </p>
        ) : (
          <div style={{ display: 'grid', gap: 6 }}>
            {chapters.map((ch, idx) => (
              <button
                key={`${ch.startTimeMs}-${idx}`}
                type="button"
                className="btn-secondary"
                style={{ justifyContent: 'flex-start', textAlign: 'left' }}
                onClick={() => onTapSeek(ch.startTimeMs)}
              >
                <span className="tabular" style={{ color: 'var(--primary)', fontWeight: 800, minWidth: 46 }}>
                  {formatDurationMs(ch.startTimeMs)}
                </span>
                <span className="truncate-1">{ch.title}</span>
              </button>
            ))}
          </div>
        )}
      </section>

      {/* Quick Bookmark */}
      <section className="card" style={{ marginBottom: 14, display: 'grid', gap: 10 }}>
        <h2 className="section-title">Marcadores ({bookmarks.length})</h2>
        <div style={{ display: 'flex', gap: 8 }}>
          <input
            className="input-field"
            value={bookmarkNote}
            onChange={(e) => setBookmarkNote(e.target.value)}
            placeholder="Nota no minuto atual..."
          />
          <button
            type="button"
            className="btn-primary"
            aria-label="Guardar marcador"
            onClick={() => {
              onAddBookmark(bookmarkNote);
              setBookmarkNote('');
            }}
          >
            <BookmarkPlus size={18} />
          </button>
        </div>
        {bookmarks.map((bm) => (
          <button
            key={bm.id}
            type="button"
            className="btn-secondary"
            style={{ justifyContent: 'flex-start', textAlign: 'left' }}
            onClick={() => onTapSeek(bm.timestampMs)}
          >
            <span className="tabular" style={{ color: 'var(--primary)', fontWeight: 800 }}>
              {formatDurationMs(bm.timestampMs)}
            </span>
            <span className="truncate-1">{bm.note}</span>
          </button>
        ))}
      </section>

      {/* Creator-First Transcript (Lazy Load) & BYOK Fallback */}
      <section className="card" style={{ display: 'grid', gap: 10 }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
          <h2 className="section-title">Transcrição</h2>
          <button
            type="button"
            className="btn-secondary"
            style={{ minHeight: 48 }}
            onClick={() => setTranscriptOpen((prev) => !prev)}
            data-testid="detail_transcript_toggle_btn"
          >
            {transcriptOpen ? 'Ocultar transcrição' : 'Abrir transcrição'}
          </button>
        </div>
        {transcriptOpen ? (
          <PlayerTranscriptPanel
            episode={episode}
            enabled={transcriptOpen}
            positionMs={positionMs}
            externalTranscript={transcript}
            maxHeight={360}
            onSeekToMs={onTapSeek}
            onOpenSettings={onOpenSettings}
            onTranscriptChange={onTranscriptChange}
            onToast={onToast}
          />
        ) : (
          <p style={{ margin: 0, fontSize: 13, color: 'var(--text-secondary)' }}>
            {episode.transcriptUrl
              ? 'Transcrição disponível no feed RSS. Toque em "Abrir transcrição" para carregar.'
              : 'Toque em "Abrir transcrição" para verificar ou gerar com a tua chave de IA.'}
          </p>
        )}
      </section>
    </>
  );
}
