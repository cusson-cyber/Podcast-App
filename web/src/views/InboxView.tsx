import { useMemo, useState } from 'react';
import { Archive, ArrowLeft, Inbox, ListEnd, ListStart, Play, Undo2 } from 'lucide-react';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import type { PodcastEpisode } from '../types/models';

interface InboxViewProps {
  onBack?: () => void;
  onOpenEpisode: (episode: PodcastEpisode) => void;
}

export function InboxView({ onBack, onOpenEpisode }: InboxViewProps) {
  const { state, queuePlayNext, queuePlayLast, archiveEpisode, unarchiveEpisode } = useAppState();
  const { playEpisode } = useAudioEngine();
  const [tab, setTab] = useState<'inbox' | 'archived'>('inbox');

  const inboxEpisodes = useMemo(() => {
    const archived = new Set(state.archivedEpisodeIds);
    const completed = new Set(state.completedEpisodeIds);
    return state.episodes.filter((ep) => !archived.has(ep.id) && !completed.has(ep.id));
  }, [state.archivedEpisodeIds, state.completedEpisodeIds, state.episodes]);

  const archivedEpisodes = useMemo(() => {
    const archived = new Set(state.archivedEpisodeIds);
    return state.episodes.filter((ep) => archived.has(ep.id));
  }, [state.archivedEpisodeIds, state.episodes]);

  const list = tab === 'inbox' ? inboxEpisodes : archivedEpisodes;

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
            <Inbox size={22} color="var(--primary)" /> Caixa de Entrada
          </h1>
          <p className="page-subtitle">Triagem rápida para a fila (estilo Castro)</p>
        </div>
      </header>

      <div className="segmented">
        <button
          type="button"
          className={tab === 'inbox' ? 'active' : ''}
          onClick={() => setTab('inbox')}
          data-testid="inbox_tab_active"
        >
          Por triar ({inboxEpisodes.length})
        </button>
        <button
          type="button"
          className={tab === 'archived' ? 'active' : ''}
          onClick={() => setTab('archived')}
          data-testid="inbox_tab_archived"
        >
          Arquivados ({archivedEpisodes.length})
        </button>
      </div>

      {list.length === 0 ? (
        <div className="card" style={{ textAlign: 'center', padding: 28, color: 'var(--text-secondary)', fontSize: 13 }}>
          {tab === 'inbox'
            ? 'Caixa de entrada limpa. Todos os episódios foram triados.'
            : 'Nenhum episódio arquivado.'}
        </div>
      ) : (
        <div style={{ display: 'grid', gap: 10 }}>
          {list.map((ep) => (
            <article key={ep.id} className="card" style={{ display: 'grid', gap: 10 }}>
              <div
                style={{ display: 'flex', gap: 12, alignItems: 'center', cursor: 'pointer' }}
                onClick={() => onOpenEpisode(ep)}
              >
                <img
                  src={ep.creatorAvatar || '/icon.svg'}
                  alt={ep.title}
                  style={{ width: 54, height: 54, borderRadius: 10, objectFit: 'cover', flexShrink: 0 }}
                  onError={(e) => {
                    e.currentTarget.src = '/icon.svg';
                  }}
                />
                <div style={{ flex: 1, minWidth: 0 }}>
                  <div style={{ fontSize: 14, fontWeight: 700 }} className="truncate-2">
                    {ep.title}
                  </div>
                  <div style={{ fontSize: 12, color: 'var(--text-secondary)', marginTop: 2 }} className="truncate-1">
                    {ep.creatorName} · {ep.fullDuration}
                  </div>
                </div>
                <button
                  type="button"
                  className="touch-target"
                  aria-label="Ouvir agora"
                  style={{ color: 'var(--primary)' }}
                  onClick={(e) => {
                    e.stopPropagation();
                    playEpisode(ep, state.episodeProgress[ep.id] ?? 0);
                  }}
                >
                  <Play size={18} />
                </button>
              </div>

              {tab === 'inbox' ? (
                <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr 1fr', gap: 8 }}>
                  <button
                    type="button"
                    className="btn-secondary"
                    style={{ fontSize: 12 }}
                    onClick={() => queuePlayNext(ep.id)}
                  >
                    <ListStart size={15} /> A seguir
                  </button>
                  <button
                    type="button"
                    className="btn-secondary"
                    style={{ fontSize: 12 }}
                    onClick={() => queuePlayLast(ep.id)}
                  >
                    <ListEnd size={15} /> Fim fila
                  </button>
                  <button
                    type="button"
                    className="btn-secondary"
                    style={{ fontSize: 12 }}
                    onClick={() => archiveEpisode(ep.id)}
                  >
                    <Archive size={15} /> Arquivar
                  </button>
                </div>
              ) : (
                <button
                  type="button"
                  className="btn-secondary"
                  onClick={() => unarchiveEpisode(ep.id)}
                >
                  <Undo2 size={15} /> Devolver à entrada
                </button>
              )}
            </article>
          ))}
        </div>
      )}
    </div>
  );
}
