import {
  BookmarkCheck,
  BookmarkPlus,
  Check,
  FileText,
  Heart,
  ListMusic,
  ListPlus,
  ListTree,
  Maximize2,
  Pause,
  Play,
  Plus,
  RotateCcw,
  RotateCw,
  Share2,
  Sparkles,
  ThumbsDown,
  Youtube,
} from 'lucide-react';
import {
  ForYouCardInlineDrawer,
  type ForYouDrawerMode,
} from './ForYouCardInlineDrawer';
import { LiveWaveformBars } from './PlayerScrubberAndWave';
import { PodcastArtwork } from './PodcastArtwork';
import type { ForYouRecommendation } from '../services/forYouEngine';
import { formatDurationMs } from '../services/rssAndProxy';
import type { PodcastChannel, PodcastEpisode } from '../types/models';

interface ForYouCardProps {
  rec: ForYouRecommendation;
  isCurrent: boolean;
  isPlaying: boolean;
  positionMs: number;
  durationMs: number;
  savedPosMs: number;
  isLiked: boolean;
  isQueued: boolean;
  isBookmarked: boolean;
  isSubscribed: boolean;
  drawerMode: ForYouDrawerMode | null;
  getSignalLevel: () => number;
  onSeekToMs: (ms: number) => void;
  onSeekByMs: (deltaMs: number) => void;
  onTogglePlayPause: () => void;
  onOpenDescriptionHook: () => void;
  onOpenChannel: (channel: PodcastChannel) => void;
  onOpenEpisode: (ep: PodcastEpisode) => void;
  onOpenFullPlayer: () => void;
  onOpenQueueSheet: () => void;
  onToggleQueue: () => void;
  onToggleLike: () => void;
  onDislike: () => void;
  onToggleSubscribe: () => void;
  onBookmark: () => void;
  onToggleDrawer: (mode: ForYouDrawerMode) => void;
  onShare: () => void;
  onOpenSettings: () => void;
  onCloseDrawer: () => void;
}

function CircularPlayRing({
  isPlaying,
  progress,
  onClick,
  testId,
}: {
  isPlaying: boolean;
  progress: number;
  onClick: () => void;
  testId: string;
}) {
  const safeProg = Number.isFinite(progress) ? Math.max(0, Math.min(1, progress)) : 0;
  const r = 27;
  const circ = 2 * Math.PI * r;
  const offset = circ * (1 - safeProg);

  return (
    <button
      type="button"
      className="foryou-circular-play"
      onClick={onClick}
      aria-label={isPlaying ? 'Pausar episódio' : 'Reproduzir episódio'}
      data-testid={testId}
    >
      <svg className="foryou-ring-svg" viewBox="0 0 64 64" aria-hidden="true">
        <circle cx="32" cy="32" r={r} className="foryou-ring-track" />
        <circle
          cx="32"
          cy="32"
          r={r}
          className="foryou-ring-fill"
          strokeDasharray={circ}
          strokeDashoffset={offset}
        />
      </svg>
      <span className="foryou-ring-core">
        {isPlaying ? <Pause size={22} /> : <Play size={22} style={{ marginLeft: 2 }} />}
      </span>
    </button>
  );
}

