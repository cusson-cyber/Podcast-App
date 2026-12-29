import { useEffect, useRef, useState } from 'react';
import {
  ArrowLeftRight,
  Car,
  ChevronDown,
  History,
  ListMusic,
  MoreVertical,
  Quote,
  Share2,
  SkipBack,
  SkipForward,
  ThumbsDown,
  User,
} from 'lucide-react';
import { formatDurationMs } from '../services/rssAndProxy';
import type { EpisodeChapter } from '../types/models';

export interface PlayerTopHeaderBarProps {
  variant: 'modal' | 'docked';
  isRadio: boolean;
  isPlaying: boolean;
  creatorName: string;
  onClose?: () => void;
  onEnterCarMode: () => void;
  onOpenCreator: () => void;
  onOpenHistory: () => void;
  onShareEpisode: () => void;
  onOpenQuoteCard: () => void;
  onOpenReorder: () => void;
  onReportEpisode: () => void;
}

export function PlayerTopHeaderBar({
  variant,
  isRadio,
  isPlaying,
  creatorName,
  onClose,
  onEnterCarMode,
  onOpenCreator,
  onShareEpisode,
  onOpenHistory,
  onOpenQuoteCard,
  onOpenReorder,
  onReportEpisode,
}: PlayerTopHeaderBarProps) {
  const [menuOpen, setMenuOpen] = useState(false);
  const menuRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    if (!menuOpen) return undefined;
    const onDocClick = (e: MouseEvent) => {
      if (menuRef.current && !menuRef.current.contains(e.target as Node)) {
        setMenuOpen(false);
      }
    };
    document.addEventListener('mousedown', onDocClick);
    return () => document.removeEventListener('mousedown', onDocClick);
  }, [menuOpen]);

  return (
    <div className="player-top-header">
      {variant === 'modal' && onClose ? (
        <button
          type="button"
          className="icon-btn-uniform"
          onClick={onClose}
          aria-label="Minimizar leitor"
          data-testid="full_player_close_btn"
        >
          <ChevronDown size={22} />
        </button>
      ) : (
        <span className="player-docked-badge" data-testid="docked_player_badge">
          <span className="player-docked-badge-dot" aria-hidden="true" />
          PLAYER
        </span>
      )}

      <div className="player-header-center">
        <div className="player-header-kicker">
          {isRadio ? 'EM DIRETO' : isPlaying ? 'A REPRODUZIR AGORA' : 'PRONTO A REPRODUZIR'}
        </div>
        <button
          type="button"
          className="player-header-creator truncate-1"
          onClick={onOpenCreator}
          disabled={isRadio}
        >
          {creatorName}
        </button>
      </div>

      <div style={{ display: 'flex', alignItems: 'center', gap: 2 }}>
        <button
          type="button"
          className="icon-btn-uniform"
          onClick={onEnterCarMode}
          aria-label="Modo Carro"
          data-testid="player_car_mode_button"
        >
          <Car size={19} color="var(--primary)" />
        </button>

        <div className="player-more-menu-wrap" ref={menuRef}>
          <button
            type="button"
            className="icon-btn-uniform"
            onClick={() => setMenuOpen((v) => !v)}
            aria-label="Mais opções"
            aria-expanded={menuOpen}
            data-testid="player_more_button"
          >
            <MoreVertical size={19} />
          </button>
          {menuOpen && (
            <div className="player-more-menu" role="menu">
              <button
                type="button"
                className="player-more-menu-item"
                role="menuitem"
                onClick={() => { setMenuOpen(false); onOpenHistory(); }}
              >
                <History size={16} /> Histórico de episódios
              </button>
              {!isRadio && (
                <button
                  type="button"
                  className="player-more-menu-item"
                  role="menuitem"
                  onClick={() => { setMenuOpen(false); onOpenCreator(); }}
                >
                  <User size={16} /> Ver perfil do criador
                </button>
              )}
              {!isRadio && (
                <button
                  type="button"
                  className="player-more-menu-item"
                  role="menuitem"
                  onClick={() => { setMenuOpen(false); onShareEpisode(); }}
                >
                  <Share2 size={16} /> Partilhar episódio
                </button>
              )}
              {!isRadio && (
                <button
                  type="button"
                  className="player-more-menu-item"
                  role="menuitem"
                  onClick={() => { setMenuOpen(false); onOpenQuoteCard(); }}
                >
                  <Quote size={16} /> Cartão de citação
                </button>
              )}
              <button
                type="button"
                className="player-more-menu-item"
                role="menuitem"
                onClick={() => { setMenuOpen(false); onOpenReorder(); }}
                data-testid="player_menu_reorder_toolbar"
              >
                <ArrowLeftRight size={16} /> Reordenar comandos
              </button>
              {!isRadio && (
                <button
                  type="button"
                  className="player-more-menu-item"
                  role="menuitem"
                  onClick={() => { setMenuOpen(false); onReportEpisode(); }}
                >
                  <ThumbsDown size={16} /> Reportar episódio
                </button>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

const WAVE_BAR_COUNT = 22;

export function ArtworkWideWaveform({
  isPlaying,
  getSignalLevel,
}: {
  isPlaying: boolean;
  getSignalLevel: () => number;
}) {
  const [phase, setPhase] = useState(0);
  const [signal, setSignal] = useState(0.5);

  useEffect(() => {
    if (!isPlaying) return undefined;
    let rafId = 0;
    let last = 0;
    const tick = (now: number) => {
      if (now - last >= 80) {
        last = now;
        setPhase(now * 0.005);
        const rms = getSignalLevel();
        setSignal(rms >= 0 ? Math.max(0.32, Math.min(1, rms * 1.15)) : 0.72);
      }
      rafId = requestAnimationFrame(tick);
    };
    rafId = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(rafId);
  }, [getSignalLevel, isPlaying]);

  return (
    <div className="player-art-wave-overlay" aria-hidden="true">
      {Array.from({ length: WAVE_BAR_COUNT }).map((_, i) => {
        const ratio = i / WAVE_BAR_COUNT;
        const scaleY = isPlaying
          ? Math.max(
              0.16,
              Math.min(
                1,
                signal *
                  (0.48 +
                    0.28 * Math.sin(phase + ratio * 6.28) +
                    0.18 * Math.cos(phase * 1.9 + ratio * 4.5))
              )
            )
          : 0.14;
        return (
          <span
            key={i}
            className="player-art-wave-bar"
            style={{
              transform: `scaleY(${scaleY.toFixed(2)})`,
              opacity: isPlaying ? 0.92 : 0.35,
            }}
          />
        );
      })}
    </div>
  );
}

export function InlineChapterPill({
  chapters,
  positionMs,
  onOpenChapters,
  onSeekMs,
}: {
  chapters: EpisodeChapter[];
  positionMs: number;
  onOpenChapters: () => void;
  onSeekMs: (ms: number) => void;
}) {
  if (chapters.length === 0) return null;
  let currentIdx = 0;
  for (let i = 0; i < chapters.length; i += 1) {
    if (positionMs >= chapters[i].startTimeMs) currentIdx = i;
  }
  const current = chapters[currentIdx];
  const canPrev = currentIdx > 0 || positionMs - current.startTimeMs > 4000;
  const canNext = currentIdx < chapters.length - 1;

  return (
    <div className="player-chapter-pill" data-testid="player_active_chapter_pill">
      <button
        type="button"
        className="touch-target"
        disabled={!canPrev}
        aria-label="Capítulo anterior"
        data-testid="player_prev_chapter_btn"
        onClick={() => {
          if (positionMs - current.startTimeMs > 4000 || currentIdx === 0) {
            onSeekMs(current.startTimeMs);
          } else {
            onSeekMs(chapters[currentIdx - 1].startTimeMs);
          }
        }}
      >
        <SkipBack size={18} />
      </button>

      <button
        type="button"
        className="player-chapter-pill-center"
        onClick={onOpenChapters}
      >
        <ListMusic size={15} color="var(--primary)" style={{ flexShrink: 0 }} />
        <div style={{ minWidth: 0, flex: 1 }}>
          <div className="player-chapter-pill-kicker tabular truncate-1">
            Cap. {currentIdx + 1}/{chapters.length} · {formatDurationMs(current.startTimeMs)}
          </div>
          <div className="player-chapter-pill-title truncate-1">{current.title}</div>
        </div>
      </button>

      <button
        type="button"
        className="touch-target"
        disabled={!canNext}
        aria-label="Próximo capítulo"
        data-testid="player_next_chapter_btn"
        onClick={() => {
          if (canNext) onSeekMs(chapters[currentIdx + 1].startTimeMs);
        }}
      >
        <SkipForward size={18} />
      </button>
    </div>
  );
}
