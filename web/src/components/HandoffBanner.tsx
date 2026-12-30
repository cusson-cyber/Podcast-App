import { MonitorSmartphone, Play, X } from 'lucide-react';
import { formatDurationMs } from '../services/rssAndProxy';
import type { PlaybackHandoffCandidate, PodcastEpisode } from '../types/models';

interface HandoffBannerProps {
  candidate: PlaybackHandoffCandidate;
  episode: PodcastEpisode;
  onResume: () => void;
  onDismiss: () => void;
}

export function HandoffBanner({
  candidate,
  episode,
  onResume,
  onDismiss,
}: HandoffBannerProps) {
  const sourceLabel = (candidate.deviceName || 'outro dispositivo').trim().toUpperCase();
  const formattedTime = formatDurationMs(candidate.positionMs);

  return (
    <section
      className="handoff-banner"
      aria-label={`Continuar episódio de ${sourceLabel}`}
      data-testid="cross_device_handoff_banner"
    >
      <div
        role="button"
        tabIndex={0}
        className="handoff-banner-body"
        onClick={onResume}
        onKeyDown={(e) => {
          if (e.key === 'Enter' || e.key === ' ') {
            e.preventDefault();
            onResume();
          }
        }}
      >
        <div className="handoff-banner-art" aria-hidden="true">
          {episode.creatorAvatar ? (
            <img
              src={episode.creatorAvatar}
              alt=""
              onError={(e) => {
                e.currentTarget.style.display = 'none';
              }}
            />
          ) : (
            <MonitorSmartphone size={22} color="var(--primary)" />
          )}
        </div>

        <div className="handoff-banner-meta">
          <div className="handoff-banner-eyebrow">
            <MonitorSmartphone size={12} aria-hidden="true" />
            <span className="truncate-1">{sourceLabel}</span>
            <span className="handoff-banner-time tabular">{formattedTime}</span>
          </div>
          <div className="handoff-banner-title truncate-1">{episode.title}</div>
          {episode.creatorName ? (
            <div className="handoff-banner-author truncate-1">{episode.creatorName}</div>
          ) : null}
        </div>
      </div>

      <div className="handoff-banner-actions">
        <button
          type="button"
          className="handoff-resume-btn"
          onClick={onResume}
          data-testid="handoff_resume_button"
        >
          <Play size={15} fill="currentColor" aria-hidden="true" />
          <span>Continuar</span>
        </button>
        <button
          type="button"
          className="handoff-dismiss-btn"
          onClick={onDismiss}
          aria-label="Dispensar aviso de continuidade"
          data-testid="handoff_dismiss_button"
        >
          <X size={18} aria-hidden="true" />
        </button>
      </div>
    </section>
  );
}
