import { Play } from 'lucide-react';
import { formatDurationMs } from '../services/rssAndProxy';
import type { PodcastEpisode } from '../types/models';

interface ContinueListeningCarouselProps {
  episodes: PodcastEpisode[];
  episodeProgress: Record<string, number>;
  onResume: (episode: PodcastEpisode, positionMs: number) => void;
  onOpenEpisode?: (episode: PodcastEpisode) => void;
}

export function ContinueListeningCarousel({
  episodes,
  episodeProgress,
  onResume,
  onOpenEpisode,
}: ContinueListeningCarouselProps) {
  if (episodes.length === 0) return null;

  return (
    <section style={{ marginBottom: 16 }} aria-label="Continuar a ouvir">
      <div className="section-label" style={{ marginTop: 4, marginBottom: 8 }}>
        Continuar a ouvir ({episodes.length})
      </div>
      <div
        style={{
          display: 'flex',
          gap: 10,
          overflowX: 'auto',
          paddingBottom: 6,
          scrollSnapType: 'x proximity',
        }}
      >
        {episodes.map((ep) => {
          const posMs = episodeProgress[ep.id] || 0;
          const pct =
            ep.fullDurationMs > 0
              ? Math.min(100, Math.max(4, Math.round((posMs / ep.fullDurationMs) * 100)))
              : 20;
          return (
            <article
              key={ep.id}
              className="card"
              style={{
                minWidth: 236,
                maxWidth: 268,
                flexShrink: 0,
                scrollSnapAlign: 'start',
                padding: 10,
                display: 'grid',
                gap: 8,
              }}
            >
              <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                <img
                  src={ep.creatorAvatar || '/lydracast-icon.jpg'}
                  alt={ep.creatorName}
                  style={{
                    width: 46,
                    height: 46,
                    borderRadius: 10,
                    objectFit: 'cover',
                    flexShrink: 0,
                    background: 'var(--bg)',
                  }}
                  onError={(e) => {
                    e.currentTarget.src = '/lydracast-icon.jpg';
                  }}
                />
                <div
                  style={{ flex: 1, minWidth: 0, cursor: onOpenEpisode ? 'pointer' : 'default' }}
                  onClick={() => onOpenEpisode?.(ep)}
                >
                  <div style={{ fontSize: 12.5, fontWeight: 700 }} className="truncate-1">
                    {ep.title}
                  </div>
                  <div style={{ fontSize: 11, color: 'var(--text-secondary)' }} className="truncate-1">
                    {ep.creatorName}
                  </div>
                </div>
                <button
                  type="button"
                  className="android-play-circle"
                  style={{ width: 36, height: 36, flexShrink: 0 }}
                  onClick={() => onResume(ep, posMs)}
                  aria-label={`Retomar ${ep.title}`}
                  data-testid={`continue_play_${ep.id}`}
                >
                  <Play size={16} fill="#ffffff" color="#ffffff" />
                </button>
              </div>
              <div>
                <div
                  style={{
                    height: 3,
                    width: '100%',
                    borderRadius: 99,
                    background: 'var(--outline-hairline)',
                    overflow: 'hidden',
                  }}
                >
                  <div
                    style={{
                      height: '100%',
                      width: `${pct}%`,
                      background: '#FF0000',
                      borderRadius: 99,
                    }}
                  />
                </div>
                <div
                  className="tabular"
                  style={{
                    display: 'flex',
                    justifyContent: 'space-between',
                    marginTop: 4,
                    fontSize: 10.5,
                    color: 'var(--text-secondary)',
                  }}
                >
                  <span>{formatDurationMs(posMs)}</span>
                  <span>
                    {ep.fullDurationMs > 0 ? formatDurationMs(ep.fullDurationMs) : ep.fullDuration}
                  </span>
                </div>
              </div>
            </article>
          );
        })}
      </div>
    </section>
  );
}
