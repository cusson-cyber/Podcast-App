import { useState, type FormEvent } from 'react';
import { ArrowLeft, HardDrive, History, ListMusic, Play, Plus, Trash2 } from 'lucide-react';
import { StorageManagerModal } from '../components/StorageManagerModal';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import { formatBytes } from '../services/offlineStore';
import type { PodcastEpisode } from '../types/models';

export function FiltersView({ onOpenEpisode }: { onOpenEpisode: (ep: PodcastEpisode) => void }) {
  const { state, downloadedMap, removeDownload } = useAppState();
  const { playEpisode } = useAudioEngine();
  const [filter, setFilter] = useState<'in_progress' | 'downloads' | 'likes' | 'unplayed'>('in_progress');
  const [showStorage, setShowStorage] = useState(false);

  const downloadedIds = Object.keys(downloadedMap);
  const totalBytes = Object.values(downloadedMap).reduce((s, m) => s + (m.sizeBytes || 0), 0);

  const list = state.episodes.filter((ep) => {
    if (filter === 'downloads') return Boolean(downloadedMap[ep.id]);
    if (filter === 'likes') return state.likedEpisodeIds.includes(ep.id);
    if (filter === 'in_progress') {
      return (state.episodeProgress[ep.id] || 0) > 0 && !state.completedEpisodeIds.includes(ep.id);
    }
    return !state.completedEpisodeIds.includes(ep.id);
  });

  return (
    <div>
      <header className="page-header">
        <div>
          <h1 className="page-title">Filtros</h1>
          <p className="page-subtitle">Acesso rápido a downloads, progresso e favoritos</p>
        </div>
        <button type="button" className="btn-secondary" onClick={() => setShowStorage(true)}>
          <HardDrive size={16} /> {formatBytes(totalBytes)}
        </button>
      </header>

      <div className="chip-row" style={{ marginBottom: 14 }}>
        <button type="button" className={`chip${filter === 'in_progress' ? ' selected' : ''}`} onClick={() => setFilter('in_progress')}>
          Em curso
        </button>
        <button type="button" className={`chip${filter === 'downloads' ? ' selected' : ''}`} onClick={() => setFilter('downloads')}>
          Downloads ({downloadedIds.length})
        </button>
        <button type="button" className={`chip${filter === 'likes' ? ' selected' : ''}`} onClick={() => setFilter('likes')}>
          Gostos ({state.likedEpisodeIds.length})
        </button>
        <button type="button" className={`chip${filter === 'unplayed' ? ' selected' : ''}`} onClick={() => setFilter('unplayed')}>
          Não ouvidos
        </button>
      </div>

      {list.length === 0 ? (
        <div className="card" style={{ textAlign: 'center', padding: 26, color: 'var(--text-secondary)', fontSize: 13 }}>
          Nenhum episódio neste filtro.
        </div>
      ) : (
        <div style={{ display: 'grid', gap: 10 }}>
          {list.map((ep) => (
            <article key={ep.id} className="card" style={{ display: 'flex', gap: 12, alignItems: 'center', cursor: 'pointer' }} onClick={() => onOpenEpisode(ep)}>
              <img src={ep.creatorAvatar || '/icon.svg'} alt={ep.title} style={{ width: 52, height: 52, borderRadius: 10, objectFit: 'cover', flexShrink: 0 }} onError={(e) => { e.currentTarget.src = '/icon.svg'; }} />
              <div style={{ flex: 1, minWidth: 0 }}>
                <div style={{ fontSize: 14, fontWeight: 700 }} className="truncate-1">{ep.title}</div>
                <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>{ep.creatorName} · {ep.fullDuration}</div>
              </div>
              <button type="button" className="touch-target" style={{ color: 'var(--primary)' }} onClick={(e) => { e.stopPropagation(); playEpisode(ep, state.episodeProgress[ep.id] ?? 0); }}>
                <Play size={18} />
              </button>
              {filter === 'downloads' && (
                <button type="button" className="touch-target" aria-label="Remover download" onClick={(e) => { e.stopPropagation(); removeDownload(ep.id); }}>
                  <Trash2 size={18} />
                </button>
              )}
            </article>
          ))}
        </div>
      )}

      {showStorage && <StorageManagerModal onClose={() => setShowStorage(false)} />}
    </div>
  );
}

