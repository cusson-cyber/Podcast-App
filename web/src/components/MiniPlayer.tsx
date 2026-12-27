import { ListMusic, Pause, Play, RotateCcw, RotateCw } from 'lucide-react';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import { formatDurationMs } from '../services/rssAndProxy';
import type { PodcastEpisode } from '../types/models';

interface MiniPlayerProps {
  onOpenEpisode: (episode: PodcastEpisode) => void;
  onOpenRadios: () => void;
  onOpenFullPlayer?: () => void;
  onOpenQueue?: () => void;
}

export function MiniPlayer({
  onOpenEpisode,
  onOpenRadios,
  onOpenFullPlayer,
  onOpenQueue,
}: MiniPlayerProps) {
  const { state } = useAppState();
  const {
    currentItem,
    isPlaying,
    isBuffering,
    positionMs,
    durationMs,
    errorText,
    togglePlayPause,
    seekByMs,
  } = useAudioEngine();

  if (!currentItem) return null;

  const isRadio = currentItem.kind === 'radio';
  const title = isRadio ? currentItem.station.name : currentItem.episode.title;
  const sub = isRadio
    ? `Em direto · ${currentItem.station.region}`
    : `${currentItem.episode.creatorName || 'LydraCast'} · ${formatDurationMs(positionMs)} / ${formatDurationMs(durationMs || currentItem.episode.fullDurationMs)}`;
  const artwork = isRadio ? currentItem.station.imageUrl : currentItem.episode.creatorAvatar;
  const progressPct =
    !isRadio && (durationMs || currentItem.episode.fullDurationMs) > 0
      ? Math.min(100, (positionMs / (durationMs || currentItem.episode.fullDurationMs)) * 100)
      : isRadio && isPlaying
      ? 100
      : 0;
  const queueCount = state.queue.length;

  const handleOpen = () => {
    if (onOpenFullPlayer) {
      onOpenFullPlayer();
      return;
    }
    if (currentItem.kind === 'episode') onOpenEpisode(currentItem.episode);
    else onOpenRadios();
  };

  return (
    <div className="mini-player-dock" data-testid="mini_player">
      <div
        className="mini-player-card"
        role="region"
        aria-label="Leitor em reprodução"
        onClick={handleOpen}
      >
        <div className="mini-player-progress-track">
          <div
            className="mini-player-progress-fill"
            style={{ width: `${progressPct}%` }}
          />
        </div>

        <div className="mini-player-row">
          <img
            src={artwork || '/lydracast-icon.jpg'}
            alt={title}
            className="mini-player-art"
            onError={(e) => {
              e.currentTarget.src = '/lydracast-icon.jpg';
            }}
          />
          <div className="mini-player-meta">
            <div className="mini-player-title truncate-1">{title}</div>
            <div className="mini-player-sub truncate-1 tabular">
              {isRadio && <span className="pulsing-dot" aria-hidden="true" />}
              <span>{errorText || (isBuffering ? 'A carregar áudio...' : sub)}</span>
            </div>
          </div>

          <div className="mini-player-actions" onClick={(e) => e.stopPropagation()}>
            {!isRadio && (
              <button
                type="button"
                className="touch-target"
                onClick={() => seekByMs(-10000)}
                aria-label="Recuar 10 segundos"
                data-testid="mini_player_back_btn"
                style={{ color: 'var(--text-secondary)' }}
              >
                <RotateCcw size={18} />
              </button>
            )}
            <button
              type="button"
              className="touch-target"
              onClick={togglePlayPause}
              aria-label={isPlaying ? 'Pausar' : 'Reproduzir'}
              data-testid="mini_player_play_btn"
            >
              <span className="mini-play-circle">
                {isPlaying ? <Pause size={18} fill="#FFFFFF" /> : <Play size={18} fill="#FFFFFF" />}
              </span>
            </button>
            {!isRadio && (
              <button
                type="button"
                className="touch-target"
                onClick={() => seekByMs(30000)}
                aria-label="Avançar 30 segundos"
                data-testid="mini_player_forward_btn"
                style={{ color: 'var(--text-secondary)' }}
              >
                <RotateCw size={18} />
              </button>
            )}
            {onOpenQueue && (
              <button
                type="button"
                className="touch-target mini-queue-btn"
                onClick={onOpenQueue}
                aria-label="Abrir fila de reprodução"
                data-testid="mini_player_queue_btn"
                style={{ color: queueCount > 0 ? 'var(--primary)' : 'var(--text-secondary)' }}
              >
                <ListMusic size={19} />
                {queueCount > 0 && (
                  <span className="mini-queue-badge tabular">
                    {queueCount > 99 ? '99+' : queueCount}
                  </span>
                )}
              </button>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
