import { useMemo } from 'react';
import {
  BookmarkCheck,
  BookmarkPlus,
  Check,
  FileText,
  Heart,
  ListMusic,
  ListPlus,
  ListTree,
  Pause,
  Play,
  Plus,
  RotateCcw,
  RotateCw,
  Share2,
  Sparkles,
  ThumbsDown,
} from 'lucide-react';
import type { ForYouDrawerMode } from './ForYouCardInlineDrawer';
import { CustomPlayerScrubber, LiveWaveformBars } from './PlayerScrubberAndWave';
import type { ForYouRecommendation } from '../services/forYouEngine';

interface ForYouFixedControlsProps {
  rec: ForYouRecommendation;
  activeIndex: number;
  totalItems: number;
  isCurrent: boolean;
  isPlaying: boolean;
  isBuffering: boolean;
  positionMs: number;
  durationMs: number;
  savedPosMs: number;
  playbackSpeed: number;
  isLiked: boolean;
  isQueued: boolean;
  isBookmarked: boolean;
  isSubscribed: boolean;
  drawerMode: ForYouDrawerMode | null;
  getSignalLevel: () => number;
  onTogglePlayPause: () => void;
  onSeekToMs: (ms: number) => void;
  onSeekByMs: (deltaMs: number) => void;
  onCycleSpeed: () => void;
  onDislike: () => void;
  onToggleLike: () => void;
  onOpenDescriptionHook: () => void;
  onOpenChannel: () => void;
  onOpenQueueModal: () => void;
  onToggleSubscribe: () => void;
  onToggleQueue: () => void;
  onBookmark: () => void;
  onToggleDrawer: (mode: ForYouDrawerMode) => void;
  onShare: () => void;
}

