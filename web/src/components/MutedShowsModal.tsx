import { Eye, EyeOff, X } from 'lucide-react';
import type { MutedShowEntry } from '../services/mutedShowsStore';

interface MutedShowUndoBarProps {
  entry: MutedShowEntry | null;
  onUndo: (entry: MutedShowEntry) => void;
  onDismiss: () => void;
  aboveBottomNav?: boolean;
}

export function MutedShowUndoBar({
  entry,
  onUndo,
  onDismiss,
  aboveBottomNav = false,
}: MutedShowUndoBarProps) {
  if (!entry) return null;
  return (
    <div
      className={`muted-undo-bar${aboveBottomNav ? ' floating' : ''}`}
      role="status"
      aria-live="polite"
      data-testid="muted_show_undo_bar"
    >
      <EyeOff size={18} color="var(--primary)" aria-hidden="true" />
      <span className="muted-undo-text truncate-1">Oculto: {entry.name}</span>
      <button
        type="button"
        className="muted-undo-btn"
        onClick={() => onUndo(entry)}
        data-testid="muted_show_undo_button"
      >
        Desfazer
      </button>
      <button
        type="button"
        className="muted-undo-close"
        onClick={onDismiss}
        aria-label="Fechar aviso"
        data-testid="muted_show_undo_dismiss"
      >
        <X size={18} aria-hidden="true" />
      </button>
    </div>
  );
}

interface MutedShowsModalProps {
  mutedShows: MutedShowEntry[];
  onUnmute: (entry: MutedShowEntry) => void;
  onUnmuteAll: () => void;
  onClose: () => void;
}

export function MutedShowsModal({
  mutedShows,
  onUnmute,
  onUnmuteAll,
  onClose,
}: MutedShowsModalProps) {
  return (
    <div
      className="modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-label="Canais ocultos"
      onClick={onClose}
    >
      <div
        className="modal-sheet muted-shows-sheet"
        onClick={(e) => e.stopPropagation()}
        data-testid="muted_shows_sheet"
      >
        <div className="muted-shows-header">
          <h2 className="muted-shows-title">Canais ocultos ({mutedShows.length})</h2>
          <div style={{ display: 'flex', alignItems: 'center', gap: 4 }}>
            {mutedShows.length > 1 && (
              <button
                type="button"
                className="muted-restore-all-btn"
                onClick={onUnmuteAll}
                data-testid="muted_shows_unmute_all_btn"
              >
                Mostrar todos
              </button>
            )}
            <button
              type="button"
              className="icon-btn-uniform"
              onClick={onClose}
              aria-label="Fechar canais ocultos"
            >
              <X size={20} aria-hidden="true" />
            </button>
          </div>
        </div>

        <p className="muted-shows-subtitle">
          Estes podcasts ficam ocultos em Descobrir e Para Você apenas neste dispositivo.
        </p>

        {mutedShows.length === 0 ? (
          <div className="muted-shows-empty">
            <Eye size={28} color="var(--primary)" aria-hidden="true" />
            <strong>Nenhum canal oculto</strong>
            <span>
              Toque em &ldquo;Menos deste canal&rdquo; em Para Você para ocultar podcasts que não quer ver.
            </span>
          </div>
        ) : (
          <div className="muted-shows-list">
            {mutedShows.map((entry) => (
              <div key={entry.key} className="muted-show-row">
                <div className="muted-show-art" aria-hidden="true">
                  {entry.artworkUrl ? (
                    <img
                      src={entry.artworkUrl}
                      alt=""
                      onError={(e) => {
                        e.currentTarget.style.display = 'none';
                      }}
                    />
                  ) : (
                    <EyeOff size={18} color="var(--primary)" />
                  )}
                </div>
                <span className="muted-show-name truncate-2">{entry.name}</span>
                <button
                  type="button"
                  className="muted-show-restore-btn"
                  onClick={() => onUnmute(entry)}
                  data-testid={`muted_show_restore_${entry.key}`}
                >
                  Mostrar
                </button>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
