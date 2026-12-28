import { useState } from 'react';
import {
  Archive,
  Bookmark,
  CheckCircle2,
  Download,
  DownloadCloud,
  Info,
  ListEnd,
  ListMusic,
  ListPlus,
  MoreVertical,
  Play,
  Radio,
  RotateCcw,
  Trash2,
  Youtube,
} from 'lucide-react';
import type { PodcastEpisode } from '../types/models';
import { PodcastArtwork } from './PodcastArtwork';

function formatShortPubDate(raw: string): string {
  if (!raw) return '';
  const ts = Date.parse(raw);
  if (!Number.isFinite(ts)) return '';
  return new Date(ts).toLocaleDateString('pt-PT', { day: '2-digit', month: 'short' });
}

function formatPlayedAt(ms?: number): string {
  if (!ms || ms <= 0) return '';
  return new Date(ms).toLocaleDateString('pt-PT', {
    day: '2-digit',
    month: 'short',
    hour: '2-digit',
    minute: '2-digit',
  });
}

function openYoutubeSearch(ep: PodcastEpisode) {
  const q = encodeURIComponent(`${ep.creatorName} ${ep.title}`.trim());
  window.open(`https://www.youtube.com/results?search_query=${q}`, '_blank', 'noopener,noreferrer');
}

export interface FiltersEpisodeRowProps {
  episode: PodcastEpisode;
  isPlaying: boolean;
  progressMs: number;
  playedAtMs?: number;
  isCompleted: boolean;
  isDownloaded: boolean;
  isDownloading: boolean;
  isQueued: boolean;
  isSaved: boolean;
  isArchived: boolean;
  isInProgressSection?: boolean;
  showHistoryInfo?: boolean;
  showOfflineStatus?: boolean;
  badgeText?: string;
  onPlay: () => void;
  onOpenDetail: () => void;
  onToggleQueue: () => void;
  onPlayNext: () => void;
  onToggleSave: () => void;
  onToggleDownload: () => void;
  onMarkPlayed: () => void;
  onToggleArchive: () => void;
  onAddToPlaylist?: () => void;
  onRemoveFromPlaylist?: () => void;
}

