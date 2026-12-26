import { BookmarkPlus, Sparkles } from 'lucide-react';
import { useState } from 'react';
import { formatDurationMs } from '../services/rssAndProxy';
import type {
  Bookmark,
  EpisodeChapter,
  EpisodeSmartSummary,
  EpisodeTranscript,
} from '../types/models';

interface EpisodeDetailSectionsProps {
  summary: EpisodeSmartSummary | null;
  chapters: EpisodeChapter[];
  bookmarks: Bookmark[];
  transcript: EpisodeTranscript | null;
  aiBusy: boolean;
  onGenerateSummary: () => void;
  onGenerateChapters: () => void;
  onStartTranscription: () => void;
  onAddBookmark: (note: string) => void;
  onTapSeek: (ms: number) => void;
}

export function EpisodeDetailSections({
  summary,
  chapters,
  bookmarks,
  transcript,
  aiBusy,
  onGenerateSummary,
  onGenerateChapters,
  onStartTranscription,
  onAddBookmark,
  onTapSeek,
}: EpisodeDetailSectionsProps) {
  const [bookmarkNote, setBookmarkNote] = useState('');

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

      {/* Creator-First Transcript & Progressive AI Fallback */}
      <section className="card" style={{ display: 'grid', gap: 10 }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
          <h2 className="section-title">Transcrição</h2>
          <button type="button" className="btn-secondary" onClick={onStartTranscription}>
            <Sparkles size={16} color="var(--ai)" /> Transcrever (BYOK)
          </button>
        </div>
        {transcript?.status === 'LOADING' && (
          <div className="signal-bar">
            <div className="signal-bar-fill indeterminate" style={{ background: 'var(--ai)' }} />
          </div>
        )}
        {transcript?.cues?.length ? (
          <div style={{ display: 'grid', gap: 8, maxHeight: 360, overflowY: 'auto' }}>
            {transcript.status === 'PARTIAL' && (
              <div style={{ fontSize: 12, color: 'var(--ai)', fontWeight: 700 }}>
                Transcrição progressiva em curso...
              </div>
            )}
            {transcript.cues.map((cue) => (
              <button
                key={cue.index}
                type="button"
                style={{
                  textAlign: 'left',
                  padding: '8px 10px',
                  borderRadius: 'var(--radius-sm)',
                  border: '1px solid var(--outline)',
                  background: 'var(--bg)',
                  display: 'flex',
                  gap: 10,
                  alignItems: 'flex-start',
                }}
                onClick={() => onTapSeek(cue.startMs)}
              >
                <span className="tabular" style={{ fontSize: 11, fontWeight: 800, color: 'var(--primary)', minWidth: 42 }}>
                  {formatDurationMs(cue.startMs)}
                </span>
                <span style={{ fontSize: 13, lineHeight: 1.45 }}>
                  {cue.speaker ? <strong>{cue.speaker}: </strong> : null}
                  {cue.text}
                </span>
              </button>
            ))}
          </div>
        ) : (
          <p style={{ margin: 0, fontSize: 13, color: 'var(--text-secondary)' }}>
            A Lydra verifica primeiro transcrições do criador no RSS (`VTT`/`SRT`/`JSON`/`TXT`). Se
            não existir, pode iniciar a transcrição progressiva com a sua própria chave de IA.
          </p>
        )}
      </section>
    </>
  );
}
