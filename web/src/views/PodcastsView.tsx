import { useMemo, useState } from 'react';
import {
  ArrowDown,
  ArrowUp,
  Columns2,
  Filter,
  FolderKanban,
  FolderPlus,
  Globe,
  GripVertical,
  History,
  Inbox,
  LayoutGrid,
  List,
  ListMusic,
  Plus,
  Radio,
  Settings,
  Users,
} from 'lucide-react';
import { ContinueListeningCarousel } from '../components/ContinueListeningCarousel';
import { GlobalSearchModal } from '../components/GlobalSearchModal';
import { PodcastArtwork } from '../components/PodcastArtwork';
import { PodcastsImportDrawer } from '../components/PodcastsImportDrawer';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import { formatAuthError, isFirebaseConfigured, signInWithGoogle } from '../services/firebaseClient';
import { normalizeFeedUrlKey } from '../services/subscriptionMatch';
import type { AppScreen, PodcastChannel, PodcastEpisode } from '../types/models';

interface PodcastsViewProps {
  onNavigate: (screen: AppScreen) => void;
  onOpenChannel: (channel: PodcastChannel) => void;
  onOpenEpisode?: (episode: PodcastEpisode) => void;
  inboxCount: number;
}

export function PodcastsView({
  onNavigate,
  onOpenChannel,
  onOpenEpisode,
  inboxCount,
}: PodcastsViewProps) {
  const {
    state,
    user,
    createCollectionFolder,
    toggleChannelInCollection,
    reorderChannel,
    moveChannelToIndex,
    setPodcastGridMode,
    getEffectiveCategory,
    showToast,
  } = useAppState();
  const { currentItem, isPlaying, playEpisode } = useAudioEngine();

  const [activeCollection, setActiveCollection] = useState<string>('ALL');
  const [newCollection, setNewCollection] = useState('');
  const [showImport, setShowImport] = useState(false);
  const [showGlobalSearch, setShowGlobalSearch] = useState(false);
  const [showNewFolderInput, setShowNewFolderInput] = useState(false);
  const [dragIdx, setDragIdx] = useState<number | null>(null);

  const isPlayingRadio = currentItem?.kind === 'radio' && isPlaying;
  const viewMode = state.podcastGridMode;

  const cycleViewMode = () => {
    const next = viewMode === 'grid3' ? 'grid2' : viewMode === 'grid2' ? 'list' : 'grid3';
    setPodcastGridMode(next);
  };

  const inProgressEpisodes = useMemo(() => {
    const completedSet = new Set(state.completedEpisodeIds);
    const historyIndex = new Map<string, number>();
    state.historyEpisodeIds.forEach((id, idx) => historyIndex.set(id, idx));
    return state.episodes
      .filter((ep) => (state.episodeProgress[ep.id] || 0) > 0 && !completedSet.has(ep.id))
      .sort((a, b) => (historyIndex.get(a.id) ?? 99999) - (historyIndex.get(b.id) ?? 99999))
      .slice(0, 10);
  }, [state.completedEpisodeIds, state.episodeProgress, state.episodes, state.historyEpisodeIds]);

  const channelMetrics = useMemo(() => {
    const completed = new Set(state.completedEpisodeIds);
    const map = new Map<string, { unplayed: number; progressPct: number; hasStarted: boolean }>();
    for (const ch of state.subscribedChannels) {
      const chFeed = normalizeFeedUrlKey(ch.feedUrl);
      const eps = state.episodes.filter((ep) => {
        const epFeed = normalizeFeedUrlKey(ep.feedUrl);
        if (chFeed && epFeed) return epFeed === chFeed;
        return ep.channelId === ch.id;
      });
      const unplayed = eps.filter((ep) => !completed.has(ep.id)).length;
      const started = eps.some((ep) => (state.episodeProgress[ep.id] || 0) > 0);
      const pct = eps.length > 0 ? Math.round(((eps.length - unplayed) / eps.length) * 100) : 0;
      map.set(ch.id, { unplayed, progressPct: pct, hasStarted: started });
    }
    return map;
  }, [state.completedEpisodeIds, state.episodeProgress, state.episodes, state.subscribedChannels]);

  const visibleChannels =
    activeCollection === 'ALL'
      ? state.subscribedChannels
      : state.subscribedChannels.filter((c) => {
          const cf = state.collectionFolders.find((f) => f.id === activeCollection);
          return cf?.feedUrls.includes(c.feedUrl);
        });

  return (
    <div>
      {/* Android PodcastsTabTopBar replica */}
      <header className="page-header" style={{ marginBottom: 10 }}>
        <div>
          <h1 className="page-title" style={{ letterSpacing: '-0.03em' }}>Podcasts</h1>
          <p className="page-subtitle" style={{ fontSize: 12, fontWeight: 700 }}>
            {state.subscribedChannels.length} canais · {inboxCount} novos
          </p>
        </div>
        <div style={{ display: 'flex', alignItems: 'center' }}>
          <button
            type="button"
            className="android-icon-btn"
            onClick={() => setShowGlobalSearch(true)}
            aria-label="Pesquisa global"
            data-testid="podcasts_global_search_btn"
          >
            <span className="android-icon-btn-box circular" style={{ color: 'var(--primary)' }}>
              <Globe size={19} />
            </span>
          </button>
          <button
            type="button"
            className={`android-icon-btn${showImport ? ' active' : ''}`}
            onClick={() => setShowImport((v) => !v)}
            aria-label="Importar ou exportar RSS e OPML"
            data-testid="podcasts_import_btn"
          >
            <span className="android-icon-btn-box">
              <Plus size={19} />
            </span>
          </button>
          <button
            type="button"
            className="android-icon-btn"
            onClick={cycleViewMode}
            aria-label="Alternar grelha 3, grelha 2 e lista"
            data-testid="podcasts_grid_toggle_btn"
          >
            <span className="android-icon-btn-box">
              {viewMode === 'grid3' ? (
                <LayoutGrid size={18} />
              ) : viewMode === 'grid2' ? (
                <Columns2 size={18} />
              ) : (
                <List size={18} />
              )}
            </span>
          </button>
          <button
            type="button"
            className="android-icon-btn"
            onClick={() => onNavigate({ name: 'settings' })}
            aria-label="Definições"
          >
            <span className="android-icon-btn-box">
              <Settings size={18} />
            </span>
          </button>
        </div>
      </header>

      {/* Android PodcastsTabTopicsRow replica */}
      <div className="chip-row" style={{ marginBottom: 12, alignItems: 'center' }}>
        <span className="quick-chip-wrap">
          <button
            type="button"
            className={`quick-chip${activeCollection === 'ALL' ? ' selected' : ''}`}
            onClick={() => setActiveCollection('ALL')}
          >
            Tudo
          </button>
        </span>
        <span className="quick-chip-wrap">
          <button type="button" className="quick-chip coral" onClick={() => onNavigate({ name: 'radios' })}>
            <Radio size={15} color="var(--primary)" />
            <span style={{ color: isPlayingRadio ? 'var(--primary)' : undefined }}>Rádios</span>
            {isPlayingRadio && <span className="pulsing-dot" style={{ background: 'var(--primary)' }} />}
          </button>
        </span>
        <span className="quick-chip-wrap">
          <button type="button" className="quick-chip live" onClick={() => onNavigate({ name: 'live_streams' })}>
            <Users size={15} color="var(--live-red)" />
            <span>Sala ao vivo</span>
          </button>
        </span>
        <span className="quick-chip-divider" aria-hidden="true" />
        <span className="quick-chip-wrap">
          <button type="button" className="quick-chip" onClick={() => onNavigate({ name: 'inbox' })}>
            <Inbox size={14} color="var(--primary)" /> Entrada ({inboxCount})
          </button>
        </span>
        <span className="quick-chip-wrap">
          <button type="button" className="quick-chip" onClick={() => onNavigate({ name: 'smart_folders' })}>
            <FolderKanban size={14} color="var(--ai)" /> Pastas ({state.smartFolders.length})
          </button>
        </span>
        <span className="quick-chip-wrap">
          <button type="button" className="quick-chip" onClick={() => onNavigate({ name: 'playlists' })}>
            <ListMusic size={14} color="var(--playlist)" /> Playlists ({state.playlists.length})
          </button>
        </span>
        <span className="quick-chip-wrap">
          <button type="button" className="quick-chip" onClick={() => onNavigate({ name: 'filters' })}>
            <Filter size={14} /> Filtros
          </button>
        </span>
        <span className="quick-chip-wrap">
          <button type="button" className="quick-chip" onClick={() => onNavigate({ name: 'history' })}>
            <History size={14} /> Histórico
          </button>
        </span>
      </div>

      {isFirebaseConfigured && !user && (
        <div
          className="card"
          style={{
            marginBottom: 14,
            padding: 12,
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            gap: 10,
            flexWrap: 'wrap',
          }}
        >
          <div style={{ fontSize: 12.5, color: 'var(--text-secondary)', flex: 1, minWidth: 180 }}>
            <strong style={{ color: 'var(--text-primary)' }}>Sincronizar com Android:</strong>{' '}
            entre com Google para manter subscrições, fila e progresso em tempo real.
          </div>
          <button
            type="button"
            className="btn-primary"
            style={{ minHeight: 40, fontSize: 12.5 }}
            data-testid="podcasts_google_signin_btn"
            onClick={() => signInWithGoogle().catch((err) => showToast(formatAuthError(err)))}
          >
            Entrar com Google
          </button>
        </div>
      )}

      <ContinueListeningCarousel
        episodes={inProgressEpisodes}
        episodeProgress={state.episodeProgress}
        onResume={(ep, posMs) => {
          playEpisode(ep, posMs).catch(() => showToast('Áudio indisponível neste browser.'));
        }}
        onOpenEpisode={onOpenEpisode}
      />

      {/* Inline "Suas pastas" Shelf matching Android PodcastsTabFoldersSection */}
      <section style={{ marginBottom: 14 }}>
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: 6 }}>
          <span className="section-label" style={{ margin: 0 }}>Suas pastas</span>
          <button
            type="button"
            className="quick-chip coral"
            style={{ height: 32, fontSize: 11 }}
            onClick={() => setShowNewFolderInput((v) => !v)}
          >
            <FolderPlus size={13} color="var(--primary)" /> + Nova
          </button>
        </div>
        {showNewFolderInput && (
          <form
            onSubmit={(e) => {
              e.preventDefault();
              if (!newCollection.trim()) return;
              createCollectionFolder(newCollection);
              setNewCollection('');
              setShowNewFolderInput(false);
            }}
            style={{ display: 'flex', gap: 6, marginBottom: 8 }}
          >
            <input
              className="input-field"
              value={newCollection}
              onChange={(e) => setNewCollection(e.target.value)}
              placeholder="Nome da nova pasta..."
            />
            <button type="submit" className="btn-primary">Criar</button>
          </form>
        )}
        {state.collectionFolders.length > 0 && (
          <div className="chip-row">
            {state.collectionFolders.map((cf) => (
              <button
                key={cf.id}
                type="button"
                className={`chip${activeCollection === cf.id ? ' selected' : ''}`}
                style={{ minHeight: 40 }}
                onClick={() => setActiveCollection(activeCollection === cf.id ? 'ALL' : cf.id)}
              >
                {cf.name} ({cf.feedUrls.length})
              </button>
            ))}
          </div>
        )}
      </section>

      {/* RSS & OPML Import/Export Drawer */}
      {showImport && <PodcastsImportDrawer onImported={() => setShowImport(false)} />}

      {visibleChannels.length === 0 ? (
        <div className="card" style={{ textAlign: 'center', padding: 28, color: 'var(--text-secondary)', fontSize: 13 }}>
          Nenhum canal aqui. Pesquise em <strong>Descobrir</strong> ou importe um feed RSS.
        </div>
      ) : viewMode !== 'list' ? (
        <div className={`podcasts-bleed-grid${viewMode === 'grid2' ? ' cols-2' : ''}`}>
          {visibleChannels.map((ch, idx) => {
            const metrics = channelMetrics.get(ch.id);
            const unplayed = metrics?.unplayed ?? 0;
            const progressPct = metrics?.progressPct ?? 0;
            return (
              <article
                key={ch.id}
                draggable={activeCollection === 'ALL'}
                onDragStart={() => setDragIdx(idx)}
                onDragOver={(e) => e.preventDefault()}
                onDrop={() => {
                  if (dragIdx !== null && activeCollection === 'ALL') {
                    moveChannelToIndex(dragIdx, idx);
                  }
                  setDragIdx(null);
                }}
                onDragEnd={() => setDragIdx(null)}
                className={`podcast-bleed-card${dragIdx === idx ? ' dragging' : ''}`}
                onClick={() => onOpenChannel(ch)}
                data-testid={`podcast_tile_${ch.id}`}
              >
                <PodcastArtwork
                  src={ch.imageUrl}
                  alt={ch.title}
                  title={ch.title}
                  author={ch.author}
                  feedUrl={ch.feedUrl}
                  className="podcast-bleed-img"
                />
                {unplayed > 0 && (
                  <div className="bleed-badge-cluster">
                    {!metrics?.hasStarted && <span className="bleed-new-pill">NOVO</span>}
                    <span className="bleed-unplayed-badge tabular">{unplayed > 99 ? '99+' : unplayed}</span>
                  </div>
                )}
                <div className="podcast-bleed-scrim">
                  <div style={{ fontSize: 12, fontWeight: 800, color: '#ffffff', lineHeight: 1.2 }} className="truncate-2">
                    {ch.title}
                  </div>
                  <div style={{ fontSize: 10, fontWeight: 600, color: 'rgba(255,255,255,0.74)' }} className="truncate-1">
                    {getEffectiveCategory(ch.id, ch.category)}
                  </div>
                </div>
                {progressPct > 0 && (
                  <div className="bleed-progress-track">
                    <div className="bleed-progress-fill" style={{ width: `${progressPct}%` }} />
                  </div>
                )}
              </article>
            );
          })}
        </div>
      ) : (
        <div style={{ display: 'grid', gap: 8 }}>
          {visibleChannels.map((ch, idx) => (
            <article
              key={ch.id}
              draggable={activeCollection === 'ALL'}
              onDragStart={() => setDragIdx(idx)}
              onDragOver={(e) => e.preventDefault()}
              onDrop={() => {
                if (dragIdx !== null && activeCollection === 'ALL') {
                  moveChannelToIndex(dragIdx, idx);
                }
                setDragIdx(null);
              }}
              className="radio-list-row"
              style={{ cursor: 'pointer', opacity: dragIdx === idx ? 0.55 : 1 }}
              onClick={() => onOpenChannel(ch)}
            >
              {activeCollection === 'ALL' && <GripVertical size={16} color="var(--text-secondary)" />}
              <PodcastArtwork
                src={ch.imageUrl}
                alt={ch.title}
                title={ch.title}
                author={ch.author}
                feedUrl={ch.feedUrl}
                className="radio-list-art"
              />
              <div style={{ flex: 1, minWidth: 0 }}>
                <div style={{ fontSize: 14, fontWeight: 700 }} className="truncate-1">{ch.title}</div>
                <div style={{ fontSize: 12, color: 'var(--text-secondary)' }} className="truncate-1">
                  {ch.author} · {getEffectiveCategory(ch.id, ch.category)}
                </div>
              </div>
              {activeCollection !== 'ALL' ? (
                <button
                  type="button"
                  className="chip"
                  onClick={(e) => {
                    e.stopPropagation();
                    toggleChannelInCollection(activeCollection, ch.feedUrl);
                  }}
                >
                  Remover
                </button>
              ) : (
                <div style={{ display: 'flex' }} onClick={(e) => e.stopPropagation()}>
                  <button type="button" className="touch-target" disabled={idx === 0} onClick={() => reorderChannel(idx, -1)} aria-label="Mover canal para cima">
                    <ArrowUp size={16} />
                  </button>
                  <button type="button" className="touch-target" disabled={idx === visibleChannels.length - 1} onClick={() => reorderChannel(idx, 1)} aria-label="Mover canal para baixo">
                    <ArrowDown size={16} />
                  </button>
                </div>
              )}
            </article>
          ))}
        </div>
      )}

      {showGlobalSearch && (
        <GlobalSearchModal
          onClose={() => setShowGlobalSearch(false)}
          onOpenChannel={onOpenChannel}
          onOpenEpisode={(ep) => onOpenEpisode?.(ep)}
          onOpenPlaylists={() => onNavigate({ name: 'playlists' })}
        />
      )}
    </div>
  );
}
