import { useState, type FormEvent } from 'react';
import { Check, ListMusic, Play, Plus, Trash2, X } from 'lucide-react';
import type { CustomPlaylist, PodcastEpisode } from '../types/models';
import { FiltersEpisodeRow, type FiltersEpisodeRowProps } from './FiltersEpisodeRow';

interface PlaylistEpisodeHandlers {
  activeEpisodeId: string | null;
  isPlaying: boolean;
  progressMap: Record<string, number>;
  completedSet: Set<string>;
  downloadedMap: Record<string, unknown>;
  downloadingIds: Record<string, boolean>;
  queueSet: Set<string>;
  savedSet: Set<string>;
  archivedSet: Set<string>;
  onPlayEpisode: (ep: PodcastEpisode) => void;
  onOpenEpisode: (ep: PodcastEpisode) => void;
  onToggleQueue: (epId: string) => void;
  onPlayNext: (epId: string) => void;
  onToggleSave: (epId: string) => void;
  onToggleDownload: (ep: PodcastEpisode) => void;
  onMarkPlayed: (epId: string) => void;
  onToggleArchive: (epId: string) => void;
}

export function PlaylistDetailModal({
  title,
  episodes,
  handlers,
  onPlayAll,
  onRemoveEpisode,
  onDeletePlaylist,
  onClose,
}: {
  title: string;
  episodes: PodcastEpisode[];
  handlers: PlaylistEpisodeHandlers;
  onPlayAll: () => void;
  onRemoveEpisode: (episodeId: string) => void;
  onDeletePlaylist: () => void;
  onClose: () => void;
}) {
  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div
        className="modal-sheet"
        style={{ maxWidth: 640 }}
        role="dialog"
        aria-modal="true"
        aria-label={title}
        onClick={(e) => e.stopPropagation()}
      >
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 12, gap: 10 }}>
          <div style={{ minWidth: 0, flex: 1 }}>
            <h2 className="section-title truncate-1">{title}</h2>
            <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
              {episodes.length === 1 ? '1 episódio' : `${episodes.length} episódios`}
            </div>
          </div>
          <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
            <button
              type="button"
              className="touch-target"
              disabled={episodes.length === 0}
              onClick={() => {
                onPlayAll();
                onClose();
              }}
              aria-label="Reproduzir playlist"
            >
              <span className="filters-play-circle" style={{ background: 'var(--primary)', color: '#fff' }}>
                <Play size={17} />
              </span>
            </button>
            <button
              type="button"
              className="touch-target"
              style={{ color: 'var(--live-red)' }}
              onClick={() => {
                onDeletePlaylist();
                onClose();
              }}
              aria-label="Eliminar lista"
            >
              <Trash2 size={18} />
            </button>
            <button type="button" className="touch-target" onClick={onClose} aria-label="Fechar">
              <X size={19} />
            </button>
          </div>
        </div>

        <div style={{ display: 'grid', gap: 10, maxHeight: '60vh', overflowY: 'auto', marginBottom: 12 }}>
          {episodes.length === 0 ? (
            <div style={{ fontSize: 13, color: 'var(--text-secondary)', textAlign: 'center', padding: 28 }}>
              Esta playlist ainda não tem episódios.
            </div>
          ) : (
            episodes.map((ep) => {
              const rowProps: FiltersEpisodeRowProps = {
                episode: ep,
                isPlaying: handlers.activeEpisodeId === ep.id && handlers.isPlaying,
                progressMs: handlers.progressMap[ep.id] || 0,
                isCompleted: handlers.completedSet.has(ep.id),
                isDownloaded: Boolean(handlers.downloadedMap[ep.id]),
                isDownloading: Boolean(handlers.downloadingIds[ep.id]),
                isQueued: handlers.queueSet.has(ep.id),
                isSaved: handlers.savedSet.has(ep.id),
                isArchived: handlers.archivedSet.has(ep.id),
                onPlay: () => handlers.onPlayEpisode(ep),
                onOpenDetail: () => {
                  onClose();
                  handlers.onOpenEpisode(ep);
                },
                onToggleQueue: () => handlers.onToggleQueue(ep.id),
                onPlayNext: () => handlers.onPlayNext(ep.id),
                onToggleSave: () => handlers.onToggleSave(ep.id),
                onToggleDownload: () => handlers.onToggleDownload(ep),
                onMarkPlayed: () => handlers.onMarkPlayed(ep.id),
                onToggleArchive: () => handlers.onToggleArchive(ep.id),
                onRemoveFromPlaylist: () => onRemoveEpisode(ep.id),
              };
              return <FiltersEpisodeRow key={ep.id} {...rowProps} />;
            })
          )}
        </div>

        <button type="button" className="btn-secondary" style={{ width: '100%' }} onClick={onClose}>
          Fechar
        </button>
      </div>
    </div>
  );
}

