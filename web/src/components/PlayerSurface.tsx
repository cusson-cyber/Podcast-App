import { useState } from 'react';
import {
  BookmarkPlus,
  BookOpen,
  Car,
  Compass,
  FileText,
  Gauge,
  Headphones,
  ListVideo,
  MessageSquareText,
  Moon,
  Share2,
  Sliders,
  Sparkles,
  Youtube,
} from 'lucide-react';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import { formatDurationMs } from '../services/rssAndProxy';
import type { PlayerToolbarAction, PodcastChannel, PodcastEpisode } from '../types/models';
import {
  ArtworkWideWaveform,
  InlineChapterPill,
  PlayerTopHeaderBar,
} from './PlayerHeaderAndArtwork';
import {
  PlayerQuickActionsRow,
  PlayerTitleAndReactionsRow,
  PlayerTransportRow,
} from './PlayerTransportAndActions';
import { PlayerInlineTools, type InlinePlayerPanel } from './PlayerInlineTools';
import { CustomPlayerScrubber } from './PlayerScrubberAndWave';
import { AudioEffectsSheet, CarModeOverlay, SleepTimerSheet } from './PlayerSheets';
import { QuoteCardModal } from './QuoteCardModal';

interface PlayerSurfaceProps {
  variant: 'modal' | 'docked';
  onClose?: () => void;
  onOpenEpisodeDetail: (episode: PodcastEpisode) => void;
  onOpenChannel?: (channel: PodcastChannel) => void;
  onOpenHistory?: () => void;
  onExplorePodcasts?: () => void;
  onOpenSettings: () => void;
}

