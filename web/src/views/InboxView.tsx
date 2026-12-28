import { useMemo, useRef, useState, type PointerEvent } from 'react';
import { Archive, ArrowLeft, Inbox, ListEnd, ListStart, Play, Undo2 } from 'lucide-react';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import { isEpisodeFromSubscribedChannel } from '../services/subscriptionMatch';
import type { PodcastEpisode } from '../types/models';

interface InboxViewProps {
  onBack?: () => void;
  onOpenEpisode: (episode: PodcastEpisode) => void;
}

function SwipeableInboxRow({
  episode,
  progressMs,
  tab,
  onOpen,
  onPlay,
  onPlayNext,
  onPlayLast,
  onArchive,
  onUnarchive,
}: {
  episode: PodcastEpisode;
  progressMs: number;
  tab: 'inbox' | 'archived';
  onOpen: () => void;
  onPlay: () => void;
  onPlayNext: () => void;
  onPlayLast: () => void;
  onArchive: () => void;
  onUnarchive: () => void;
}) {
  const [offsetX, setOffsetX] = useState(0);
  const startXRef = useRef<number | null>(null);

  const onDown = (e: PointerEvent<HTMLElement>) => {
    if (tab !== 'inbox' || (e.target as HTMLElement).closest('button')) return;
    startXRef.current = e.clientX;
  };

  const onMove = (e: PointerEvent<HTMLElement>) => {
    if (startXRef.current === null) return;
    const dx = e.clientX - startXRef.current;
    setOffsetX(Math.max(-96, Math.min(96, dx)));
  };

  const onUp = () => {
    if (startXRef.current === null) return;
    if (offsetX >= 68) onPlayNext();
    else if (offsetX <= -68) onArchive();
    startXRef.current = null;
    setOffsetX(0);
  };

  return (
    <article
      className="card"
      style={{
        padding: '10px 12px',
        display: 'flex',
        gap: 10,
        alignItems: 'center',
        transform: offsetX !== 0 ? `translateX(${offsetX}px)` : undefined,
        borderColor:
          offsetX > 36
            ? 'var(--primary)'
            : offsetX < -36
            ? 'var(--live-red)'
            : undefined,
        transition: startXRef.current === null ? 'transform 160ms ease' : undefined,
      }}
      onPointerDown={onDown}
      onPointerMove={onMove}
      onPointerUp={onUp}
      onPointerCancel={onUp}
    >
      <div
        style={{ display: 'flex', gap: 10, alignItems: 'center', flex: 1, minWidth: 0, cursor: 'pointer' }}
        onClick={onOpen}
      >
        <img
          src={episode.creatorAvatar || '/icon.svg'}
          alt={episode.title}
          style={{ width: 48, height: 48, borderRadius: 10, objectFit: 'cover', flexShrink: 0 }}
          onError={(e) => {
            e.currentTarget.src = '/icon.svg';
          }}
        />
        <div style={{ flex: 1, minWidth: 0 }}>
          <div style={{ fontSize: 13.5, fontWeight: 700 }} className="truncate-2">{episode.title}</div>
          <div style={{ fontSize: 11.5, color: 'var(--text-secondary)', marginTop: 2 }} className="truncate-1">
            {episode.creatorName} · {progressMs > 0 ? 'Em curso' : episode.fullDuration}
          </div>
        </div>
      </div>

      <div style={{ display: 'flex', alignItems: 'center', flexShrink: 0 }}>
        <button
          type="button"
          className="touch-target"
          aria-label="Ouvir agora"
          style={{ color: 'var(--play)' }}
          onClick={onPlay}
        >
          <Play size={18} fill="currentColor" />
        </button>
        {tab === 'inbox' ? (
          <>
            <button type="button" className="touch-target" aria-label="Tocar a seguir" onClick={onPlayNext}>
              <ListStart size={17} color="var(--primary)" />
            </button>
            <button type="button" className="touch-target" aria-label="Fim da fila" onClick={onPlayLast}>
              <ListEnd size={17} />
            </button>
            <button type="button" className="touch-target" aria-label="Arquivar" onClick={onArchive}>
              <Archive size={17} />
            </button>
          </>
        ) : (
          <button type="button" className="touch-target" aria-label="Devolver à entrada" onClick={onUnarchive}>
            <Undo2 size={17} />
          </button>
        )}
      </div>
    </article>
  );
}

export function InboxView({ onBack, onOpenEpisode }: InboxViewProps) {
  const { state, queuePlayNext, queuePlayLast, archiveEpisode, unarchiveEpisode } = useAppState();
  const { playEpisode } = useAudioEngine();
  const [tab, setTab] = useState<'inbox' | 'archived'>('inbox');

  const inboxEpisodes = useMemo(() => {
    const archived = new Set(state.archivedEpisodeIds);
    const completed = new Set(state.completedEpisodeIds);
    return state.episodes.filter(
      (ep) =>
        isEpisodeFromSubscribedChannel(state.subscribedChannels, ep) &&
        !archived.has(ep.id) &&
        !completed.has(ep.id)
    );
  }, [state.archivedEpisodeIds, state.completedEpisodeIds, state.episodes, state.subscribedChannels]);

  const archivedEpisodes = useMemo(() => {
    const archived = new Set(state.archivedEpisodeIds);
    return state.episodes.filter(
      (ep) =>
        isEpisodeFromSubscribedChannel(state.subscribedChannels, ep) && archived.has(ep.id)
    );
  }, [state.archivedEpisodeIds, state.episodes, state.subscribedChannels]);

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
          <p className="page-subtitle">Deslize para a direita (a seguir) ou esquerda (arquivar)</p>
        </div>
      </header>

      <div className="segmented">
        <button type="button" className={tab === 'inbox' ? 'active' : ''} onClick={() => setTab('inbox')} data-testid="inbox_tab_active">
          Por triar ({inboxEpisodes.length})
        </button>
        <button type="button" className={tab === 'archived' ? 'active' : ''} onClick={() => setTab('archived')} data-testid="inbox_tab_archived">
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
        <div style={{ display: 'grid', gap: 8 }}>
          {list.map((ep) => (
            <SwipeableInboxRow
              key={ep.id}
              episode={ep}
              progressMs={state.episodeProgress[ep.id] ?? 0}
              tab={tab}
              onOpen={() => onOpenEpisode(ep)}
              onPlay={() => playEpisode(ep, state.episodeProgress[ep.id] ?? 0)}
              onPlayNext={() => queuePlayNext(ep.id)}
              onPlayLast={() => queuePlayLast(ep.id)}
              onArchive={() => archiveEpisode(ep.id)}
              onUnarchive={() => unarchiveEpisode(ep.id)}
            />
          ))}
        </div>
      )}
    </div>
  );
}
