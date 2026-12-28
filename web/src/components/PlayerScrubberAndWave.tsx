import { useEffect, useRef, useState, type KeyboardEvent, type PointerEvent } from 'react';
import { formatDurationMs } from '../services/rssAndProxy';
import type { EpisodeChapter } from '../types/models';

export function LiveWaveformBars({
  isPlaying,
  getSignalLevel,
}: {
  isPlaying: boolean;
  getSignalLevel: () => number;
}) {
  const [levels, setLevels] = useState<[number, number, number, number]>([0.28, 0.35, 0.28, 0.32]);

  useEffect(() => {
    if (!isPlaying) {
      setLevels([0.28, 0.28, 0.28, 0.28]);
      return undefined;
    }
    let rafId = 0;
    let lastSample = 0;
    const tick = (now: number) => {
      if (now - lastSample >= 75) {
        lastSample = now;
        const rms = getSignalLevel();
        const t = now * 0.006;
        const base =
          rms >= 0
            ? Math.max(0.25, Math.min(1, rms))
            : 0.42 + 0.24 * Math.sin(t) + 0.12 * Math.cos(t * 1.7);
        setLevels([
          Math.max(0.24, Math.min(1, base * (0.76 + 0.24 * Math.sin(t * 1.2)))),
          Math.max(0.28, Math.min(1, base * (0.9 + 0.22 * Math.cos(t * 1.6)))),
          Math.max(0.24, Math.min(1, base * (0.72 + 0.28 * Math.sin(t * 2.1 + 1.1)))),
          Math.max(0.26, Math.min(1, base * (0.82 + 0.2 * Math.cos(t * 1.4 + 0.6)))),
        ]);
      }
      rafId = requestAnimationFrame(tick);
    };
    rafId = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(rafId);
  }, [getSignalLevel, isPlaying]);

  return (
    <div className="waveform-bars" aria-hidden="true">
      {levels.map((lvl, idx) => (
        <span
          key={idx}
          className="waveform-bar"
          style={{
            transform: `scaleY(${lvl.toFixed(2)})`,
            transition: 'transform 85ms linear',
          }}
        />
      ))}
    </div>
  );
}

interface CustomPlayerScrubberProps {
  positionMs: number;
  maxMs: number;
  chapters?: EpisodeChapter[];
  onSeekMs: (ms: number) => void;
}

export function CustomPlayerScrubber({
  positionMs,
  maxMs,
  chapters,
  onSeekMs,
}: CustomPlayerScrubberProps) {
  const trackRef = useRef<HTMLDivElement | null>(null);
  const [dragMs, setDragMs] = useState<number | null>(null);

  const safeMax = Math.max(1, maxMs);
  const displayMs = dragMs ?? Math.min(safeMax, Math.max(0, positionMs));
  const pct = Math.min(100, Math.max(0, (displayMs / safeMax) * 100));

  const calcMsFromClientX = (clientX: number): number => {
    const el = trackRef.current;
    if (!el) return displayMs;
    const rect = el.getBoundingClientRect();
    if (rect.width <= 0) return displayMs;
    const ratio = Math.min(1, Math.max(0, (clientX - rect.left) / rect.width));
    return Math.round(ratio * safeMax);
  };

  const handlePointerDown = (e: PointerEvent<HTMLDivElement>) => {
    e.currentTarget.setPointerCapture(e.pointerId);
    setDragMs(calcMsFromClientX(e.clientX));
  };

  const handlePointerMove = (e: PointerEvent<HTMLDivElement>) => {
    if (dragMs === null) return;
    setDragMs(calcMsFromClientX(e.clientX));
  };

  const handlePointerEnd = (e: PointerEvent<HTMLDivElement>) => {
    if (dragMs === null) return;
    const finalMs = calcMsFromClientX(e.clientX);
    setDragMs(null);
    onSeekMs(finalMs);
  };

  const handleKeyDown = (e: KeyboardEvent<HTMLDivElement>) => {
    if (e.key === 'ArrowRight') {
      e.preventDefault();
      onSeekMs(Math.min(safeMax, displayMs + 10000));
    } else if (e.key === 'ArrowLeft') {
      e.preventDefault();
      onSeekMs(Math.max(0, displayMs - 10000));
    }
  };

  return (
    <div style={{ display: 'grid', gap: 4 }}>
      <div
        ref={trackRef}
        className={`custom-scrubber${dragMs !== null ? ' dragging' : ''}`}
        role="slider"
        tabIndex={0}
        aria-label="Posição de reprodução"
        aria-valuemin={0}
        aria-valuemax={safeMax}
        aria-valuenow={displayMs}
        aria-valuetext={formatDurationMs(displayMs)}
        onPointerDown={handlePointerDown}
        onPointerMove={handlePointerMove}
        onPointerUp={handlePointerEnd}
        onPointerCancel={handlePointerEnd}
        onKeyDown={handleKeyDown}
        data-testid="player_custom_scrubber"
      >
        <div className="custom-scrubber-rail">
          <div className="custom-scrubber-fill" style={{ width: `${pct}%` }} />
          {chapters?.map((ch, idx) => {
            const tickPct = Math.min(99, Math.max(1, (ch.startTimeMs / safeMax) * 100));
            return (
              <span
                key={`${ch.startTimeMs}_${idx}`}
                className="custom-scrubber-tick"
                style={{ left: `${tickPct}%` }}
                title={ch.title}
              />
            );
          })}
        </div>
        <span className="custom-scrubber-thumb" style={{ left: `${pct}%` }} />
      </div>

      <div
        style={{ display: 'flex', justifyContent: 'space-between', fontSize: 11.5, color: 'var(--text-secondary)' }}
        className="tabular"
      >
        <span>{formatDurationMs(displayMs)}</span>
        <span>-{formatDurationMs(Math.max(0, safeMax - displayMs))}</span>
      </div>
    </div>
  );
}
