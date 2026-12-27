import { useState } from 'react';
import {
  BookmarkPlus,
  Car,
  ChevronDown,
  Gauge,
  ListMusic,
  Moon,
  Pause,
  Play,
  RotateCcw,
  RotateCw,
  Share2,
  Sliders,
} from 'lucide-react';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import { formatDurationMs } from '../services/rssAndProxy';
import type { PodcastEpisode } from '../types/models';
import {
  AudioEffectsSheet,
  CarModeOverlay,
  SleepTimerSheet,
  UpNextQueueSheet,
} from './PlayerSheets';

interface FullPlayerModalProps {
  onClose: () => void;
  onOpenEpisodeDetail: (episode: PodcastEpisode) => void;
}

export function FullPlayerModal({ onClose, onOpenEpisodeDetail }: FullPlayerModalProps) {
  const { addBookmark, showToast } = useAppState();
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

  const [sheet, setSheet] = useState<'none' | 'queue' | 'effects' | 'sleep' | 'car'>('none');

  if (!currentItem) return null;

  const isRadio = currentItem.kind === 'radio';
  const title = isRadio ? currentItem.station.name : currentItem.episode.title;
  const sub = isRadio
    ? `Em direto · ${currentItem.station.region}`
    : `${currentItem.episode.creatorName} · ${currentItem.episode.topic}`;
  const art = isRadio ? currentItem.station.imageUrl : currentItem.episode.creatorAvatar;
  const maxMs = isRadio ? 100 : Math.max(1, durationMs || currentItem.episode.fullDurationMs);

  const cycleSpeed = () => {
    const speeds = [0.8, 1, 1.25, 1.5, 1.75, 2];
    const idx = speeds.findIndex((s) => Math.abs(s - playbackSpeed) < 0.05);
    setPlaybackSpeed(speeds[(idx + 1) % speeds.length]);
  };

  const handleShare = async () => {
    const url = isRadio ? currentItem.station.streamUrl : currentItem.episode.audioUrl;
    try {
      if (navigator.share) {
        await navigator.share({ title, text: sub, url });
      } else {
        await navigator.clipboard.writeText(`${title} — ${url}`);
        showToast('Ligação copiada.');
      }
    } catch {
      // Ignore user cancel.
    }
  };

  if (sheet === 'car') {
    return (
      <CarModeOverlay
        onExit={() => setSheet('none')}
        onBookmark={() => {
          if (currentItem.kind === 'episode') {
            addBookmark(currentItem.episode, positionMs, 'Marcador (Modo Carro)');
          }
        }}
      />
    );
  }

  return (
    <div
      className="modal-backdrop"
      style={{ padding: 0, alignItems: 'stretch', background: 'var(--bg)' }}
      role="dialog"
      aria-modal="true"
      aria-label="Leitor completo"
      data-testid="full_player_modal"
    >
      <div
        style={{
          width: '100%',
          maxWidth: 680,
          margin: '0 auto',
          padding: 'calc(var(--safe-top) + 12px) 20px calc(var(--safe-bottom) + 20px)',
          display: 'flex',
          flexDirection: 'column',
          justifyContent: 'space-between',
          minHeight: '100dvh',
          overflowY: 'auto',
          gap: 16,
        }}
      >
        {/* Header */}
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
          <button
            type="button"
            className="icon-btn-uniform"
            onClick={onClose}
            aria-label="Minimizar leitor"
            data-testid="full_player_close_btn"
          >
            <ChevronDown size={22} />
          </button>
          <div style={{ fontSize: 12, fontWeight: 800, color: 'var(--text-secondary)', letterSpacing: '0.06em' }}>
            {isRadio ? 'EM DIRETO' : 'A REPRODUZIR'}
          </div>
          <button
            type="button"
            className="icon-btn-uniform"
            onClick={() => setSheet('queue')}
            aria-label="Abrir fila de reprodução"
            data-testid="full_player_queue_btn"
          >
            <ListMusic size={20} />
          </button>
        </div>

        {/* Artwork & Meta */}
        <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', textAlign: 'center', gap: 12 }}>
          <img
            src={art || '/lydracast-icon.jpg'}
            alt={title}
            style={{
              width: 'min(290px, 72vw)',
              aspectRatio: '1',
              borderRadius: 20,
              objectFit: 'cover',
              border: '1px solid var(--outline)',
              background: 'var(--surface-elevated)',
              cursor: isRadio ? 'default' : 'pointer',
            }}
            onClick={() => {
              if (!isRadio) {
                onClose();
                onOpenEpisodeDetail(currentItem.episode);
              }
            }}
            onError={(e) => {
              e.currentTarget.src = '/icon.svg';
            }}
          />
          <div>
            <h2 style={{ margin: 0, fontSize: 20, fontWeight: 900, lineHeight: 1.25 }}>{title}</h2>
            <p style={{ margin: '4px 0 0', fontSize: 13, color: 'var(--text-secondary)' }}>{sub}</p>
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
            <div style={{ display: 'grid', gap: 6 }}>
              <input
                type="range"
                min={0}
                max={maxMs}
                value={Math.min(maxMs, positionMs)}
                onChange={(e) => seekToMs(Number(e.target.value))}
                aria-label="Posição de reprodução"
                style={{ width: '100%', accentColor: 'var(--primary)' }}
              />
              <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: 12, color: 'var(--text-secondary)' }} className="tabular">
                <span>{formatDurationMs(positionMs)}</span>
                <span>-{formatDurationMs(Math.max(0, maxMs - positionMs))}</span>
              </div>
            </div>
          )}
        </div>

        {/* Primary Transport */}
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'center', gap: 22 }}>
          {!isRadio && (
            <button
              type="button"
              className="touch-target"
              onClick={() => seekByMs(-15000)}
              aria-label="Recuar 15 segundos"
              style={{ width: 56, height: 56, borderRadius: 'var(--radius-full)', border: '1px solid var(--outline)', background: 'var(--surface)' }}
            >
              <RotateCcw size={22} />
            </button>
          )}
          <button
            type="button"
            onClick={togglePlayPause}
            aria-label={isPlaying ? 'Pausar' : 'Reproduzir'}
            data-testid="full_player_play_btn"
            style={{
              width: 78,
              height: 78,
              borderRadius: 'var(--radius-full)',
              background: isRadio ? 'var(--live-red)' : 'var(--play)',
              color: '#ffffff',
              display: 'inline-flex',
              alignItems: 'center',
              justifyContent: 'center',
            }}
          >
            {isPlaying ? <Pause size={34} /> : <Play size={34} />}
          </button>
          {!isRadio && (
            <button
              type="button"
              className="touch-target"
              onClick={() => seekByMs(30000)}
              aria-label="Avançar 30 segundos"
              style={{ width: 56, height: 56, borderRadius: 'var(--radius-full)', border: '1px solid var(--outline)', background: 'var(--surface)' }}
            >
              <RotateCw size={22} />
            </button>
          )}
        </div>

        {/* Bottom Utility Toolbar */}
        <div
          style={{
            display: 'grid',
            gridTemplateColumns: 'repeat(6, 1fr)',
            gap: 4,
            background: 'var(--surface)',
            border: '1px solid var(--outline)',
            borderRadius: 'var(--radius-md)',
            padding: 6,
          }}
        >
          <button
            type="button"
            className="pc-rail-action"
            onClick={cycleSpeed}
            disabled={isRadio}
            aria-label="Velocidade"
          >
            <Gauge size={18} />
            <span className="tabular">{playbackSpeed}×</span>
          </button>
          <button
            type="button"
            className={`pc-rail-action${sleepTimerRemainingSec ? ' active' : ''}`}
            onClick={() => setSheet('sleep')}
            aria-label="Temporizador de sono"
          >
            <Moon size={18} />
            <span className="tabular">
              {sleepTimerRemainingSec ? `${Math.ceil(sleepTimerRemainingSec / 60)}m` : 'Sono'}
            </span>
          </button>
          <button
            type="button"
            className={`pc-rail-action${effects.enabled ? ' active' : ''}`}
            onClick={() => setSheet('effects')}
            aria-label="Efeitos de áudio"
          >
            <Sliders size={18} />
            <span>EQ</span>
          </button>
          <button
            type="button"
            className="pc-rail-action"
            disabled={isRadio}
            onClick={() => {
              if (!isRadio) addBookmark(currentItem.episode, positionMs, 'Marcador do leitor');
            }}
            aria-label="Guardar marcador"
          >
            <BookmarkPlus size={18} />
            <span>Nota</span>
          </button>
          <button type="button" className="pc-rail-action" onClick={handleShare} aria-label="Partilhar">
            <Share2 size={18} />
            <span>Partilha</span>
          </button>
          <button
            type="button"
            className="pc-rail-action"
            onClick={() => setSheet('car')}
            aria-label="Modo Carro"
            data-testid="full_player_car_mode_btn"
          >
            <Car size={18} />
            <span>Carro</span>
          </button>
        </div>
      </div>

      {sheet === 'queue' && <UpNextQueueSheet onClose={() => setSheet('none')} />}
      {sheet === 'effects' && <AudioEffectsSheet onClose={() => setSheet('none')} />}
      {sheet === 'sleep' && <SleepTimerSheet onClose={() => setSheet('none')} />}
    </div>
  );
}