export function ForYouFixedControls({
  rec,
  activeIndex,
  totalItems,
  isCurrent,
  isPlaying,
  isBuffering,
  positionMs,
  durationMs,
  savedPosMs,
  playbackSpeed,
  isLiked,
  isQueued,
  isBookmarked,
  isSubscribed,
  drawerMode,
  getSignalLevel,
  onTogglePlayPause,
  onSeekToMs,
  onSeekByMs,
  onCycleSpeed,
  onDislike,
  onToggleLike,
  onOpenDescriptionHook,
  onOpenChannel,
  onOpenQueueModal,
  onToggleSubscribe,
  onToggleQueue,
  onBookmark,
  onToggleDrawer,
  onShare,
}: ForYouFixedControlsProps) {
  const ep = rec.episode;
  const isEpPlaying = isCurrent && isPlaying;
  const displayPos = isCurrent ? positionMs : savedPosMs;
  const displayMax = (isCurrent ? durationMs : 0) || ep.fullDurationMs || 1;
  const playProgress = Math.max(0, Math.min(1, displayPos / displayMax));
  const chaptersCount = ep.chapters?.length ?? 0;
  const ringCirc = 2 * Math.PI * 27;

  const dotWindow = useMemo(() => {
    if (totalItems <= 7) return { start: 0, count: totalItems };
    const start = Math.max(0, Math.min(totalItems - 7, activeIndex - 3));
    return { start, count: 7 };
  }, [activeIndex, totalItems]);

  return (
    <section className="foryou-fixed-bottom" aria-label="Controlos do episódio">
      <div className="foryou-status-row">
        <div className="foryou-badges-group">
          <span className="foryou-badge-dark">{rec.category.toUpperCase()}</span>
          <span className={`foryou-badge-origin${rec.isExternalSource ? ' external' : ''}`}>
            {rec.recommendationReason}
          </span>
        </div>

        <div className="foryou-position-meta">
          <LiveWaveformBars isPlaying={isEpPlaying} getSignalLevel={getSignalLevel} />
          <div className="foryou-dots" aria-hidden="true">
            {Array.from({ length: dotWindow.count }, (_, offset) => {
              const dotIdx = dotWindow.start + offset;
              return (
                <span key={dotIdx} className={`foryou-dot${dotIdx === activeIndex ? ' active' : ''}`} />
              );
            })}
          </div>
          <span className="foryou-counter tabular" data-testid="foryou_slide_counter">
            {activeIndex + 1} / {totalItems}
          </span>
        </div>
      </div>

      {/* Fixed Episode & Channel Metadata with Dislike / Like */}
      <div className="foryou-meta-row">
        <button
          type="button"
          className="touch-target"
          onClick={onDislike}
          aria-label="Menos deste canal"
          style={{ color: 'var(--text-secondary)' }}
          data-testid={`foryou_dislike_${ep.id}`}
        >
          <ThumbsDown size={20} />
        </button>

        <div className="foryou-meta-center">
          <button
            type="button"
            className="foryou-ep-title truncate-2"
            onClick={onOpenDescriptionHook}
            data-testid="foryou_active_title_btn"
          >
            {ep.title}
          </button>
          <button
            type="button"
            className="foryou-ep-channel truncate-1"
            onClick={onOpenChannel}
            data-testid="foryou_active_channel_btn"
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

      {/* Fixed Scrub Bar */}
      <CustomPlayerScrubber
        positionMs={displayPos}
        maxMs={displayMax}
        chapters={ep.chapters}
        onSeekMs={onSeekToMs}
      />

      {/* Fixed Transport Row: Speed | -15s | Play/Pause | +30s | Fila */}
      <div className="foryou-transport-row">
        <button
          type="button"
          className="foryou-speed-btn tabular"
          onClick={onCycleSpeed}
          aria-label={`Velocidade de reprodução ${playbackSpeed}x`}
          data-testid="foryou_speed_btn"
        >
          {playbackSpeed}x
        </button>

        <button
          type="button"
          className="touch-target foryou-skip-btn"
          onClick={() => onSeekByMs(-15000)}
          aria-label="Recuar 15 segundos"
          data-testid="foryou_rew15_btn"
        >
          <RotateCcw size={21} />
          <span>15</span>
        </button>

        <button
          type="button"
          className="foryou-circular-play"
          onClick={onTogglePlayPause}
          aria-label={isEpPlaying ? 'Pausar episódio' : 'Reproduzir episódio'}
          data-testid={`foryou_play_${ep.id}`}
        >
          <svg className="foryou-ring-svg" viewBox="0 0 64 64" aria-hidden="true">
            <circle cx="32" cy="32" r={27} className="foryou-ring-track" />
            <circle
              cx="32"
              cy="32"
              r={27}
              className="foryou-ring-fill"
              strokeDasharray={ringCirc}
              strokeDashoffset={ringCirc * (1 - playProgress)}
            />
          </svg>
          <span className="foryou-ring-core">
            {isCurrent && isBuffering ? (
              <span className="foryou-buf-dot" />
            ) : isEpPlaying ? (
              <Pause size={22} />
            ) : (
              <Play size={22} style={{ marginLeft: 2 }} />
            )}
          </span>
        </button>

        <button
          type="button"
          className="touch-target foryou-skip-btn"
          onClick={() => onSeekByMs(30000)}
          aria-label="Avançar 30 segundos"
          data-testid="foryou_fwd30_btn"
        >
          <RotateCw size={21} />
          <span>30</span>
        </button>

        <button
          type="button"
          className="touch-target"
          onClick={onOpenQueueModal}
          aria-label="Fila e Histórico"
          style={{ color: '#0ea5e9' }}
          data-testid="foryou_queue_sheet_btn"
        >
          <ListMusic size={20} />
        </button>
      </div>

      {/* Fixed Quick Actions Strip */}
      <div className="foryou-actions-strip">
        <button
          type="button"
          className={`foryou-quick-btn${isSubscribed ? ' active' : ''}`}
          onClick={onToggleSubscribe}
          aria-label={isSubscribed ? 'Subscrito' : 'Subscrever'}
          data-testid={`foryou_sub_${ep.id}`}
        >
          {isSubscribed ? <Check size={17} /> : <Plus size={17} />}
          <span>{isSubscribed ? 'Subscrito' : 'Subscrever'}</span>
        </button>

        <button
          type="button"
          className={`foryou-quick-btn${isQueued ? ' active' : ''}`}
          onClick={onToggleQueue}
          aria-label={isQueued ? 'Remover da fila' : 'Guardar na fila'}
        >
          {isQueued ? <Check size={17} /> : <ListPlus size={17} />}
          <span>{isQueued ? 'Na fila' : 'Fila'}</span>
        </button>

        <button
          type="button"
          className={`foryou-quick-btn${isBookmarked ? ' active' : ''}`}
          onClick={onBookmark}
          aria-label="Guardar marcador"
        >
          {isBookmarked ? <BookmarkCheck size={17} /> : <BookmarkPlus size={17} />}
          <span>Guardar</span>
        </button>

        <button
          type="button"
          className={`foryou-quick-btn${drawerMode === 'chapters' ? ' active' : ''}`}
          onClick={() => onToggleDrawer('chapters')}
          aria-label="Capítulos"
        >
          <ListTree size={17} />
          <span>Capítulos{chaptersCount > 0 ? ` (${chaptersCount})` : ''}</span>
        </button>

        <button
          type="button"
          className={`foryou-quick-btn${drawerMode === 'transcript' ? ' active' : ''}`}
          onClick={() => onToggleDrawer('transcript')}
          aria-label="Transcrição"
        >
          <FileText size={17} />
          <span>Transcrição</span>
        </button>

        <button
          type="button"
          className={`foryou-quick-btn${drawerMode === 'summary' ? ' active' : ''}`}
          onClick={() => onToggleDrawer('summary')}
          aria-label="Resumo IA"
          style={drawerMode === 'summary' ? undefined : { color: 'var(--ai)' }}
        >
          <Sparkles size={17} />
          <span>Resumo IA</span>
        </button>

        <button
          type="button"
          className="foryou-quick-btn"
          onClick={onShare}
          aria-label="Partilhar"
        >
          <Share2 size={17} />
          <span>Partilhar</span>
        </button>
      </div>
    </section>
  );
}
