import { Pause, Play, RotateCw, X } from 'lucide-react';
import { useAudioEngine } from '../services/audioEngine';
import { formatDurationMs } from '../services/rssAndProxy';
import type { PodcastEpisode } from '../types/models';

interface MiniPlayerProps {
  onOpenEpisode: (episode: PodcastEpisode) => void;
  onOpenRadios: () => void;
}

export function MiniPlayer({ onOpenEpisode, onOpenRadios }: MiniPlayerProps) {
  const {
    currentItem,
    isPlaying,
    isBuffering,
    positionMs,
    durationMs,
    errorText,
    togglePlayPause,
    seekByMs,
    stopAndClear,
  } = useAudioEngine();

  if (!currentItem) return null;

  const isRadio = currentItem.kind === 'radio';
  const title = isRadio ? currentItem.station.name : currentItem.episode.title;
  const sub = isRadio
    ? `Em direto · ${currentItem.station.region}`
    : `${currentItem.episode.creatorName} · ${formatDurationMs(positionMs)} / ${formatDurationMs(durationMs || currentItem.episode.fullDurationMs)}`;
  const artwork = isRadio ? currentItem.station.imageUrl : currentItem.episode.creatorAvatar;
  const progressPct =
    !isRadio && (durationMs || currentItem.episode.fullDurationMs) > 0
      ? Math.min(100, (positionMs / (durationMs || currentItem.episode.fullDurationMs)) * 100)
      : isRadio && isPlaying
      ? 100
      : 0;

  const handleOpen = () => {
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
            style={{
              width: `${progressPct}%`,
              background: isRadio ? 'var(--live-red)' : 'var(--primary)',
            }}
          />
        </div>

        <div className="mini-player-row">
          <img
            src={artwork || '/icon.svg'}
            alt={title}
            className="mini-player-art"
            onError={(e) => {
              e.currentTarget.src = '/icon.svg';
            }}
          />
          <div className="mini-player-meta">
            <div className="mini-player-title truncate-1">{title}</div>
            <div className="mini-player-sub truncate-1 tabular">
              {isRadio && <span className="live-dot" aria-hidden="true" />}
              <span>{errorText || (isBuffering ? 'A carregar áudio...' : sub)}</span>
            </div>
          </div>

          <div className="mini-player-actions" onClick={(e) => e.stopPropagation()}>
            {!isRadio && (
              <button
                type="button"
                className="touch-target"
                onClick={() => seekByMs(30000)}
                aria-label="Avançar 30 segundos"
                data-testid="mini_player_forward_btn"
              >
                <RotateCw size={18} />
              </button>
            )}
            <button
              type="button"
              className="touch-target"
              onClick={togglePlayPause}
              aria-label={isPlaying ? 'Pausar' : 'Reproduzir'}
              data-testid="mini_player_play_btn"
              style={{ color: isRadio ? 'var(--live-red)' : 'var(--primary)' }}
            >
              {isPlaying ? <Pause size={22} /> : <Play size={22} />}
            </button>
            <button
              type="button"
              className="touch-target"
              onClick={stopAndClear}
              aria-label="Fechar leitor"
              data-testid="mini_player_close_btn"
            >
              <X size={18} />
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