export function ForYouCard({
  rec,
  isCurrent,
  isPlaying,
  positionMs,
  durationMs,
  savedPosMs,
  isLiked,
  isQueued,
  isBookmarked,
  isSubscribed,
  drawerMode,
  getSignalLevel,
  onSeekToMs,
  onSeekByMs,
  onTogglePlayPause,
  onOpenDescriptionHook,
  onOpenChannel,
  onOpenEpisode,
  onOpenFullPlayer,
  onOpenQueueSheet,
  onToggleQueue,
  onToggleLike,
  onDislike,
  onToggleSubscribe,
  onBookmark,
  onToggleDrawer,
  onShare,
  onOpenSettings,
  onCloseDrawer,
}: ForYouCardProps) {
  const ep = rec.episode;
  const isEpPlaying = isCurrent && isPlaying;
  const activePos = isCurrent ? positionMs : savedPosMs;
  const totalMs = (isCurrent ? durationMs : 0) || ep.fullDurationMs || 1;
  const progress = Math.max(0, Math.min(1, activePos / totalMs));
  const chaptersCount = ep.chapters?.length ?? 0;

  const openYouTube = () => {
    const query = encodeURIComponent(`${ep.title} ${ep.creatorName}`.trim());
    window.open(
      `https://www.youtube.com/results?search_query=${query}`,
      '_blank',
      'noopener,noreferrer'
    );
  };

  const openChannel = () => {
    onOpenChannel({
      id: ep.channelId,
      title: ep.creatorName,
      author: ep.creatorName,
      feedUrl: ep.feedUrl,
      imageUrl: ep.creatorAvatar,
      category: rec.category,
      language: ep.language,
      country: ep.country,
    });
  };

  return (
    <article
      className="foryou-card"
      style={{ borderColor: isCurrent ? 'var(--primary)' : undefined }}
      data-episode-id={ep.id}
      data-testid={`foryou_card_${ep.id}`}
    >
      <PodcastArtwork
        src={ep.creatorAvatar}
        alt=""
        title={ep.creatorName}
        author={ep.creatorName}
        feedUrl={ep.feedUrl}
        ariaHidden
        className="foryou-card-bg"
      />
      <div className="foryou-snap-scrim" aria-hidden="true" />

      <div className="foryou-snap-body">
        {/* Top Row: Category & Reason Badges + Subscribe Toggle */}
        <div className="foryou-snap-toprow">
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6, minWidth: 0 }}>
            <span className="foryou-badge-dark">{rec.category.toUpperCase()}</span>
            <span
              className={`foryou-badge-origin${rec.isExternalSource ? ' external' : ''}`}
            >
              {rec.recommendationReason}
            </span>
          </div>
          <button
            type="button"
            className={`foryou-sub-btn${isSubscribed ? ' subscribed' : ''}`}
            onClick={onToggleSubscribe}
            aria-label={isSubscribed ? 'Subscrito' : 'Subscrever canal'}
            data-testid={`foryou_sub_${ep.id}`}
          >
            {isSubscribed ? <Check size={15} /> : <Plus size={15} />}
          </button>
        </div>

        {/* Center Artwork Stage with Live Waveform Bars + Fused Progress Slider */}
        <div className="foryou-stage-wrap">
          <div className="foryou-stage-art">
            <button
              type="button"
              onClick={onOpenDescriptionHook}
              aria-label={`Ver resumo e descrição de ${ep.title}`}
              style={{ display: 'block', width: '100%', height: '100%', padding: 0 }}
            >
              <PodcastArtwork
                src={ep.creatorAvatar}
                alt={ep.title}
                title={ep.creatorName}
                author={ep.creatorName}
                feedUrl={ep.feedUrl}
                className="foryou-stage-img"
              />
            </button>
            <div className="foryou-stage-overlay">
              <LiveWaveformBars isPlaying={isEpPlaying} getSignalLevel={getSignalLevel} />
              <div className="foryou-stage-time tabular">
                {formatDurationMs(activePos)} / {formatDurationMs(totalMs)}
              </div>
            </div>
            <input
              type="range"
              min={0}
              max={totalMs}
              value={Math.min(activePos, totalMs)}
              onChange={(e) => isCurrent && onSeekToMs(Number(e.target.value))}
              disabled={!isCurrent}
              aria-label="Progresso do episódio"
              className="foryou-fused-slider"
            />
          </div>
        </div>

        {/* Dislike | Title & Tappable Author | Like */}
        <div className="foryou-title-row">
          <button
            type="button"
            className="touch-target"
            onClick={onDislike}
            aria-label="Menos deste canal"
            title="Menos deste canal"
            style={{ color: 'var(--text-secondary)' }}
            data-testid={`foryou_dislike_${ep.id}`}
          >
            <ThumbsDown size={20} />
          </button>

          <div style={{ flex: 1, minWidth: 0, textAlign: 'center' }}>
            <button
              type="button"
              onClick={onOpenDescriptionHook}
              style={{
                width: '100%',
                textAlign: 'center',
                fontSize: 16,
                fontWeight: 900,
                lineHeight: 1.25,
                color: 'var(--text-primary)',
                padding: '2px 4px',
              }}
              className="truncate-2"
            >
              {ep.title}
            </button>
            <button
              type="button"
              onClick={openChannel}
              style={{
                fontSize: 13,
                fontWeight: 700,
                color: 'var(--primary)',
                padding: '2px 6px',
              }}
              className="truncate-1"
            >
              {ep.creatorName}
            </button>
          </div>

          <button
            type="button"
            className="touch-target"
            onClick={onToggleLike}
            aria-label={isLiked ? 'Remover gosto' : 'Gostar'}
            style={{ color: isLiked ? 'var(--primary)' : 'var(--text-secondary)' }}
            data-testid={`foryou_like_${ep.id}`}
          >
            <Heart size={21} fill={isLiked ? 'currentColor' : 'none'} />
          </button>
        </div>

        {/* Centered Playback Trio: -10s | Circular Play Progress Ring | +30s */}
        <div className="foryou-play-trio">
          <button
            type="button"
            className="touch-target foryou-skip-btn"
            onClick={() => (isCurrent ? onSeekByMs(-10000) : onTogglePlayPause())}
            aria-label="Recuar 10 segundos"
          >
            <RotateCcw size={21} />
            <span>10</span>
          </button>

          <CircularPlayRing
            isPlaying={isEpPlaying}
            progress={progress}
            onClick={onTogglePlayPause}
            testId={`foryou_play_${ep.id}`}
          />

          <button
            type="button"
            className="touch-target foryou-skip-btn"
            onClick={() => (isCurrent ? onSeekByMs(30000) : onTogglePlayPause())}
            aria-label="Avançar 30 segundos"
          >
            <RotateCw size={21} />
            <span>30</span>
          </button>
        </div>

        {/* 9-Action Android Bottom Toolbar */}
        <div className="foryou-actions-strip">
          <button
            type="button"
            className="touch-target"
            onClick={onOpenQueueSheet}
            aria-label="Fila e Histórico"
            title="Fila e Histórico"
            style={{ color: '#0ea5e9' }}
          >
            <ListMusic size={20} />
          </button>

          <button
            type="button"
            className="touch-target"
            onClick={onToggleQueue}
            aria-label={isQueued ? 'Remover da fila' : 'Adicionar à fila'}
            title="Adicionar à lista de reprodução"
            style={{ color: isQueued ? 'var(--primary)' : 'var(--text-secondary)' }}
          >
            {isQueued ? <Check size={20} /> : <ListPlus size={20} />}
          </button>

          <button
            type="button"
            className="touch-target"
            onClick={openYouTube}
            aria-label="Procurar no YouTube"
            title="Ver no YouTube"
            style={{ color: '#ef4444' }}
          >
            <Youtube size={20} />
          </button>

          <button
            type="button"
            className="touch-target"
            onClick={() => onToggleDrawer('summary')}
            aria-label="Resumo Inteligente IA"
            title="Resumo IA"
            style={{ color: drawerMode === 'summary' ? 'var(--primary)' : 'var(--ai)' }}
          >
            <Sparkles size={20} />
          </button>

          <button
            type="button"
            className="touch-target"
            onClick={onBookmark}
            aria-label="Guardar marcador"
            title="Guardar marcador"
            style={{ color: isBookmarked ? 'var(--primary)' : 'var(--text-secondary)' }}
          >
            {isBookmarked ? <BookmarkCheck size={20} /> : <BookmarkPlus size={20} />}
          </button>

          <button
            type="button"
            className="touch-target"
            onClick={onOpenFullPlayer}
            aria-label="Expandir leitor"
            title="Expandir leitor"
            style={{ color: 'var(--text-primary)' }}
          >
            <Maximize2 size={18} />
          </button>

          <button
            type="button"
            className="touch-target"
            onClick={() => onToggleDrawer('transcript')}
            aria-label="Transcrição"
            title="Transcrição"
            style={{ color: drawerMode === 'transcript' ? 'var(--primary)' : 'var(--text-secondary)' }}
          >
            <FileText size={19} />
          </button>

          <button
            type="button"
            className="touch-target"
            onClick={() => onToggleDrawer('chapters')}
            aria-label="Capítulos"
            title="Capítulos"
            style={{
              position: 'relative',
              color: drawerMode === 'chapters' || chaptersCount > 0 ? 'var(--primary)' : 'var(--text-secondary)',
            }}
          >
            <ListTree size={19} />
            {chaptersCount > 0 && <span className="foryou-mini-count">{chaptersCount}</span>}
          </button>

          <button
            type="button"
            className="touch-target"
            onClick={onShare}
            aria-label="Partilhar"
            title="Partilhar cartão"
            style={{ color: 'var(--text-secondary)' }}
          >
            <Share2 size={19} />
          </button>
        </div>
      </div>

      {drawerMode && (
        <div className="foryou-inline-drawer-wrap" onClick={(e) => e.stopPropagation()}>
          <ForYouCardInlineDrawer
            episode={ep}
            initialMode={drawerMode}
            onClose={onCloseDrawer}
            onOpenEpisode={onOpenEpisode}
            onOpenSettings={onOpenSettings}
          />
        </div>
      )}
    </article>
  );
}
