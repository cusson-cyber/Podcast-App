import { useEffect, useState } from 'react';
import { Bookmark, BookmarkCheck, Pause, Play } from 'lucide-react';
import type { RadioStation } from '../types/models';

export function RadioNowPlayingHero({
  radio,
  isPlaying,
  isBuffering,
  isFavorite,
  onToggleFavorite,
  onTogglePlay,
  onOpenDetails,
}: {
  radio: RadioStation;
  isPlaying: boolean;
  isBuffering: boolean;
  isFavorite: boolean;
  onToggleFavorite: () => void;
  onTogglePlay: () => void;
  onOpenDetails?: () => void;
}) {
  const [signalStep, setSignalStep] = useState(3);

  useEffect(() => {
    if (!isPlaying) {
      setSignalStep(1);
      return undefined;
    }
    const id = window.setInterval(() => {
      setSignalStep((prev) => 3 + ((prev + 2) % 9));
    }, 320);
    return () => window.clearInterval(id);
  }, [isPlaying]);

  return (
    <section
      className="card"
      aria-label="Estação em direto"
      style={{
        marginBottom: 14,
        display: 'grid',
        gap: 10,
        padding: 12,
        borderColor: isPlaying
          ? 'color-mix(in srgb, var(--primary) 55%, transparent)'
          : 'var(--outline-hairline)',
        cursor: onOpenDetails ? 'pointer' : 'default',
      }}
      onClick={onOpenDetails}
    >
      <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
        <img
          src={radio.imageUrl || '/lydracast-icon.jpg'}
          alt={radio.name}
          className="radio-hero-art"
          onError={(e) => {
            e.currentTarget.src = '/lydracast-icon.jpg';
          }}
        />
        <div style={{ flex: 1, minWidth: 0 }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: 6, marginBottom: 2 }}>
            <span
              className="radio-live-pill"
              style={{ color: isPlaying || isBuffering ? 'var(--primary)' : 'var(--text-secondary)' }}
            >
              <span
                className={isPlaying ? 'pulsing-dot' : 'live-dot'}
                style={{
                  width: 6,
                  height: 6,
                  background: isPlaying || isBuffering ? 'var(--primary)' : 'var(--text-secondary)',
                }}
              />
              {isBuffering ? 'A LIGAR' : isPlaying ? 'EM DIRETO' : 'PAUSADO'}
            </span>
            <span style={{ fontSize: 9, fontWeight: 600, letterSpacing: '0.06em', color: 'var(--text-secondary)' }}>
              • LIVE
            </span>
          </div>
          <div style={{ fontSize: 15, fontWeight: 900 }} className="truncate-1">
            {radio.name}
          </div>
          <div style={{ fontSize: 11, color: 'var(--text-secondary)' }} className="truncate-1">
            {radio.region} · {radio.category}
          </div>
        </div>

        <div style={{ display: 'flex', alignItems: 'center' }} onClick={(e) => e.stopPropagation()}>
          <button
            type="button"
            className="touch-target"
            onClick={onToggleFavorite}
            aria-label="Guardar estação nas favoritas"
            style={{ color: isFavorite ? 'var(--primary)' : 'var(--text-secondary)' }}
          >
            {isFavorite ? <BookmarkCheck size={20} /> : <Bookmark size={20} />}
          </button>
          <button
            type="button"
            className="touch-target"
            onClick={onTogglePlay}
            aria-label={isPlaying ? 'Pausar rádio' : 'Ouvir rádio em direto'}
            data-testid="radio_hero_play_btn"
          >
            <span
              style={{
                width: 40,
                height: 40,
                borderRadius: 'var(--radius-full)',
                background: 'var(--primary)',
                color: '#ffffff',
                display: 'inline-flex',
                alignItems: 'center',
                justifyContent: 'center',
              }}
            >
              {isPlaying ? <Pause size={20} fill="#FFFFFF" /> : <Play size={20} fill="#FFFFFF" />}
            </span>
          </button>
        </div>
      </div>

      {isBuffering ? (
        <div className="signal-bar" style={{ height: 3 }}>
          <div className="signal-bar-fill indeterminate" style={{ background: 'var(--primary)' }} />
        </div>
      ) : (
        <div className="radio-segments" aria-hidden="true">
          {Array.from({ length: 12 }).map((_, i) => (
            <span key={i} className={`radio-segment${i < signalStep ? ' lit' : ''}`} />
          ))}
        </div>
      )}
    </section>
  );
}

export function FeaturedRadiosCarousel({
  radios,
  isCurrentStation,
  isPlaying,
  onToggleStation,
  onOpenDetails,
}: {
  radios: RadioStation[];
  isCurrentStation: (id: string) => boolean;
  isPlaying: boolean;
  onToggleStation: (station: RadioStation) => void;
  onOpenDetails?: (id: string) => void;
}) {
  if (radios.length === 0) return null;
  return (
    <section style={{ marginBottom: 14 }}>
      <div className="section-label" style={{ margin: '6px 0 8px', fontSize: 10, letterSpacing: '0.12em' }}>
        EM DESTAQUE
      </div>
      <div className="h-carousel">
        {radios.slice(0, 6).map((radio) => {
          const active = isCurrentStation(radio.id);
          const playing = active && isPlaying;
          return (
            <article
              key={`feat_${radio.id}`}
              className={`radio-featured-card${active ? ' active' : ''}`}
              onClick={() => onOpenDetails?.(radio.id)}
            >
              <img
                src={radio.imageUrl || '/lydracast-icon.jpg'}
                alt={radio.name}
                style={{ width: 48, height: 48, borderRadius: 10, objectFit: 'cover', flexShrink: 0 }}
                onError={(e) => {
                  e.currentTarget.src = '/lydracast-icon.jpg';
                }}
              />
              <div style={{ flex: 1, minWidth: 0 }}>
                <div style={{ fontSize: 9, fontWeight: 700, letterSpacing: '0.06em', color: 'var(--primary)' }}>
                  {radio.region.toUpperCase()}
                </div>
                <div style={{ fontSize: 13, fontWeight: 700 }} className="truncate-1">
                  {radio.name}
                </div>
                <div style={{ fontSize: 10, color: 'var(--text-secondary)' }} className="truncate-1">
                  {radio.category}
                </div>
              </div>
              <button
                type="button"
                className="touch-target"
                aria-label={playing ? `Pausar ${radio.name}` : `Ouvir ${radio.name}`}
                onClick={(e) => {
                  e.stopPropagation();
                  onToggleStation(radio);
                }}
              >
                <span
                  style={{
                    width: 34,
                    height: 34,
                    borderRadius: 'var(--radius-full)',
                    background: playing ? 'var(--primary)' : 'var(--bg)',
                    border: `0.5px solid ${playing ? 'var(--primary)' : 'var(--outline-hairline)'}`,
                    color: playing ? '#ffffff' : 'var(--text-primary)',
                    display: 'inline-flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                  }}
                >
                  {playing ? <Pause size={16} /> : <Play size={16} />}
                </span>
              </button>
            </article>
          );
        })}
      </div>
    </section>
  );
}
