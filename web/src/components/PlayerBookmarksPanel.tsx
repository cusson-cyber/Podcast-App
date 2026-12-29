import { useState } from 'react';
import { BookmarkPlus, Trash2 } from 'lucide-react';
import { formatDurationMs } from '../services/rssAndProxy';
import type { Bookmark, PodcastEpisode } from '../types/models';

export function PlayerBookmarksPanel({
  episode,
  bookmarks,
  positionMs,
  onAddBookmark,
  onRemoveBookmark,
  onSeekMs,
}: {
  episode: PodcastEpisode;
  bookmarks: Bookmark[];
  positionMs: number;
  onAddBookmark: (episode: PodcastEpisode, timestampMs: number, note: string) => void;
  onRemoveBookmark: (bookmarkId: string) => void;
  onSeekMs: (ms: number) => void;
}) {
  const [note, setNote] = useState('');

  return (
    <div style={{ display: 'grid', gap: 8 }}>
      <form
        onSubmit={(e) => {
          e.preventDefault();
          onAddBookmark(episode, positionMs, note.trim() || 'Marcador do leitor');
          setNote('');
        }}
        style={{ display: 'flex', gap: 6 }}
      >
        <input
          className="input-field"
          style={{ minHeight: 42 }}
          value={note}
          onChange={(e) => setNote(e.target.value)}
          placeholder={`Nota em ${formatDurationMs(positionMs)}...`}
        />
        <button type="submit" className="btn-primary" style={{ minHeight: 42 }} aria-label="Guardar marcador">
          <BookmarkPlus size={16} />
        </button>
      </form>

      {bookmarks.length === 0 ? (
        <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
          Sem marcadores neste episódio. Guarde momentos importantes com um toque.
        </div>
      ) : (
        bookmarks.map((bm) => (
          <div
            key={bm.id}
            style={{
              display: 'flex',
              alignItems: 'center',
              gap: 8,
              padding: '6px 8px',
              borderRadius: 10,
              border: '0.75px solid var(--outline-hairline)',
              background: 'var(--bg)',
            }}
          >
            <button
              type="button"
              style={{ flex: 1, minWidth: 0, textAlign: 'left', display: 'grid', gap: 2 }}
              onClick={() => onSeekMs(bm.timestampMs)}
            >
              <span className="tabular" style={{ fontSize: 11, fontWeight: 800, color: 'var(--primary)' }}>
                {formatDurationMs(bm.timestampMs)}
              </span>
              <span style={{ fontSize: 12.5 }} className="truncate-2">
                {bm.note || 'Marcador'}
              </span>
            </button>
            <button
              type="button"
              className="touch-target"
              onClick={() => onRemoveBookmark(bm.id)}
              aria-label="Remover marcador"
            >
              <Trash2 size={15} />
            </button>
          </div>
        ))
      )}
    </div>
  );
}