export function FiltersEpisodeRow({
  episode,
  isPlaying,
  progressMs,
  playedAtMs,
  isCompleted,
  isDownloaded,
  isDownloading,
  isQueued,
  isSaved,
  isArchived,
  isInProgressSection = false,
  showHistoryInfo = false,
  showOfflineStatus = false,
  badgeText,
  onPlay,
  onOpenDetail,
  onToggleQueue,
  onPlayNext,
  onToggleSave,
  onToggleDownload,
  onMarkPlayed,
  onToggleArchive,
  onAddToPlaylist,
  onRemoveFromPlaylist,
}: FiltersEpisodeRowProps) {
  const [menuOpen, setMenuOpen] = useState(false);

  const pct = isCompleted
    ? 100
    : episode.fullDurationMs > 0
      ? Math.min(100, Math.round((progressMs / episode.fullDurationMs) * 100))
      : 0;

  const remainingMin =
    episode.fullDurationMs > 0
      ? Math.max(1, Math.ceil((episode.fullDurationMs - progressMs) / 60_000))
      : 0;

  const shortDate = episode.publishedAt ? formatShortPubDate(episode.publishedAt) : '';
  const historyDate = showHistoryInfo ? formatPlayedAt(playedAtMs) : '';

  const statusLine = historyDate
    ? `Ouvido em ${historyDate}`
    : isInProgressSection && isPlaying
      ? 'A reproduzir agora'
      : isInProgressSection && isQueued && progressMs <= 0
        ? 'Na lista de reprodução'
        : showOfflineStatus && !isCompleted
          ? 'Offline · Disponível'
          : isCompleted
            ? 'Concluído'
            : pct > 0
              ? `${remainingMin} min restantes`
              : 'Não ouvido';

  const playbackBadge = isCompleted
    ? '✓ Ouvido'
    : pct > 0
      ? `▶ ${pct}%`
      : 'Não ouvido';

  return (
    <article
      className="filters-ep-card"
      style={{ flexDirection: 'column', alignItems: 'stretch', gap: 8 }}
      data-testid={`episode_card_${episode.id}`}
    >
      <div style={{ display: 'flex', alignItems: 'flex-start', gap: 12 }}>
        <button
          type="button"
          onClick={onOpenDetail}
          style={{
            display: 'flex',
            alignItems: 'flex-start',
            gap: 12,
            flex: 1,
            minWidth: 0,
            textAlign: 'left',
            padding: 0,
          }}
        >
          <PodcastArtwork
            src={episode.creatorAvatar}
            alt={episode.title}
            title={episode.creatorName}
            feedUrl={episode.feedUrl}
            style={{ width: 56, height: 56, borderRadius: 12, objectFit: 'cover', flexShrink: 0 }}
          />
          <div style={{ flex: 1, minWidth: 0 }}>
            <div
              style={{
                fontSize: 14,
                lineHeight: '19px',
                fontWeight: 700,
                color: isPlaying ? 'var(--primary)' : 'var(--text-primary)',
                display: '-webkit-box',
                WebkitLineClamp: 2,
                WebkitBoxOrient: 'vertical',
                overflow: 'hidden',
              }}
            >
              {episode.title}
            </div>
            {episode.creatorName && (
              <div style={{ fontSize: 12, color: 'var(--text-secondary)', marginTop: 2 }} className="truncate-1">
                {episode.creatorName}
              </div>
            )}
            <div className="filters-ep-meta-row">
              {shortDate && <span>{shortDate} ·</span>}
              {episode.fullDuration && <span>{episode.fullDuration}</span>}
              <span className={`filters-pill${isCompleted ? ' active' : pct > 0 ? ' progress' : ''}`}>
                {playbackBadge}
              </span>
              {isQueued && <span className="filters-pill queued">Na fila</span>}
              {badgeText && <span className="filters-pill context">{badgeText}</span>}
            </div>
          </div>
        </button>

        <button
          type="button"
          className="touch-target"
          onClick={onPlay}
          aria-label={
            isPlaying
              ? `A reproduzir ${episode.title}`
              : isCompleted
                ? `Repetir ${episode.title}`
                : `Reproduzir ${episode.title}`
          }
          data-testid={`episode_play_button_${episode.id}`}
          style={{ flexShrink: 0 }}
        >
          <span
            className="filters-play-circle"
            style={{
              background: isCompleted && !isPlaying ? 'var(--surface-variant)' : 'var(--play)',
              color: isCompleted && !isPlaying ? 'var(--primary)' : '#ffffff',
            }}
          >
            {isPlaying ? <Radio size={17} /> : isCompleted ? <RotateCcw size={17} /> : <Play size={17} />}
          </span>
        </button>
      </div>

      <div>
        <div className="signal-bar" style={{ height: 3 }}>
          <div className="signal-bar-fill" style={{ width: `${pct}%`, background: 'var(--primary)' }} />
        </div>
        <div
          style={{
            marginTop: 4,
            fontSize: 11,
            color: isPlaying ? 'var(--primary)' : 'var(--text-secondary)',
          }}
          className="truncate-1"
        >
          {statusLine}
        </div>
      </div>

      <div className="filters-ep-action-strip">
        <div className="filters-ep-action-scroll">
          <button
            type="button"
            className={`filters-compact-action${isQueued ? ' active' : ''}`}
            onClick={onToggleQueue}
            data-testid={`episode_queue_action_${episode.id}`}
          >
            <ListPlus size={16} />
            <span>{isQueued ? 'Na fila' : 'Fila'}</span>
          </button>

          <button
            type="button"
            className={`filters-compact-action${isCompleted ? ' active' : ''}`}
            onClick={onMarkPlayed}
            data-testid={`episode_played_action_${episode.id}`}
          >
            <CheckCircle2 size={16} />
            <span>Ouvido</span>
          </button>

          <button
            type="button"
            className={`filters-compact-action${isArchived ? ' active' : ''}`}
            onClick={onToggleArchive}
            data-testid={`episode_archive_action_${episode.id}`}
          >
            <Archive size={16} />
            <span>{isArchived ? 'Arquivado' : 'Arquivo'}</span>
          </button>

          <button
            type="button"
            className={`filters-compact-action${isDownloaded || isDownloading ? ' active' : ''}`}
            disabled={isDownloading}
            onClick={onToggleDownload}
            data-testid={`episode_download_action_${episode.id}`}
          >
            {isDownloaded ? <DownloadCloud size={16} /> : <Download size={16} />}
            <span>{isDownloading ? 'A baixar...' : isDownloaded ? 'Offline' : 'Baixar'}</span>
          </button>

          <button
            type="button"
            className="filters-compact-action youtube"
            onClick={() => openYoutubeSearch(episode)}
            data-testid={`episode_youtube_action_${episode.id}`}
          >
            <Youtube size={16} />
            <span>YouTube</span>
          </button>

          {onRemoveFromPlaylist && (
            <button
              type="button"
              className="filters-compact-action danger"
              onClick={onRemoveFromPlaylist}
              data-testid={`episode_remove_playlist_action_${episode.id}`}
            >
              <Trash2 size={16} />
              <span>Remover</span>
            </button>
          )}
        </div>

        <button
          type="button"
          className="touch-target"
          onClick={() => setMenuOpen((v) => !v)}
          aria-label="Mais ações do episódio"
          aria-expanded={menuOpen}
        >
          <MoreVertical size={17} />
        </button>
      </div>

      {menuOpen && (
        <div className="filters-ep-overflow-menu">
          <button
            type="button"
            className="quick-chip"
            onClick={() => {
              onPlay();
              setMenuOpen(false);
            }}
          >
            <Play size={14} /> Reproduzir agora
          </button>
          <button
            type="button"
            className="quick-chip"
            onClick={() => {
              onPlayNext();
              setMenuOpen(false);
            }}
          >
            <ListEnd size={14} /> Tocar a seguir
          </button>
          <button
            type="button"
            className="quick-chip"
            onClick={() => {
              onToggleSave();
              setMenuOpen(false);
            }}
          >
            <Bookmark size={14} fill={isSaved ? 'currentColor' : 'none'} />
            {isSaved ? 'Remover dos salvos' : 'Guardar nos salvos'}
          </button>
          {onAddToPlaylist && (
            <button
              type="button"
              className="quick-chip"
              onClick={() => {
                onAddToPlaylist();
                setMenuOpen(false);
              }}
            >
              <ListMusic size={14} /> Adicionar à playlist
            </button>
          )}
          <button
            type="button"
            className="quick-chip"
            onClick={() => {
              onOpenDetail();
              setMenuOpen(false);
            }}
          >
            <Info size={14} /> Detalhes do episódio
          </button>
        </div>
      )}
    </article>
  );
}

export function EmptyLibraryState({
  message,
  subtitle,
}: {
  message: string;
  subtitle?: string;
}) {
  return (
    <div className="card" style={{ textAlign: 'center', padding: 28, display: 'grid', gap: 6 }}>
      <div style={{ fontSize: 15, fontWeight: 700, color: 'var(--text-primary)' }}>{message}</div>
      {subtitle && (
        <div style={{ fontSize: 12.5, color: 'var(--text-secondary)', lineHeight: 1.45 }}>
          {subtitle}
        </div>
      )}
    </div>
  );
}
