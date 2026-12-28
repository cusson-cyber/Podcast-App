import { useState } from 'react';
import {
  BookmarkPlus,
  BookOpen,
  Car,
  ChevronDown,
  Compass,
  FileText,
  Gauge,
  Headphones,
  ListMusic,
  ListVideo,
  MessageSquareText,
  Moon,
  Pause,
  Play,
  RotateCcw,
  RotateCw,
  Share2,
  Sliders,
  SlidersHorizontal,
  Sparkles,
} from 'lucide-react';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import { formatDurationMs } from '../services/rssAndProxy';
import type { PlayerToolbarAction, PodcastEpisode } from '../types/models';
import { PlayerInlineTools, type InlinePlayerPanel } from './PlayerInlineTools';
import { AudioEffectsSheet, CarModeOverlay, SleepTimerSheet } from './PlayerSheets';
import { QuoteCardModal } from './QuoteCardModal';

interface PlayerSurfaceProps {
  variant: 'modal' | 'docked';
  onClose?: () => void;
  onOpenEpisodeDetail: (episode: PodcastEpisode) => void;
  onExplorePodcasts?: () => void;
  onOpenSettings: () => void;
}

export function PlayerSurface({
  variant,
  onClose,
  onOpenEpisodeDetail,
  onExplorePodcasts,
  onOpenSettings,
}: PlayerSurfaceProps) {
  const { state, addBookmark, getEffectiveCategory } = useAppState();
  const {
    currentItem,
    isPlaying,
    positionMs,
    durationMs,
    playbackSpeed,
    sleepTimerRemainingSec,
    effects,
    togglePlayPause,
    seekToMs,
    seekByMs,
    setPlaybackSpeed,
  } = useAudioEngine();

  const [inlinePanel, setInlinePanel] = useState<InlinePlayerPanel>('none');
  const [modalSheet, setModalSheet] = useState<'none' | 'effects' | 'sleep' | 'car' | 'quote'>('none');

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
  const sub = isRadio
    ? `Em direto · ${currentItem.station.region}`
    : `${currentItem.episode.creatorName} · ${getEffectiveCategory(
        currentItem.episode.channelId,
        currentItem.episode.topic
      )}`;
  const badgeLabel = isRadio
    ? currentItem.station.category
    : getEffectiveCategory(currentItem.episode.channelId, currentItem.episode.topic);
  const art = isRadio ? currentItem.station.imageUrl : currentItem.episode.creatorAvatar;
  const maxMs = isRadio ? 100 : Math.max(1, durationMs || currentItem.episode.fullDurationMs);

  const activeChapter = ep?.chapters?.find(
    (c, i, arr) =>
      positionMs >= c.startTimeMs &&
      (i === arr.length - 1 || positionMs < arr[i + 1].startTimeMs)
  );

  const cycleSpeed = () => {
    const speeds = [0.8, 1, 1.25, 1.5, 1.75, 2];
    const idx = speeds.findIndex((s) => Math.abs(s - playbackSpeed) < 0.05);
    setPlaybackSpeed(speeds[(idx + 1) % speeds.length]);
  };

  const toggleInline = (next: InlinePlayerPanel) => {
    setInlinePanel((curr) => (curr === next ? 'none' : next));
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
    switch (action) {
      case 'chapters':
        return (
          <button
            key={action}
            type="button"
            disabled={isRadio}
            className={`player-tool-btn${inlinePanel === 'chapters' ? ' active' : ''}`}
            onClick={() => toggleInline('chapters')}
            aria-label="Capítulos"
          >
            <BookOpen size={17} />
            <span>Capítulos</span>
          </button>
        );
      case 'transcript':
        return (
          <button
            key={action}
            type="button"
            disabled={isRadio}
            className={`player-tool-btn${inlinePanel === 'transcript' ? ' active' : ''}`}
            onClick={() => toggleInline('transcript')}
            aria-label="Transcrição"
          >
            <FileText size={17} />
            <span>Texto</span>
          </button>
        );
      case 'summary':
        return (
          <button
            key={action}
            type="button"
            disabled={isRadio}
            className={`player-tool-btn${inlinePanel === 'summary' ? ' active' : ''}`}
            onClick={() => toggleInline('summary')}
            aria-label="Resumo IA"
          >
            <Sparkles size={17} />
            <span>Resumo</span>
          </button>
        );
      case 'qa':
        return (
          <button
            key={action}
            type="button"
            disabled={isRadio}
            className={`player-tool-btn${inlinePanel === 'qa' ? ' active' : ''}`}
            onClick={() => toggleInline('qa')}
            aria-label="Perguntar à IA"
          >
            <MessageSquareText size={17} />
            <span>Q&amp;A</span>
          </button>
        );
      case 'effects':
        return (
          <button
            key={action}
            type="button"
            className={`player-tool-btn${effects.enabled ? ' active' : ''}`}
            onClick={() => setModalSheet('effects')}
            aria-label="Efeitos de áudio"
          >
            <Sliders size={17} />
            <span>EQ</span>
          </button>
        );
      case 'sleep':
        return (
          <button
            key={action}
            type="button"
            className={`player-tool-btn${sleepTimerRemainingSec ? ' active' : ''}`}
            onClick={() => setModalSheet('sleep')}
            aria-label="Temporizador de sono"
          >
            <Moon size={17} />
            <span className="tabular">
              {sleepTimerRemainingSec ? `${Math.ceil(sleepTimerRemainingSec / 60)}m` : 'Sono'}
            </span>
          </button>
        );
      case 'speed':
        return (
          <button
            key={action}
            type="button"
            disabled={isRadio}
            className="player-tool-btn"
            onClick={cycleSpeed}
            aria-label="Velocidade"
          >
            <Gauge size={17} />
            <span className="tabular">{playbackSpeed}×</span>
          </button>
        );
      case 'playlist':
        return (
          <button
            key={action}
            type="button"
            disabled={isRadio}
            className={`player-tool-btn${inlinePanel === 'playlist' ? ' active' : ''}`}
            onClick={() => toggleInline('playlist')}
            aria-label="Adicionar a playlist"
          >
            <ListVideo size={17} />
            <span>Playlist</span>
          </button>
        );
      case 'bookmark':
        return (
          <button
            key={action}
            type="button"
            disabled={isRadio}
            className="player-tool-btn"
            onClick={() => {
              if (ep) addBookmark(ep, positionMs, 'Marcador do leitor');
            }}
            aria-label="Guardar marcador"
          >
            <BookmarkPlus size={17} />
            <span>Nota</span>
          </button>
        );
      case 'share':
        return (
          <button
            key={action}
            type="button"
            disabled={isRadio}
            className="player-tool-btn"
            onClick={() => setModalSheet('quote')}
            aria-label="Partilhar citação"
          >
            <Share2 size={17} />
            <span>Cartão</span>
          </button>
        );
      case 'car_mode':
        return (
          <button
            key={action}
            type="button"
            className="player-tool-btn"
            onClick={() => setModalSheet('car')}
            aria-label="Modo Carro"
            data-testid="full_player_car_mode_btn"
          >
            <Car size={17} />
            <span>Carro</span>
          </button>
        );
    }
  };

  return (
    <div className="player-surface" data-testid={variant === 'modal' ? 'full_player_modal' : 'docked_player_pane'}>
      {art && <img src={art} alt="" className="player-bg-blur" aria-hidden="true" />}
      <div className="player-bg-scrim" aria-hidden="true" />

      <div className="player-surface-inner">
        {/* Header */}
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8 }}>
          {variant === 'modal' && onClose ? (
            <button
              type="button"
              className="icon-btn-uniform"
              onClick={onClose}
              aria-label="Minimizar leitor"
              data-testid="full_player_close_btn"
            >
              <ChevronDown size={20} />
            </button>
          ) : (
            <button
              type="button"
              className="icon-btn-uniform"
              onClick={() => setModalSheet('car')}
              aria-label="Modo Carro"
            >
              <Car size={18} />
            </button>
          )}

          <div style={{ fontSize: 11, fontWeight: 900, color: 'var(--text-secondary)', letterSpacing: '0.1em' }}>
            {isRadio ? 'EM DIRETO' : 'A REPRODUZIR'}
          </div>

          <div style={{ display: 'flex', gap: 6 }}>
            <button
              type="button"
              className={`icon-btn-uniform${inlinePanel === 'reorder' ? ' active' : ''}`}
              onClick={() => toggleInline('reorder')}
              aria-label="Personalizar barra"
            >
              <SlidersHorizontal size={17} />
            </button>
            <button
              type="button"
              className={`icon-btn-uniform${inlinePanel === 'queue' ? ' active' : ''}`}
              onClick={() => toggleInline('queue')}
              aria-label="Fila de reprodução"
              data-testid="full_player_queue_btn"
            >
              <ListMusic size={18} />
            </button>
          </div>
        </div>

        {/* Artwork Stage with Category Badge & Animated Waveform */}
        <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', textAlign: 'center', gap: 10 }}>
          <div
            className="player-art-stage"
            style={{
              width: variant === 'docked' ? 'min(220px, 60%)' : 'min(268px, 68vw)',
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
            <div className={`waveform-bars${isPlaying ? ' active' : ''}`} aria-hidden="true">
              <span className="waveform-bar" />
              <span className="waveform-bar" />
              <span className="waveform-bar" />
              <span className="waveform-bar" />
            </div>
          </div>

          <div style={{ maxWidth: '100%' }}>
            <h2 style={{ margin: 0, fontSize: variant === 'docked' ? 17 : 19, fontWeight: 900, lineHeight: 1.25 }} className="truncate-2">
              {title}
            </h2>
            <p style={{ margin: '4px 0 0', fontSize: 12.5, color: 'var(--text-secondary)' }} className="truncate-1">
              {activeChapter ? `Capítulo: ${activeChapter.title}` : sub}
            </p>
          </div>
        </div>

        {/* Scrubber / Live Signal */}
        <div>
          {isRadio ? (
            <div style={{ display: 'grid', gap: 6 }}>
              <div className="signal-bar">
                <div
                  className={`signal-bar-fill${isPlaying ? '' : ' indeterminate'}`}
                  style={{ width: isPlaying ? '100%' : undefined }}
                />
              </div>
              <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'center', gap: 6, fontSize: 12, color: 'var(--live-red)', fontWeight: 700 }}>
                <span className="live-dot" aria-hidden="true" /> Transmissão ao vivo
              </div>
            </div>
          ) : (
            <div style={{ display: 'grid', gap: 4 }}>
              <input
                type="range"
                min={0}
                max={maxMs}
                value={Math.min(maxMs, positionMs)}
                onChange={(e) => seekToMs(Number(e.target.value))}
                aria-label="Posição de reprodução"
                style={{ width: '100%', accentColor: 'var(--primary)' }}
              />
              <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: 11.5, color: 'var(--text-secondary)' }} className="tabular">
                <span>{formatDurationMs(positionMs)}</span>
                <span>-{formatDurationMs(Math.max(0, maxMs - positionMs))}</span>
              </div>
            </div>
          )}
        </div>

        {/* Transport */}
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'center', gap: 20 }}>
          {!isRadio && (
            <button
              type="button"
              className="touch-target"
              onClick={() => seekByMs(-15000)}
              aria-label="Recuar 15 segundos"
              style={{ width: 52, height: 52, borderRadius: 'var(--radius-full)', border: '1px solid var(--outline-hairline)', background: 'var(--surface)' }}
            >
              <RotateCcw size={20} />
            </button>
          )}
          <button
            type="button"
            onClick={togglePlayPause}
            aria-label={isPlaying ? 'Pausar' : 'Reproduzir'}
            data-testid="full_player_play_btn"
            style={{
              width: 72,
              height: 72,
              borderRadius: 'var(--radius-full)',
              background: isRadio ? 'var(--live-red)' : 'var(--play)',
              color: '#ffffff',
              display: 'inline-flex',
              alignItems: 'center',
              justifyContent: 'center',
              boxShadow: '0 6px 18px rgba(255, 0, 0, 0.35)',
            }}
          >
            {isPlaying ? <Pause size={30} /> : <Play size={30} />}
          </button>
          {!isRadio && (
            <button
              type="button"
              className="touch-target"
              onClick={() => seekByMs(30000)}
              aria-label="Avançar 30 segundos"
              style={{ width: 52, height: 52, borderRadius: 'var(--radius-full)', border: '1px solid var(--outline-hairline)', background: 'var(--surface)' }}
            >
              <RotateCw size={20} />
            </button>
          )}
        </div>

        {/* Inline Expanded Tool Drawer */}
        <PlayerInlineTools
          panel={inlinePanel}
          episode={ep}
          onClose={() => setInlinePanel('none')}
          onOpenSettings={onOpenSettings}
        />

        {/* Reorderable Horizontal PlayerToolBar */}
        <div className="player-toolbar-card">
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