export function PlaylistsView({
  onBack,
  onOpenEpisode,
}: {
  onBack?: () => void;
  onOpenEpisode: (ep: PodcastEpisode) => void;
}) {
  const { state, createPlaylist, deletePlaylist, toggleEpisodeInPlaylist } = useAppState();
  const { playEpisode } = useAudioEngine();
  const [name, setName] = useState('');
  const [selectedId, setSelectedId] = useState<string | null>(null);

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    if (!name.trim()) return;
    createPlaylist(name);
    setName('');
  };

  const active = state.playlists.find((p) => p.id === selectedId);

  return (
    <div>
      <header className="page-header" style={{ justifyContent: 'flex-start' }}>
        {onBack && (
          <button type="button" className="icon-btn-uniform" onClick={onBack} aria-label="Voltar">
            <ArrowLeft size={20} />
          </button>
        )}
        <div>
          <h1 className="page-title" style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
            <ListMusic size={22} color="var(--playlist)" /> Playlists
          </h1>
          <p className="page-subtitle">Listas personalizadas de episódios</p>
        </div>
      </header>

      <form onSubmit={handleSubmit} className="card" style={{ display: 'flex', gap: 8, marginBottom: 14 }}>
        <input className="input-field" value={name} onChange={(e) => setName(e.target.value)} placeholder="Nome da nova playlist..." />
        <button type="submit" className="btn-primary"><Plus size={18} /> Criar</button>
      </form>

      {state.playlists.length === 0 ? (
        <div className="card" style={{ textAlign: 'center', padding: 26, color: 'var(--text-secondary)', fontSize: 13 }}>
          Ainda não criou playlists personalizadas.
        </div>
      ) : (
        <div style={{ display: 'grid', gap: 10 }}>
          {state.playlists.map((pl) => (
            <article key={pl.id} className="card" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', cursor: 'pointer', borderColor: selectedId === pl.id ? 'var(--primary)' : undefined }} onClick={() => setSelectedId(selectedId === pl.id ? null : pl.id)}>
              <div>
                <div style={{ fontSize: 15, fontWeight: 700 }}>{pl.name}</div>
                <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>{pl.episodeIds.length} episódio(s)</div>
              </div>
              <button type="button" className="touch-target" aria-label="Apagar playlist" onClick={(e) => { e.stopPropagation(); deletePlaylist(pl.id); }}>
                <Trash2 size={18} />
              </button>
            </article>
          ))}
        </div>
      )}

      {active && (
        <div className="card" style={{ marginTop: 14, display: 'grid', gap: 8 }}>
          <h2 className="section-title">Gerir episódios em &ldquo;{active.name}&rdquo;</h2>
          {state.episodes.slice(0, 12).map((ep) => {
            const inside = active.episodeIds.includes(ep.id);
            return (
              <div key={ep.id} style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                <button type="button" className={`chip${inside ? ' selected' : ''}`} style={{ flex: 1, justifyContent: 'flex-start' }} onClick={() => toggleEpisodeInPlaylist(active.id, ep.id)}>
                  <span className="truncate-1">{inside ? '✓ ' : '+ '}{ep.title}</span>
                </button>
                <button
                  type="button"
                  className="touch-target"
                  aria-label={`Abrir ${ep.title}`}
                  style={{ fontSize: 12, color: 'var(--text-secondary)' }}
                  onClick={() => onOpenEpisode(ep)}
                >
                  Detalhes
                </button>
                <button
                  type="button"
                  className="touch-target"
                  aria-label={`Ouvir ${ep.title}`}
                  onClick={() => playEpisode(ep, state.episodeProgress[ep.id] ?? 0)}
                >
                  <Play size={16} />
                </button>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}

export function HistoryView({ onBack, onOpenEpisode }: { onBack?: () => void; onOpenEpisode: (ep: PodcastEpisode) => void }) {
  const { state } = useAppState();
  const { playEpisode } = useAudioEngine();
  const items = state.historyEpisodeIds
    .map((id) => state.episodes.find((e) => e.id === id))
    .filter((ep): ep is PodcastEpisode => Boolean(ep));

  return (
    <div>
      <header className="page-header" style={{ justifyContent: 'flex-start' }}>
        {onBack && (
          <button type="button" className="icon-btn-uniform" onClick={onBack} aria-label="Voltar">
            <ArrowLeft size={20} />
          </button>
        )}
        <div>
          <h1 className="page-title" style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
            <History size={22} color="var(--primary)" /> Histórico
          </h1>
          <p className="page-subtitle">Últimos episódios reproduzidos</p>
        </div>
      </header>
      {items.length === 0 ? (
        <div className="card" style={{ textAlign: 'center', padding: 26, color: 'var(--text-secondary)', fontSize: 13 }}>
          O seu histórico de reprodução ainda está vazio.
        </div>
      ) : (
        <div style={{ display: 'grid', gap: 10 }}>
          {items.map((ep) => (
            <article key={ep.id} className="card" style={{ display: 'flex', gap: 12, alignItems: 'center', cursor: 'pointer' }} onClick={() => onOpenEpisode(ep)}>
              <div style={{ flex: 1, minWidth: 0 }}>
                <div style={{ fontSize: 14, fontWeight: 700 }} className="truncate-1">{ep.title}</div>
                <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>{ep.creatorName} · {ep.fullDuration}</div>
              </div>
              <button type="button" className="touch-target" style={{ color: 'var(--primary)' }} onClick={(e) => { e.stopPropagation(); playEpisode(ep, state.episodeProgress[ep.id] ?? 0); }}>
                <Play size={18} />
              </button>
            </article>
          ))}
        </div>
      )}
    </div>
  );
}
