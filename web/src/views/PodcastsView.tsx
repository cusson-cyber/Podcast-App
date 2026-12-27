import { useMemo, useRef, useState, type FormEvent } from 'react';
import {
  ArrowDown,
  ArrowUp,
  Compass,
  Filter,
  FolderKanban,
  FolderPlus,
  History,
  Inbox,
  LayoutGrid,
  List,
  ListMusic,
  Plus,
  Radio,
  Rss,
  Settings,
  Upload,
  Users,
} from 'lucide-react';
import { ContinueListeningCarousel } from '../components/ContinueListeningCarousel';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import { formatAuthError, isFirebaseConfigured, signInWithGoogle } from '../services/firebaseClient';
import { parseOpmlFeeds } from '../services/itunesSearchService';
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
    importRssFeed,
    createCollectionFolder,
    toggleChannelInCollection,
    reorderChannel,
    getEffectiveCategory,
    showToast,
  } = useAppState();
  const { currentItem, isPlaying, playEpisode } = useAudioEngine();

  const [viewMode, setViewMode] = useState<'grid' | 'list'>('grid');
  const [activeCollection, setActiveCollection] = useState<string>('ALL');
  const [rssUrl, setRssUrl] = useState('');
  const [newCollection, setNewCollection] = useState('');
  const [showImport, setShowImport] = useState(false);
  const [importing, setImporting] = useState(false);
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  const isPlayingRadio = currentItem?.kind === 'radio' && isPlaying;

  const inProgressEpisodes = useMemo(() => {
    const completedSet = new Set(state.completedEpisodeIds);
    const historyIndex = new Map<string, number>();
    state.historyEpisodeIds.forEach((id, idx) => historyIndex.set(id, idx));
    return state.episodes
      .filter((ep) => {
        const pos = state.episodeProgress[ep.id] || 0;
        return pos > 0 && !completedSet.has(ep.id);
      })
      .sort((a, b) => {
        const ia = historyIndex.get(a.id) ?? Number.MAX_SAFE_INTEGER;
        const ib = historyIndex.get(b.id) ?? Number.MAX_SAFE_INTEGER;
        return ia - ib;
      })
      .slice(0, 10);
  }, [state.completedEpisodeIds, state.episodeProgress, state.episodes, state.historyEpisodeIds]);

  const visibleChannels =
    activeCollection === 'ALL'
      ? state.subscribedChannels
      : state.subscribedChannels.filter((c) => {
          const cf = state.collectionFolders.find((f) => f.id === activeCollection);
          return cf?.feedUrls.includes(c.feedUrl);
        });

  const handleImportRss = async (e: FormEvent) => {
    e.preventDefault();
    if (!rssUrl.trim()) return;
    setImporting(true);
    try {
      await importRssFeed(rssUrl.trim());
      setRssUrl('');
      setShowImport(false);
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Falha ao importar feed RSS.');
    } finally {
      setImporting(false);
    }
  };

  const handleOpmlUpload = async (file: File | undefined) => {
    if (!file) return;
    setImporting(true);
    try {
      const text = await file.text();
      const entries = parseOpmlFeeds(text).slice(0, 15);
      let imported = 0;
      for (const entry of entries) {
        try {
          await importRssFeed(entry.feedUrl);
          imported += 1;
        } catch {
          // Continue with remaining OPML feeds.
        }
      }
      showToast(`${imported} feed(s) importado(s) do OPML.`);
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Erro ao ler OPML.');
    } finally {
      setImporting(false);
    }
  };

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
            onClick={() => onNavigate({ name: 'tab', tab: 'discover' })}
            aria-label="Pesquisa global"
          >
            <span className="android-icon-btn-box circular" style={{ color: 'var(--primary)' }}>
              <Compass size={19} />
            </span>
          </button>
          <button
            type="button"
            className={`android-icon-btn${showImport ? ' active' : ''}`}
            onClick={() => setShowImport((v) => !v)}
            aria-label="Importar RSS ou OPML"
            data-testid="podcasts_import_btn"
          >
            <span className="android-icon-btn-box">
              <Plus size={19} />
            </span>
          </button>
          <button
            type="button"
            className="android-icon-btn"
            onClick={() => setViewMode((m) => (m === 'grid' ? 'list' : 'grid'))}
            aria-label="Alternar grelha e lista"
          >
            <span className="android-icon-btn-box">
              {viewMode === 'grid' ? <List size={19} /> : <LayoutGrid size={19} />}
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
          <button
            type="button"
            className="quick-chip coral"
            onClick={() => onNavigate({ name: 'tab', tab: 'radios' })}
          >
            <Radio size={15} color="var(--primary)" />
            <span style={{ color: isPlayingRadio ? 'var(--primary)' : undefined }}>Rádios</span>
            {isPlayingRadio && <span className="pulsing-dot" style={{ background: 'var(--primary)' }} />}
          </button>
        </span>

        <span className="quick-chip-wrap">
          <button
            type="button"
            className="quick-chip live"
            onClick={() => onNavigate({ name: 'live_streams' })}
          >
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
            onClick={() =>
              signInWithGoogle().catch((err) => showToast(formatAuthError(err)))
            }
          >
            Entrar com Google
          </button>
        </div>
      )}

      <ContinueListeningCarousel
        episodes={inProgressEpisodes}
        episodeProgress={state.episodeProgress}
        onResume={(ep, posMs) => {
          playEpisode(ep, posMs).catch(() =>
            showToast('Áudio indisponível neste browser.')
          );
        }}
        onOpenEpisode={onOpenEpisode}
      />

      {/* RSS & OPML Import Drawer */}
      {showImport && (
        <div className="card" style={{ display: 'grid', gap: 10, marginBottom: 14 }}>
          <form onSubmit={handleImportRss} style={{ display: 'flex', gap: 8 }}>
            <input
              className="input-field"
              type="url"
              value={rssUrl}
              onChange={(e) => setRssUrl(e.target.value)}
              placeholder="URL do feed RSS (https://...)"
            />
            <button type="submit" className="btn-primary" disabled={importing}>
              <Rss size={16} /> {importing ? '...' : 'Subscrever'}
            </button>
          </form>
          <div style={{ display: 'flex', gap: 8, alignItems: 'center', flexWrap: 'wrap' }}>
            <input
              ref={fileInputRef}
              type="file"
              accept=".opml,.xml"
              className="sr-only"
              onChange={(e) => handleOpmlUpload(e.target.files?.[0])}
            />
            <button
              type="button"
              className="btn-secondary"
              disabled={importing}
              onClick={() => fileInputRef.current?.click()}
            >
              <Upload size={16} /> Importar OPML
            </button>
            <form
              onSubmit={(e) => {
                e.preventDefault();
                if (!newCollection.trim()) return;
                createCollectionFolder(newCollection);
                setNewCollection('');
              }}
              style={{ display: 'flex', gap: 6, flex: 1, minWidth: 200 }}
            >
              <input
                className="input-field"
                value={newCollection}
                onChange={(e) => setNewCollection(e.target.value)}
                placeholder="Nova coleção..."
              />
              <button type="submit" className="icon-btn-uniform" aria-label="Criar coleção">
                <FolderPlus size={18} />
              </button>
            </form>
          </div>
        </div>
      )}

      {/* Collection Folder Filter */}
      {state.collectionFolders.length > 0 && (
        <div className="chip-row" style={{ marginBottom: 14 }}>
          {state.collectionFolders.map((cf) => (
            <button
              key={cf.id}
              type="button"
              className={`chip${activeCollection === cf.id ? ' selected' : ''}`}
              onClick={() => setActiveCollection(activeCollection === cf.id ? 'ALL' : cf.id)}
            >
              {cf.name} ({cf.feedUrls.length})
            </button>
          ))}
        </div>
      )}

      {visibleChannels.length === 0 ? (
        <div className="card" style={{ textAlign: 'center', padding: 28, color: 'var(--text-secondary)', fontSize: 13 }}>
          Nenhum canal aqui. Pesquise em <strong>Descobrir</strong> ou importe um feed RSS.
        </div>
      ) : viewMode === 'grid' ? (
        <div className="radio-grid">
          {visibleChannels.map((ch) => (
            <article
              key={ch.id}
              className="radio-card card-interactive"
              style={{ cursor: 'pointer' }}
              onClick={() => onOpenChannel(ch)}
            >
              <img
                src={ch.imageUrl || '/lydracast-icon.jpg'}
                alt={ch.title}
                className="radio-card-art"
                onError={(e) => {
                  e.currentTarget.src = '/lydracast-icon.jpg';
                }}
              />
              <div style={{ fontSize: 13, fontWeight: 700 }} className="truncate-1">
                {ch.title}
              </div>
              <div style={{ fontSize: 11, color: 'var(--text-secondary)' }} className="truncate-1">
                {getEffectiveCategory(ch.id, ch.category)}
              </div>
            </article>
          ))}
        </div>
      ) : (
        <div style={{ display: 'grid', gap: 8 }}>
          {visibleChannels.map((ch, idx) => (
            <article
              key={ch.id}
              className="radio-list-row"
              style={{ cursor: 'pointer' }}
              onClick={() => onOpenChannel(ch)}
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
                <div style={{ fontSize: 14, fontWeight: 700 }} className="truncate-1">{ch.title}</div>
                <div style={{ fontSize: 12, color: 'var(--text-secondary)' }} className="truncate-1">
                  {ch.author} · {getEffectiveCategory(ch.id, ch.category)}
                </div>
              </div>
              {activeCollection !== 'ALL' && (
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
              )}
              {activeCollection === 'ALL' && (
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
    </div>
  );
}
