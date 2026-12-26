import { useMemo, useState } from 'react';
import { Copy, Download, Share2, X } from 'lucide-react';
import {
  buildExportFileName,
  buildStudyExportContent,
  downloadTextFile,
} from '../services/studyExport';
import type {
  Bookmark,
  EpisodeSmartSummary,
  EpisodeTranscript,
  PodcastEpisode,
  StudyExportOptions,
} from '../types/models';

interface ExportStudyModalProps {
  episode: PodcastEpisode;
  summary: EpisodeSmartSummary | null;
  bookmarks: Bookmark[];
  transcript: EpisodeTranscript | null;
  defaultOptions: StudyExportOptions;
  onClose: () => void;
  onToast: (msg: string) => void;
}

export function ExportStudyModal({
  episode,
  summary,
  bookmarks,
  transcript,
  defaultOptions,
  onClose,
  onToast,
}: ExportStudyModalProps) {
  const [opts, setOpts] = useState<StudyExportOptions>(defaultOptions);

  const content = useMemo(
    () => buildStudyExportContent(episode, summary, bookmarks, transcript, opts),
    [bookmarks, episode, opts, summary, transcript]
  );

  const filename = useMemo(() => buildExportFileName(episode, opts.format), [episode, opts.format]);

  const toggle = (key: keyof Omit<StudyExportOptions, 'format'>) => {
    setOpts((prev) => ({ ...prev, [key]: !prev[key] }));
  };

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(content);
      onToast('Exportação copiada para a área de transferência.');
    } catch {
      onToast('Não foi possível copiar automaticamente.');
    }
  };

  const handleShare = async () => {
    if (navigator.share) {
      try {
        await navigator.share({ title: episode.title, text: content });
        return;
      } catch {
        // Fall back to copy.
      }
    }
    await handleCopy();
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div
        className="modal-sheet"
        role="dialog"
        aria-modal="true"
        aria-label="Exportar estudo do episódio"
        onClick={(e) => e.stopPropagation()}
      >
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 12 }}>
          <h2 className="section-title">Exportar Notas e Estudo</h2>
          <button type="button" className="touch-target" onClick={onClose} aria-label="Fechar">
            <X size={20} />
          </button>
        </div>

        <div className="segmented" style={{ marginBottom: 12 }}>
          <button
            type="button"
            className={opts.format === 'md' ? 'active' : ''}
            onClick={() => setOpts((p) => ({ ...p, format: 'md' }))}
          >
            Markdown (.md)
          </button>
          <button
            type="button"
            className={opts.format === 'txt' ? 'active' : ''}
            onClick={() => setOpts((p) => ({ ...p, format: 'txt' }))}
          >
            Texto simples (.txt)
          </button>
        </div>

        <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 8, marginBottom: 14 }}>
          {(
            [
              ['includeSummary', 'Resumo'],
              ['includeChapters', 'Capítulos'],
              ['includeBookmarks', 'Marcadores'],
              ['includeShowNotes', 'Notas do episódio'],
              ['includeTranscript', 'Transcrição'],
            ] as const
          ).map(([key, label]) => (
            <label
              key={key}
              className="card"
              style={{
                display: 'flex',
                alignItems: 'center',
                gap: 8,
                minHeight: 48,
                padding: '8px 12px',
                cursor: 'pointer',
                fontSize: 13,
                fontWeight: 600,
              }}
            >
              <input type="checkbox" checked={opts[key]} onChange={() => toggle(key)} />
              <span>{label}</span>
            </label>
          ))}
        </div>

        <div className="section-label" style={{ marginTop: 4 }}>
          Pré-visualização
        </div>
        <pre
          style={{
            background: 'var(--bg)',
            border: '1px solid var(--outline)',
            borderRadius: 'var(--radius-sm)',
            padding: 12,
            fontSize: 11,
            lineHeight: 1.5,
            maxHeight: 150,
            overflow: 'auto',
            whiteSpace: 'pre-wrap',
            margin: '0 0 14px',
          }}
        >
          {content}
        </pre>

        <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 8 }}>
          <button
            type="button"
            className="btn-primary"
            style={{ gridColumn: '1 / -1' }}
            onClick={() => {
              downloadTextFile(filename, content, opts.format);
              onToast(`Ficheiro "${filename}" transferido.`);
            }}
            data-testid="export_download_btn"
          >
            <Download size={18} /> Guardar {opts.format.toUpperCase()}
          </button>
          <button type="button" className="btn-secondary" onClick={handleCopy}>
            <Copy size={16} /> Copiar
          </button>
          <button type="button" className="btn-secondary" onClick={handleShare}>
            <Share2 size={16} /> Partilhar
          </button>
        </div>
      </div>
    </div>
  );
}