export function AddToPlaylistModal({
  episode,
  playlists,
  onToggleEpisode,
  onCreatePlaylist,
  onClose,
}: {
  episode: PodcastEpisode;
  playlists: CustomPlaylist[];
  onToggleEpisode: (playlistId: string, episodeId: string) => void;
  onCreatePlaylist: (name: string) => void;
  onClose: () => void;
}) {
  const [newName, setNewName] = useState('');

  const handleCreate = (e: FormEvent) => {
    e.preventDefault();
    if (!newName.trim()) return;
    onCreatePlaylist(newName.trim());
    setNewName('');
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div
        className="modal-sheet"
        role="dialog"
        aria-modal="true"
        aria-label="Adicionar à playlist"
        onClick={(e) => e.stopPropagation()}
      >
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 10 }}>
          <h2 className="section-title" style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
            <ListMusic size={18} color="var(--playlist)" /> Adicionar à playlist
          </h2>
          <button type="button" className="touch-target" onClick={onClose} aria-label="Fechar">
            <X size={19} />
          </button>
        </div>

        <div style={{ fontSize: 12.5, color: 'var(--text-secondary)', marginBottom: 12 }} className="truncate-1">
          {episode.title}
        </div>

        <div style={{ display: 'grid', gap: 8, maxHeight: 220, overflowY: 'auto', marginBottom: 12 }}>
          {playlists.length === 0 ? (
            <div style={{ fontSize: 12.5, color: 'var(--text-secondary)', textAlign: 'center', padding: 14 }}>
              Ainda não tem playlists. Crie uma abaixo.
            </div>
          ) : (
            playlists.map((pl) => {
              const inside = pl.episodeIds.includes(episode.id);
              return (
                <button
                  key={pl.id}
                  type="button"
                  className="filters-playlist-row"
                  style={{ borderColor: inside ? 'var(--primary)' : undefined }}
                  onClick={() => onToggleEpisode(pl.id, episode.id)}
                >
                  <div style={{ minWidth: 0 }}>
                    <div style={{ fontSize: 14, fontWeight: 700 }} className="truncate-1">{pl.name}</div>
                    <div style={{ fontSize: 11.5, color: 'var(--text-secondary)' }}>
                      {pl.episodeIds.length} episódio(s)
                    </div>
                  </div>
                  {inside ? <Check size={18} color="var(--primary)" /> : <Plus size={18} color="var(--text-secondary)" />}
                </button>
              );
            })
          )}
        </div>

        <form onSubmit={handleCreate} style={{ display: 'flex', gap: 8 }}>
          <input
            className="input-field"
            value={newName}
            onChange={(e) => setNewName(e.target.value)}
            placeholder="Nova playlist..."
          />
          <button type="submit" className="btn-primary">
            <Plus size={16} /> Criar
          </button>
        </form>
      </div>
    </div>
  );
}

export function CreatePlaylistModal({
  onCreate,
  onClose,
}: {
  onCreate: (name: string) => void;
  onClose: () => void;
}) {
  const [name, setName] = useState('');
  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    if (!name.trim()) return;
    onCreate(name.trim());
    onClose();
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div
        className="modal-sheet"
        role="dialog"
        aria-modal="true"
        aria-label="Nova Playlist"
        onClick={(e) => e.stopPropagation()}
      >
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 12 }}>
          <h2 className="section-title">Nova Playlist</h2>
          <button type="button" className="touch-target" onClick={onClose} aria-label="Fechar">
            <X size={19} />
          </button>
        </div>
        <form onSubmit={handleSubmit} style={{ display: 'grid', gap: 12 }}>
          <input
            autoFocus
            className="input-field"
            value={name}
            onChange={(e) => setName(e.target.value)}
            placeholder="Nome da playlist..."
          />
          <button type="submit" className="btn-primary">Criar</button>
        </form>
      </div>
    </div>
  );
}

export function ClearDownloadsConfirmModal({
  onConfirm,
  onClose,
}: {
  onConfirm: () => void;
  onClose: () => void;
}) {
  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div
        className="modal-sheet"
        role="dialog"
        aria-modal="true"
        aria-label="Remover todos os downloads?"
        onClick={(e) => e.stopPropagation()}
      >
        <h2 className="section-title" style={{ marginBottom: 8 }}>Remover todos os downloads?</h2>
        <p style={{ margin: '0 0 16px', fontSize: 13, color: 'var(--text-secondary)', lineHeight: 1.45 }}>
          Os ficheiros de áudio guardados offline serão removidos deste dispositivo e a sua lista será atualizada.
        </p>
        <div style={{ display: 'flex', gap: 8, justifyContent: 'flex-end' }}>
          <button type="button" className="btn-secondary" onClick={onClose}>Cancelar</button>
          <button
            type="button"
            className="btn-primary"
            style={{ background: 'var(--live-red)' }}
            onClick={() => {
              onConfirm();
              onClose();
            }}
          >
            Remover tudo
          </button>
        </div>
      </div>
    </div>
  );
}
