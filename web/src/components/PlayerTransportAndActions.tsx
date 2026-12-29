import {
  Bookmark,
  BookmarkPlus,
  Download,
  DownloadCloud,
  Heart,
  History,
  ListMusic,
  Loader2,
  Pause,
  Play,
  RotateCcw,
  RotateCw,
  Share2,
  SkipBack,
  SkipForward,
  ThumbsDown,
} from 'lucide-react';

export function PlayerTitleAndReactionsRow({
  title,
  creatorLabel,
  isRadio,
  isDocked,
  isLiked,
  isDisliked,
  onDislike,
  onToggleLike,
  onOpenCreator,
}: {
  title: string;
  creatorLabel: string;
  isRadio: boolean;
  isDocked: boolean;
  isLiked: boolean;
  isDisliked: boolean;
  onDislike: () => void;
  onToggleLike: () => void;
  onOpenCreator: () => void;
}) {
  return (
    <div className="player-title-row">
      {!isRadio ? (
        <button
          type="button"
          className="player-badged-btn"
          onClick={onDislike}
          aria-label="Não gostar"
          data-testid="player_dislike_button"
          style={{ color: isDisliked ? 'var(--live-red)' : undefined }}
        >
          <ThumbsDown size={21} fill={isDisliked ? 'currentColor' : 'none'} />
        </button>
      ) : (
        <span style={{ width: 48, flexShrink: 0 }} />
      )}

      <div className="player-title-center">
        <h2
          className="player-title-text truncate-2"
          style={{ fontSize: isDocked ? 17 : 19 }}
          data-testid="player_episode_title"
        >
          {title}
        </h2>
        <button
          type="button"
          className="player-creator-btn truncate-1"
          onClick={onOpenCreator}
          disabled={isRadio}
        >
          {creatorLabel}
        </button>
      </div>

      {!isRadio ? (
        <button
          type="button"
          className={`player-badged-btn${isLiked ? ' active' : ''}`}
          onClick={onToggleLike}
          aria-label={isLiked ? 'Gostei' : 'Gostar'}
          data-testid="player_like_button"
        >
          <Heart size={22} fill={isLiked ? 'currentColor' : 'none'} />
        </button>
      ) : (
        <span style={{ width: 48, flexShrink: 0 }} />
      )}
    </div>
  );
}

export function PlayerTransportRow({
  isRadio,
  isPlaying,
  isBuffering,
  progressRatio,
  hasPrevious,
  hasNext,
  onPlayPrevious,
  onSkipBack,
  onTogglePlay,
  onSkipForward,
  onSkipNext,
}: {
  isRadio: boolean;
  isPlaying: boolean;
  isBuffering: boolean;
  progressRatio: number;
  hasPrevious: boolean;
  hasNext: boolean;
  onPlayPrevious: () => void;
  onSkipBack: () => void;
  onTogglePlay: () => void;
  onSkipForward: () => void;
  onSkipNext: () => void;
}) {
  const safeRatio = Math.max(0, Math.min(1, progressRatio));
  const r = 36;
  const circ = 2 * Math.PI * r;
  const dashOffset = circ * (1 - safeRatio);

  return (
    <div className="player-transport-row">
      {!isRadio && (
        <div className="player-transport-col">
          <button
            type="button"
            className="touch-target"
            disabled={!hasPrevious}
            onClick={onPlayPrevious}
            aria-label="Episódio anterior"
            data-testid="player_previous_btn"
          >
            <SkipBack size={23} />
          </button>
          <span className="player-transport-label">Anterior</span>
        </div>
      )}

      {!isRadio && (
        <div className="player-transport-col">
          <button
            type="button"
            className="touch-target"
            onClick={onSkipBack}
            aria-label="Recuar 10 segundos"
            data-testid="player_skip_back_btn"
          >
            <RotateCcw size={23} />
          </button>
          <span className="player-transport-label">10s</span>
        </div>
      )}

      <button
        type="button"
        className="player-play-ring-btn"
        onClick={onTogglePlay}
        aria-label={isPlaying ? 'Pausar' : 'Reproduzir'}
        data-testid="full_player_play_btn"
      >
        <svg className="player-play-ring-svg" viewBox="0 0 78 78" aria-hidden="true">
          <circle
            cx="39"
            cy="39"
            r={r}
            fill="none"
            stroke="var(--outline-soft)"
            strokeWidth="3.2"
          />
          {!isRadio && (
            <circle
              cx="39"
              cy="39"
              r={r}
              fill="none"
              stroke="var(--primary)"
              strokeWidth="3.2"
              strokeLinecap="round"
              strokeDasharray={circ}
              strokeDashoffset={dashOffset}
            />
          )}
        </svg>
        <span className={`player-play-ring-inner${isRadio ? ' radio' : ''}`}>
          {isBuffering ? (
            <Loader2 size={26} className="spin-slow" />
          ) : isPlaying ? (
            <Pause size={28} />
          ) : (
            <Play size={28} style={{ marginLeft: 2 }} />
          )}
        </span>
      </button>

      {!isRadio && (
        <div className="player-transport-col">
          <button
            type="button"
            className="touch-target"
            onClick={onSkipForward}
            aria-label="Avançar 30 segundos"
            data-testid="player_skip_forward_btn"
          >
            <RotateCw size={23} />
          </button>
          <span className="player-transport-label">30s</span>
        </div>
      )}

      {!isRadio && (
        <div className="player-transport-col">
          <button
            type="button"
            className="touch-target"
            disabled={!hasNext}
            onClick={onSkipNext}
            aria-label="Próximo na fila"
            data-testid="player_next_btn"
          >
            <SkipForward size={23} />
          </button>
          <span className="player-transport-label">A seguir</span>
        </div>
      )}
    </div>
  );
}

