import { useEffect, useMemo, useState, type FormEvent } from 'react';
import { Check, Compass, Globe, ListMusic, Play, Plus, Search, X } from 'lucide-react';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import { searchApplePodcasts } from '../services/itunesSearchService';
import { isChannelSubscribed } from '../services/subscriptionMatch';
import type { PodcastChannel, PodcastEpisode } from '../types/models';

interface GlobalSearchModalProps {
  onClose: () => void;
  onOpenChannel: (channel: PodcastChannel) => void;
  onOpenEpisode: (episode: PodcastEpisode) => void;
  onOpenPlaylists: () => void;
}

export function GlobalSearchModal({
  onClose,
  onOpenChannel,
  onOpenEpisode,
  onOpenPlaylists,
}: GlobalSearchModalProps) {
  const { state, toggleSubscribeChannel, importRssFeed, showToast } = useAppState();
  const { playEpisode } = useAudioEngine();

  const [query, setQuery] = useState('');
  const [directoryResults, setDirectoryResults] = useState<PodcastChannel[]>([]);
  const [searching, setSearching] = useState(false);

  const q = query.trim().toLowerCase();

  const localChannels = useMemo(() => {
    if (!q) return state.subscribedChannels.slice(0, 6);
    return state.subscribedChannels
      .filter((c) => `${c.title} ${c.author} ${c.category}`.toLowerCase().includes(q))
      .slice(0, 8);
  }, [q, state.subscribedChannels]);

  const localEpisodes = useMemo(() => {
    if (!q) return [];
    return state.episodes
      .filter((e) => `${e.title} ${e.creatorName} ${e.topic}`.toLowerCase().includes(q))
      .slice(0, 10);
  }, [q, state.episodes]);

  const localPlaylists = useMemo(() => {
    if (!q) return [];
    return state.playlists.filter((p) => p.name.toLowerCase().includes(q)).slice(0, 5);
  }, [q, state.playlists]);

  useEffect(() => {
    if (q.length < 3) {
      setDirectoryResults([]);
      return undefined;
    }
    const id = window.setTimeout(() => {
      setSearching(true);
      searchApplePodcasts(q, 'PT', 10)
        .then(setDirectoryResults)
        .catch(() => undefined)
        .finally(() => setSearching(false));
    }, 350);
    return () => window.clearTimeout(id);
  }, [q]);

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    if (!query.trim()) return;
    setSearching(true);
    try {
      const list = await searchApplePodcasts(query.trim(), 'PT', 15);
      setDirectoryResults(list);
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Erro na pesquisa global.');
    } finally {
      setSearching(false);
    }
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div
        className="modal-sheet"
        style={{ maxWidth: 640 }}
        role="dialog"
        aria-modal="true"
        aria-label="Pesquisa global"
        onClick={(e) => e.stopPropagation()}
        data-testid="global_search_modal"
      >
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 12 }}>
          <h2 className="section-title" style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
            <Globe size={18} color="var(--primary)" /> Pesquisa Global
          </h2>
          <button type="button" className="touch-target" onClick={onClose} aria-label="Fechar">
            <X size={20} />
          </button>
        </div>

        <form onSubmit={handleSubmit} style={{ display: 'flex', gap: 8, marginBottom: 14 }}>
          <input
            autoFocus
            className="input-field"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Subscrições, episódios, playlists ou Apple Podcasts..."
            data-testid="global_search_input"
          />
          <button type="submit" className="btn-primary" disabled={searching} aria-label="Pesquisar">
            <Search size={18} />
          </button>
        </form>

        <div style={{ display: 'grid', gap: 14 }}>
          {localChannels.length > 0 && (
            <section style={{ display: 'grid', gap: 6 }}>
              <div className="section-label" style={{ margin: 0 }}>
                Subscrições ({localChannels.length})
              </div>
              {localChannels.map((ch) => (
                <button
                  key={ch.id}
                  type="button"
                  className="radio-list-row"
                  style={{ width: '100%', textAlign: 'left' }}
                  onClick={() => {
                    onOpenChannel(ch);
                    onClose();
                  }}
                >
                  <img
                    src={ch.imageUrl || '/lydracast-icon.jpg'}
                    alt={ch.title}
                    className="radio-list-art"
                    onError={(e) => {
                      e.currentTarget.src = '/lydracast-icon.jpg';
                    }}
                  />
                  <div style={{ flex: 1, minWidth: 0 }}>
                    <div style={{ fontSize: 13.5, fontWeight: 700 }} className="truncate-1">{ch.title}</div>
                    <div style={{ fontSize: 11.5, color: 'var(--text-secondary)' }} className="truncate-1">{ch.author}</div>
                  </div>
                </button>
              ))}
            </section>
          )}

          {localEpisodes.length > 0 && (
            <section style={{ display: 'grid', gap: 6 }}>
              <div className="section-label" style={{ margin: 0 }}>
                Episódios ({localEpisodes.length})
              </div>
              {localEpisodes.map((ep) => (
                <div
                  key={ep.id}
                  className="radio-list-row"
                  style={{ cursor: 'pointer' }}
                  onClick={() => {
                    onOpenEpisode(ep);
                    onClose();
                  }}
                >
                  <div style={{ flex: 1, minWidth: 0 }}>
                    <div style={{ fontSize: 13.5, fontWeight: 700 }} className="truncate-1">{ep.title}</div>
                    <div style={{ fontSize: 11.5, color: 'var(--text-secondary)' }} className="truncate-1">
                      {ep.creatorName} · {ep.fullDuration}
                    </div>
                  </div>
                  <button
                    type="button"
                    className="touch-target"
                    style={{ color: 'var(--play)' }}
                    aria-label={`Ouvir ${ep.title}`}
                    onClick={(e) => {
                      e.stopPropagation();
                      playEpisode(ep, state.episodeProgress[ep.id] ?? 0);
                    }}
                  >
                    <Play size={18} fill="currentColor" />
                  </button>
                </div>
              ))}
            </section>
          )}

          {localPlaylists.length > 0 && (
            <section style={{ display: 'grid', gap: 6 }}>
              <div className="section-label" style={{ margin: 0 }}>Playlists</div>
              {localPlaylists.map((pl) => (
                <button
                  key={pl.id}
                  type="button"
                  className="radio-list-row"
                  style={{ width: '100%', textAlign: 'left' }}
                  onClick={() => {
                    onOpenPlaylists();
                    onClose();
                  }}
                >
                  <ListMusic size={18} color="var(--playlist)" />
                  <div style={{ flex: 1, minWidth: 0 }}>
                    <div style={{ fontSize: 13.5, fontWeight: 700 }}>{pl.name}</div>
                    <div style={{ fontSize: 11.5, color: 'var(--text-secondary)' }}>
                      {pl.episodeIds.length} episódio(s)
                    </div>
                  </div>
                </button>
              ))}
            </section>
          )}

          {(searching || directoryResults.length > 0) && (
            <section style={{ display: 'grid', gap: 6 }}>
              <div className="section-label" style={{ margin: 0 }}>
                <Compass size={12} style={{ verticalAlign: 'middle', marginRight: 4 }} />
                Apple Podcasts {searching ? '(a pesquisar...)' : `(${directoryResults.length})`}
              </div>
              {directoryResults.map((ch) => {
                const sub = isChannelSubscribed(state.subscribedChannels, ch);
                return (
                  <div
                    key={ch.id}
                    className="radio-list-row"
                    style={{ cursor: 'pointer' }}
                    onClick={() => {
                      onOpenChannel(ch);
                      onClose();
                    }}
                  >
                    <img
                      src={ch.imageUrl || '/lydracast-icon.jpg'}
                      alt={ch.title}
                      className="radio-list-art"
                      onError={(e) => {
                        e.currentTarget.src = '/lydracast-icon.jpg';
                      }}
                    />
                    <div style={{ flex: 1, minWidth: 0 }}>
                      <div style={{ fontSize: 13.5, fontWeight: 700 }} className="truncate-1">{ch.title}</div>
                      <div style={{ fontSize: 11.5, color: 'var(--text-secondary)' }} className="truncate-1">
                        {ch.author} · {ch.category}
                      </div>
                    </div>
                    <button
                      type="button"
                      className={sub ? 'btn-secondary' : 'btn-primary'}
                      style={{ minHeight: 38, fontSize: 12, padding: '0 10px' }}
                      onClick={(e) => {
                        e.stopPropagation();
                        toggleSubscribeChannel(ch);
                        if (!sub) importRssFeed(ch.feedUrl, ch.country, ch.category).catch(() => undefined);
                      }}
                    >
                      {sub ? <><Check size={14} /> Seguir</> : <><Plus size={14} /> Seguir</>}
                    </button>
                  </div>
                );
              })}
            </section>
          )}
        </div>
      </div>
    </div>
  );
}