export function PlayerSurface({
  variant,
  onClose,
  onOpenEpisodeDetail,
  onOpenChannel,
  onOpenHistory,
  onExplorePodcasts,
  onOpenSettings,
}: PlayerSurfaceProps) {
  const {
    state,
    downloadedMap,
    downloadingIds,
    toggleLike,
    downloadEpisode,
    removeDownload,
    addBookmark,
    getEffectiveCategory,
    showToast,
  } = useAppState();
  const {
    currentItem,
    isPlaying,
    isBuffering,
    positionMs,
    durationMs,
    playbackSpeed,
    sleepTimerRemainingSec,
    effects,
    playEpisode,
    togglePlayPause,
    seekToMs,
    seekByMs,
    setPlaybackSpeed,
    getSignalLevel,
  } = useAudioEngine();

  const [inlinePanel, setInlinePanel] = useState<InlinePlayerPanel>('none');
  const [modalSheet, setModalSheet] = useState<'none' | 'effects' | 'sleep' | 'car' | 'quote'>('none');
  const [dislikedIds, setDislikedIds] = useState<Record<string, boolean>>({});

  if (!currentItem) {
    if (variant !== 'docked') return null;
    return (
      <div className="player-surface" style={{ justifyContent: 'center', padding: 28, textAlign: 'center' }}>
        <div style={{ display: 'grid', gap: 14, justifyItems: 'center', maxWidth: 320, margin: '0 auto' }}>
          <div
            style={{
              width: 76,
              height: 76,
              borderRadius: 22,
              background: 'color-mix(in srgb, var(--primary) 13%, transparent)',
              border: '1px solid color-mix(in srgb, var(--primary) 34%, transparent)',
              display: 'inline-flex',
              alignItems: 'center',
              justifyContent: 'center',
            }}
          >
            <Headphones size={34} color="var(--primary)" />
          </div>
          <h2 style={{ margin: 0, fontSize: 19, fontWeight: 900 }}>Player Principal Pronto</h2>
          <p style={{ margin: 0, fontSize: 13, color: 'var(--text-secondary)', lineHeight: 1.5 }}>
            Selecione um episódio no painel central ou em Para Você para controlar a reprodução aqui.
          </p>
          {onExplorePodcasts && (
            <button type="button" className="btn-primary" onClick={onExplorePodcasts}>
              <Compass size={17} /> Descobrir Episódios
            </button>
          )}
        </div>
      </div>
    );
  }

  const isRadio = currentItem.kind === 'radio';
  const ep = isRadio ? null : currentItem.episode;
  const title = isRadio ? currentItem.station.name : currentItem.episode.title;
  const creatorName = isRadio ? currentItem.station.region : currentItem.episode.creatorName || 'Canal de Podcast';
  const badgeLabel = isRadio
    ? currentItem.station.category
    : getEffectiveCategory(currentItem.episode.channelId, currentItem.episode.topic);
  const art = isRadio ? currentItem.station.imageUrl : currentItem.episode.creatorAvatar;
  const maxMs = isRadio ? 100 : Math.max(1, durationMs || currentItem.episode.fullDurationMs);
  const progressRatio = isRadio ? 0 : Math.min(1, Math.max(0, positionMs / maxMs));

  const isLiked = ep ? state.likedEpisodeIds.includes(ep.id) : false;
  const isDisliked = ep ? Boolean(dislikedIds[ep.id]) : false;
  const isDownloaded = ep ? Boolean(downloadedMap[ep.id]) : false;
  const isDownloading = ep ? Boolean(downloadingIds[ep.id]) : false;
  const bookmarksCount = ep ? state.bookmarks.filter((b) => b.episodeId === ep.id).length : 0;

  const prevHistoryEp = ep
    ? state.historyEpisodeIds
        .filter((id) => id !== ep.id)
        .map((id) => state.episodes.find((e) => e.id === id))
        .find((e): e is PodcastEpisode => Boolean(e))
    : undefined;
  const nextQueueEp = state.queue
    .map((id) => state.episodes.find((e) => e.id === id))
    .find((e): e is PodcastEpisode => Boolean(e) && e?.id !== ep?.id);

  const toggleInline = (next: InlinePlayerPanel) => {
    setInlinePanel((curr) => (curr === next ? 'none' : next));
  };

  const openCreator = () => {
    if (!ep) return;
    const ch = state.subscribedChannels.find(
      (c) => c.id === ep.channelId || (ep.feedUrl && c.feedUrl === ep.feedUrl)
    );
    if (ch && onOpenChannel) {
      onClose?.();
      onOpenChannel(ch);
    } else {
      onClose?.();
      onOpenEpisodeDetail(ep);
    }
  };

  const handleShare = async () => {
    const shareTitle = title;
    const shareText = ep
      ? `A ouvir "${ep.title}" (${ep.creatorName}) em ${formatDurationMs(positionMs)} no Lydra Cast.`
      : `A ouvir "${title}" em direto no Lydra Cast.`;
    try {
      if (navigator.share) {
        await navigator.share({ title: shareTitle, text: shareText, url: ep?.audioUrl || window.location.href });
      } else if (navigator.clipboard?.writeText) {
        await navigator.clipboard.writeText(shareText);
        showToast('Ligação copiada para a área de transferência.');
      } else if (ep) {
        setModalSheet('quote');
      }
    } catch {
      // User cancelled share dialog.
    }
  };

  const handleOpenYouTube = () => {
    const query = encodeURIComponent(ep ? `${ep.title} ${ep.creatorName}` : title);
    window.open(`https://www.youtube.com/results?search_query=${query}`, '_blank', 'noopener,noreferrer');
  };

  const cycleSpeed = () => {
    const speeds = [0.8, 1, 1.25, 1.5, 1.75, 2];
    const idx = speeds.findIndex((s) => Math.abs(s - playbackSpeed) < 0.05);
    setPlaybackSpeed(speeds[(idx + 1) % speeds.length]);
  };

  if (modalSheet === 'car') {
    return (
      <CarModeOverlay
        onExit={() => setModalSheet('none')}
        onBookmark={() => {
          if (ep) addBookmark(ep, positionMs, 'Marcador (Modo Carro)');
        }}
      />
    );
  }

  const renderTool = (action: PlayerToolbarAction) => {
    const chaptersCount = ep?.chapters?.length ?? 0;
    const meta: Record<
      PlayerToolbarAction,
      { label: string; icon: typeof BookOpen; active: boolean; disabled: boolean; tone?: string; onClick: () => void }
    > = {
      youtube: { label: 'YouTube', icon: Youtube, active: false, disabled: false, tone: ' youtube', onClick: handleOpenYouTube },
      effects: { label: 'Efeitos', icon: Sliders, active: effects.enabled || Boolean(sleepTimerRemainingSec), disabled: false, onClick: () => setModalSheet('effects') },
      summary: { label: 'Resumo IA', icon: Sparkles, active: inlinePanel === 'summary' || Boolean(ep?.summaryText), disabled: isRadio, tone: ' ai', onClick: () => toggleInline('summary') },
      qa: { label: 'Q&A IA', icon: MessageSquareText, active: inlinePanel === 'qa', disabled: isRadio, tone: ' ai', onClick: () => toggleInline('qa') },
      transcript: { label: 'Texto', icon: FileText, active: inlinePanel === 'transcript' || Boolean(ep?.transcriptUrl), disabled: isRadio, onClick: () => toggleInline('transcript') },
      chapters: { label: chaptersCount > 0 ? `Cap. (${chaptersCount})` : 'Capítulos', icon: BookOpen, active: inlinePanel === 'chapters' || chaptersCount > 0, disabled: isRadio, onClick: () => toggleInline('chapters') },
      playlist: { label: 'Playlist', icon: ListVideo, active: inlinePanel === 'playlist', disabled: isRadio, onClick: () => toggleInline('playlist') },
      sleep: { label: sleepTimerRemainingSec ? `${Math.ceil(sleepTimerRemainingSec / 60)}m` : 'Sono', icon: Moon, active: Boolean(sleepTimerRemainingSec), disabled: false, onClick: () => setModalSheet('sleep') },
      speed: { label: `${playbackSpeed}×`, icon: Gauge, active: Math.abs(playbackSpeed - 1) > 0.01, disabled: isRadio, onClick: cycleSpeed },
      bookmark: { label: bookmarksCount > 0 ? `Nota (${bookmarksCount})` : 'Nota', icon: BookmarkPlus, active: inlinePanel === 'bookmarks' || bookmarksCount > 0, disabled: isRadio, onClick: () => toggleInline('bookmarks') },
      share: { label: 'Cartão', icon: Share2, active: false, disabled: isRadio, onClick: () => setModalSheet('quote') },
      car_mode: { label: 'Carro', icon: Car, active: false, disabled: false, onClick: () => setModalSheet('car') },
    };
    const item = meta[action];
    const Icon = item.icon;
    return (
      <button
        key={action}
        type="button"
        disabled={item.disabled}
        className={`player-tool-btn${item.tone ?? ''}${item.active ? ' active' : ''}`}
        onClick={item.onClick}
        aria-label={item.label}
        data-testid={`player_tool_${action}`}
      >
        {item.active && !item.tone && <span className="player-tool-active-dot" aria-hidden="true" />}
        <Icon size={18} />
        <span className="tabular">{item.label}</span>
      </button>
    );
  };

  return (
    <div className="player-surface" data-testid={variant === 'modal' ? 'full_player_modal' : 'docked_player_pane'}>
      {art && <img src={art} alt="" className="player-bg-blur" aria-hidden="true" />}
      <div className="player-bg-scrim" aria-hidden="true" />

      <div className="player-surface-inner">
        <PlayerTopHeaderBar
          variant={variant}
          isRadio={isRadio}
          isPlaying={isPlaying}
          creatorName={creatorName}
          onClose={onClose}
          onEnterCarMode={() => setModalSheet('car')}
          onOpenCreator={openCreator}
          onOpenHistory={() => { onClose?.(); onOpenHistory?.(); }}
          onShareEpisode={() => void handleShare()}
          onOpenQuoteCard={() => setModalSheet('quote')}
          onOpenReorder={() => toggleInline('reorder')}
          onReportEpisode={() => showToast('Obrigado pelo feedback.')}
        />

        <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', gap: 10 }}>
          <div
            className={`player-art-stage${isPlaying ? ' playing' : ''}`}
            style={{
              width: variant === 'docked' ? 'min(228px, 62%)' : 'min(286px, 74vw)',
              cursor: isRadio ? 'default' : 'pointer',
            }}
            onClick={() => {
              if (ep) {
                onClose?.();
                onOpenEpisodeDetail(ep);
              }
            }}
          >
            <img
              src={art || '/lydracast-icon.jpg'}
              alt={title}
              style={{ width: '100%', height: '100%', objectFit: 'cover' }}
              onError={(e) => {
                e.currentTarget.src = '/lydracast-icon.jpg';
              }}
            />
            <span className="player-art-badge">{badgeLabel}</span>
            <ArtworkWideWaveform isPlaying={isPlaying} getSignalLevel={getSignalLevel} />
          </div>
        </div>

        <div style={{ display: 'grid', gap: 10 }}>
          {!isRadio && ep?.chapters && ep.chapters.length > 0 && (
            <InlineChapterPill
              chapters={ep.chapters}
              positionMs={positionMs}
              onOpenChapters={() => toggleInline('chapters')}
              onSeekMs={seekToMs}
            />
          )}

          {isRadio ? (
            <div style={{ display: 'grid', gap: 6 }}>
              <div className="signal-bar">
                <div className={`signal-bar-fill${isPlaying ? '' : ' indeterminate'}`} style={{ width: isPlaying ? '100%' : undefined }} />
              </div>
              <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'center', gap: 6, fontSize: 12, color: 'var(--live-red)', fontWeight: 700 }}>
                <span className="live-dot" aria-hidden="true" /> Transmissão ao vivo
              </div>
            </div>
          ) : (
            <CustomPlayerScrubber positionMs={positionMs} maxMs={maxMs} chapters={ep?.chapters} onSeekMs={seekToMs} />
          )}

          <PlayerTitleAndReactionsRow
            title={title}
            creatorLabel={creatorName}
            isRadio={isRadio}
            isDocked={variant === 'docked'}
            isLiked={isLiked}
            isDisliked={isDisliked}
            onDislike={() => {
              if (!ep) return;
              setDislikedIds((prev) => ({ ...prev, [ep.id]: true }));
              showToast('Menos episódios como este.');
            }}
            onToggleLike={() => ep && toggleLike(ep.id)}
            onOpenCreator={openCreator}
          />

          <PlayerTransportRow
            isRadio={isRadio}
            isPlaying={isPlaying}
            isBuffering={isBuffering}
            progressRatio={progressRatio}
            hasPrevious={Boolean(prevHistoryEp)}
            hasNext={Boolean(nextQueueEp)}
            onPlayPrevious={() => prevHistoryEp && void playEpisode(prevHistoryEp, state.episodeProgress[prevHistoryEp.id] || 0)}
            onSkipBack={() => seekByMs(-10000)}
            onTogglePlay={togglePlayPause}
            onSkipForward={() => seekByMs(30000)}
            onSkipNext={() => nextQueueEp && void playEpisode(nextQueueEp, state.episodeProgress[nextQueueEp.id] || 0)}
          />

          <PlayerQuickActionsRow
            isRadio={isRadio}
            bookmarksCount={bookmarksCount}
            queueCount={state.queue.length}
            isDownloaded={isDownloaded}
            isDownloading={isDownloading}
            onOpenBookmarks={() => toggleInline('bookmarks')}
            onToggleDownload={() => ep && (isDownloaded ? void removeDownload(ep.id) : void downloadEpisode(ep))}
            onOpenHistory={() => { onClose?.(); onOpenHistory?.(); }}
            onShare={() => void handleShare()}
            onOpenQueue={() => toggleInline('queue')}
          />
        </div>

        <PlayerInlineTools
          panel={inlinePanel}
          episode={ep}
          onClose={() => setInlinePanel('none')}
          onOpenSettings={onOpenSettings}
        />

        <div className="player-toolbar-card" data-testid="player_bottom_toolbar">
          <div className="player-toolbar-strip">{state.toolbarActions.map(renderTool)}</div>
        </div>
      </div>

      {modalSheet === 'effects' && <AudioEffectsSheet onClose={() => setModalSheet('none')} />}
      {modalSheet === 'sleep' && <SleepTimerSheet onClose={() => setModalSheet('none')} />}
      {modalSheet === 'quote' && ep && (
        <QuoteCardModal episode={ep} timestampMs={positionMs} onClose={() => setModalSheet('none')} />
      )}
    </div>
  );
}