export function PlayerQuickActionsRow({
  isRadio,
  bookmarksCount,
  queueCount,
  isDownloaded,
  isDownloading,
  onOpenBookmarks,
  onToggleDownload,
  onOpenHistory,
  onShare,
  onOpenQueue,
}: {
  isRadio: boolean;
  bookmarksCount: number;
  queueCount: number;
  isDownloaded: boolean;
  isDownloading: boolean;
  onOpenBookmarks: () => void;
  onToggleDownload: () => void;
  onOpenHistory: () => void;
  onShare: () => void;
  onOpenQueue: () => void;
}) {
  return (
    <div className="player-quick-actions-row">
      {!isRadio && (
        <button
          type="button"
          className={`player-badged-btn${bookmarksCount > 0 ? ' active' : ''}`}
          onClick={onOpenBookmarks}
          aria-label={bookmarksCount > 0 ? `Marcadores (${bookmarksCount})` : 'Marcadores'}
          data-testid="player_bookmark_button"
        >
          {bookmarksCount > 0 ? <Bookmark size={21} fill="currentColor" /> : <BookmarkPlus size={21} />}
          {bookmarksCount > 0 && (
            <span className="player-action-badge tabular">{Math.min(99, bookmarksCount)}</span>
          )}
        </button>
      )}

      {!isRadio && (
        <button
          type="button"
          className={`player-badged-btn${isDownloaded ? ' active' : ''}`}
          onClick={onToggleDownload}
          disabled={isDownloading}
          aria-label={isDownloaded ? 'Remover download' : 'Baixar episódio'}
          data-testid="player_save_button"
        >
          {isDownloading ? (
            <Loader2 size={20} className="spin-slow" />
          ) : isDownloaded ? (
            <DownloadCloud size={21} />
          ) : (
            <Download size={21} />
          )}
        </button>
      )}

      <button
        type="button"
        className="player-badged-btn"
        onClick={onOpenHistory}
        aria-label="Histórico"
        data-testid="player_quick_history_button"
      >
        <History size={21} />
      </button>

      <button
        type="button"
        className="player-badged-btn"
        onClick={onShare}
        aria-label="Partilhar"
        data-testid="player_share_button"
      >
        <Share2 size={20} />
      </button>

      <button
        type="button"
        className={`player-badged-btn${queueCount > 0 ? ' active' : ''}`}
        onClick={onOpenQueue}
        aria-label={queueCount > 0 ? `Fila (${queueCount})` : 'Fila'}
        data-testid="player_queue_button"
      >
        <ListMusic size={21} />
        {queueCount > 0 && (
          <span className="player-action-badge tabular">{Math.min(99, queueCount)}</span>
        )}
      </button>
    </div>
  );
}
