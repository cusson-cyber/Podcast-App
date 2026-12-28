import { useMemo, useState, type FormEvent } from 'react';
import { ArrowLeft, History, ListMusic, Play, Plus, Sparkles, Trash2 } from 'lucide-react';
import { PlaylistDetailModal } from '../components/FiltersPlaylistModals';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import type { PodcastEpisode } from '../types/models';

export { FiltersView } from './FiltersView';

export function PlaylistsView({
  onBack,
  onOpenEpisode,
}: {
  onBack?: () => void;
  onOpenEpisode: (ep: PodcastEpisode) => void;
}) {
  const {
    state,
    downloadedMap,
    downloadingIds,
    createPlaylist,
    deletePlaylist,
    toggleEpisodeInPlaylist,
    deleteMagicMix,
    removeEpisodeFromMagicMix,
    toggleQueue,
    queuePlayNext,
    applySmartQueue,
    toggleSavedEpisode,
    downloadEpisode,
    removeDownload,
    markCompleted,
    archiveEpisode,
    unarchiveEpisode,
    mergeEpisodes,
  } = useAppState();
  const { currentItem, isPlaying, playEpisode, togglePlayPause } = useAudioEngine();
  const [name, setName] = useState('');
  const [selectedPlaylistId, setSelectedPlaylistId] = useState<string | null>(null);
  const [selectedMixId, setSelectedMixId] = useState<string | null>(null);

  const completedSet = useMemo(() => new Set(state.completedEpisodeIds), [state.completedEpisodeIds]);
  const archivedSet = useMemo(() => new Set(state.archivedEpisodeIds), [state.archivedEpisodeIds]);
  const savedSet = useMemo(() => new Set(state.savedEpisodeIds), [state.savedEpisodeIds]);
  const queueSet = useMemo(() => new Set(state.queue), [state.queue]);
  const activeEpisodeId = currentItem?.kind === 'episode' ? currentItem.episode.id : null;

  const resolveEpisodes = (ids: string[]) => {
    const byId = new Map(state.episodes.map((e) => [e.id, e]));
    return ids.map((id) => byId.get(id)).filter((e): e is PodcastEpisode => Boolean(e));
  };

  const playList = (eps: PodcastEpisode[]) => {
    if (eps.length === 0) return;
    mergeEpisodes(eps);
    if (eps.length > 1) applySmartQueue(eps.slice(1).map((e) => e.id), true);
    void playEpisode(eps[0], state.episodeProgress[eps[0].id] ?? 0);
  };

  const handlers = {
    activeEpisodeId,
    isPlaying,
    progressMap: state.episodeProgress,
    completedSet,
    downloadedMap,
    downloadingIds,
    queueSet,
    savedSet,
    archivedSet,
    onPlayEpisode: (ep: PodcastEpisode) =>
      activeEpisodeId === ep.id
        ? togglePlayPause()
        : void playEpisode(ep, state.episodeProgress[ep.id] ?? 0),
    onOpenEpisode,
    onToggleQueue: toggleQueue,
    onPlayNext: queuePlayNext,
    onToggleSave: toggleSavedEpisode,
    onToggleDownload: (ep: PodcastEpisode) =>
      downloadedMap[ep.id] ? void removeDownload(ep.id) : void downloadEpisode(ep),
    onMarkPlayed: markCompleted,
    onToggleArchive: (epId: string) =>
      archivedSet.has(epId) ? unarchiveEpisode(epId) : archiveEpisode(epId),
  };

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    if (!name.trim()) return;
    createPlaylist(name);
    setName('');
  };

  const selectedMix = state.magicMixes.find((m) => m.id === selectedMixId) ?? null;
  const selectedPlaylist = state.playlists.find((p) => p.id === selectedPlaylistId) ?? null;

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
            <ListMusic size={22} color="var(--playlist)" /> Suas Playlists
          </h1>
          <p className="page-subtitle">Coleções manuais e Magic Mixes (IA)</p>
        </div>
      </header>

      <form onSubmit={handleSubmit} className="card" style={{ display: 'flex', gap: 8, marginBottom: 14 }}>
        <input className="input-field" value={name} onChange={(e) => setName(e.target.value)} placeholder="Nome da nova playlist..." />
        <button type="submit" className="btn-primary"><Plus size={18} /> Criar</button>
      </form>

      {state.magicMixes.length > 0 && (
        <section style={{ display: 'grid', gap: 8, marginBottom: 18 }}>
          <h2 className="section-title" style={{ color: 'var(--ai)' }}>Magic Mixes (IA)</h2>
          {state.magicMixes.map((mix) => {
            const eps = resolveEpisodes(mix.episodeIds);
            return (
              <article key={mix.id} className="filters-playlist-row" onClick={() => setSelectedMixId(mix.id)}>
                <div style={{ display: 'flex', alignItems: 'center', gap: 12, minWidth: 0, flex: 1 }}>
                  <Sparkles size={20} color="var(--ai)" />
                  <div style={{ minWidth: 0 }}>
                    <div style={{ fontSize: 15, fontWeight: 700 }} className="truncate-1">{mix.title}</div>
                    <div style={{ fontSize: 12, color: 'var(--text-secondary)' }} className="truncate-1">
                      {mix.episodeIds.length} episódio(s) · {mix.subtitle || 'Magic Mix'}
                    </div>
                  </div>
                </div>
                <div style={{ display: 'flex', alignItems: 'center', gap: 2 }}>
                  <button type="button" className="touch-target" aria-label="Apagar Magic Mix" onClick={(e) => { e.stopPropagation(); deleteMagicMix(mix.id); }}>
                    <Trash2 size={17} />
                  </button>
                  <button type="button" className="touch-target" aria-label="Reproduzir Magic Mix" style={{ color: 'var(--ai)' }} onClick={(e) => { e.stopPropagation(); playList(eps); }}>
                    <Play size={18} />
                  </button>
                </div>
              </article>
            );
          })}
        </section>
      )}

      <section style={{ display: 'grid', gap: 8 }}>
        <h2 className="section-title">Suas Coleções</h2>
        {state.playlists.length === 0 && state.magicMixes.length === 0 ? (
          <div className="card" style={{ textAlign: 'center', padding: 26, color: 'var(--text-secondary)', fontSize: 13 }}>
            Nenhuma playlist ainda. Crie uma acima ou use o Magic Mix!
          </div>
        ) : (
          state.playlists.map((pl) => {
            const eps = resolveEpisodes(pl.episodeIds);
            return (
              <article key={pl.id} className="filters-playlist-row" onClick={() => setSelectedPlaylistId(pl.id)}>
                <div style={{ display: 'flex', alignItems: 'center', gap: 12, minWidth: 0, flex: 1 }}>
                  <ListMusic size={20} color="var(--primary)" />
                  <div style={{ minWidth: 0 }}>
                    <div style={{ fontSize: 15, fontWeight: 700 }} className="truncate-1">{pl.name}</div>
                    <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
                      {pl.episodeIds.length} episódio(s) · Criada por você
                    </div>
                  </div>
                </div>
                <div style={{ display: 'flex', alignItems: 'center', gap: 2 }}>
                  <button type="button" className="touch-target" aria-label="Apagar playlist" onClick={(e) => { e.stopPropagation(); deletePlaylist(pl.id); }}>
                    <Trash2 size={17} />
                  </button>
                  <button type="button" className="touch-target" aria-label="Reproduzir playlist" style={{ color: 'var(--primary)' }} onClick={(e) => { e.stopPropagation(); playList(eps); }}>
                    <Play size={18} />
                  </button>
                </div>
              </article>
            );
          })
        )}
      </section>

      {selectedMix && (
        <PlaylistDetailModal
          title={selectedMix.title}
          episodes={resolveEpisodes(selectedMix.episodeIds)}
          handlers={handlers}
          onPlayAll={() => playList(resolveEpisodes(selectedMix.episodeIds))}
          onRemoveEpisode={(epId) => removeEpisodeFromMagicMix(selectedMix.id, epId)}
          onDeletePlaylist={() => deleteMagicMix(selectedMix.id)}
          onClose={() => setSelectedMixId(null)}
        />
      )}
      {selectedPlaylist && (
        <PlaylistDetailModal
          title={selectedPlaylist.name}
          episodes={resolveEpisodes(selectedPlaylist.episodeIds)}
          handlers={handlers}
          onPlayAll={() => playList(resolveEpisodes(selectedPlaylist.episodeIds))}
          onRemoveEpisode={(epId) => toggleEpisodeInPlaylist(selectedPlaylist.id, epId)}
          onDeletePlaylist={() => deletePlaylist(selectedPlaylist.id)}
          onClose={() => setSelectedPlaylistId(null)}
        />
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
              <button type="button" className="touch-target" style={{ color: 'var(--primary)' }} onClick={(e) => { e.stopPropagation(); void playEpisode(ep, state.episodeProgress[ep.id] ?? 0); }}>
                <Play size={18} />
              </button>
            </article>
          ))}
        </div>
      )}
    </div>
  );
}
