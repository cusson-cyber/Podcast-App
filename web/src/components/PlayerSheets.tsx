import { useEffect, useState } from 'react';
import {
  ArrowDown,
  ArrowUp,
  BookmarkPlus,
  GripVertical,
  Pause,
  Play,
  RotateCcw,
  RotateCw,
  SkipForward,
  Trash2,
  X,
} from 'lucide-react';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import type { PodcastEpisode } from '../types/models';

export function UpNextQueueSheet({ onClose }: { onClose: () => void }) {
  const { state, moveQueueItem, moveQueueItemTo, toggleQueue, clearQueue } = useAppState();
  const { playEpisode } = useAudioEngine();
  const [dragIndex, setDragIndex] = useState<number | null>(null);

  const items = state.queue
    .map((id) => state.episodes.find((ep) => ep.id === id))
    .filter((ep): ep is PodcastEpisode => Boolean(ep));

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal-sheet" role="dialog" aria-modal="true" aria-label="Fila de reprodução" onClick={(e) => e.stopPropagation()}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 12 }}>
          <h2 className="section-title">A Seguir ({items.length})</h2>
          <div style={{ display: 'flex', gap: 4 }}>
            {items.length > 0 && (
              <button type="button" className="btn-secondary" onClick={clearQueue}>
                Limpar
              </button>
            )}
            <button type="button" className="touch-target" onClick={onClose} aria-label="Fechar">
              <X size={20} />
            </button>
          </div>
        </div>
        {items.length === 0 ? (
          <p style={{ color: 'var(--text-secondary)', fontSize: 13 }}>A fila está vazia.</p>
        ) : (
          <div style={{ display: 'grid', gap: 8 }}>
            {items.map((ep, idx) => (
              <div
                key={ep.id}
                draggable
                onDragStart={() => setDragIndex(idx)}
                onDragOver={(e) => e.preventDefault()}
                onDrop={() => {
                  if (dragIndex !== null) moveQueueItemTo(dragIndex, idx);
                  setDragIndex(null);
                }}
                className="card"
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  gap: 8,
                  padding: 10,
                  opacity: dragIndex === idx ? 0.55 : 1,
                }}
              >
                <GripVertical size={17} color="var(--text-secondary)" />
                <div style={{ flex: 1, minWidth: 0, cursor: 'pointer' }} onClick={() => playEpisode(ep, state.episodeProgress[ep.id] ?? 0)}>
                  <div style={{ fontSize: 13, fontWeight: 700 }} className="truncate-1">{ep.title}</div>
                  <div style={{ fontSize: 11, color: 'var(--text-secondary)' }} className="truncate-1">
                    {ep.creatorName} · {ep.fullDuration}
                  </div>
                </div>
                <button type="button" className="touch-target" onClick={() => moveQueueItem(idx, -1)} disabled={idx === 0} aria-label="Subir na fila">
                  <ArrowUp size={16} />
                </button>
                <button type="button" className="touch-target" onClick={() => moveQueueItem(idx, 1)} disabled={idx === items.length - 1} aria-label="Descer na fila">
                  <ArrowDown size={16} />
                </button>
                <button type="button" className="touch-target" onClick={() => toggleQueue(ep.id)} aria-label="Remover da fila">
                  <Trash2 size={16} />
                </button>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}

export function AudioEffectsSheet({ onClose }: { onClose: () => void }) {
  const { effects, setEffects } = useAudioEngine();

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal-sheet" role="dialog" aria-modal="true" aria-label="Efeitos de áudio" onClick={(e) => e.stopPropagation()}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 14 }}>
          <h2 className="section-title">Efeitos de Áudio (Web Audio)</h2>
          <button type="button" className="touch-target" onClick={onClose} aria-label="Fechar">
            <X size={20} />
          </button>
        </div>
        <div style={{ display: 'grid', gap: 12 }}>
          <label className="card" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', fontWeight: 700, fontSize: 14 }}>
            <span>Ativar efeitos e equalizador</span>
            <input
              type="checkbox"
              checked={effects.enabled}
              onChange={(e) => setEffects({ ...effects, enabled: e.target.checked })}
            />
          </label>
          <label className="card" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', fontWeight: 600, fontSize: 13 }}>
            <span>Reforço de voz (Voice Boost)</span>
            <input
              type="checkbox"
              checked={effects.voiceBoost}
              onChange={(e) => setEffects({ ...effects, enabled: true, voiceBoost: e.target.checked })}
            />
          </label>
          <label className="card" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', fontWeight: 600, fontSize: 13 }}>
            <span>Acelerar silêncios (Skip Silence)</span>
            <input
              type="checkbox"
              checked={effects.skipSilence}
              onChange={(e) => setEffects({ ...effects, enabled: true, skipSilence: e.target.checked })}
            />
          </label>
          {(
            [
              ['bassGainDb', 'Graves'],
              ['midGainDb', 'Médios (voz)'],
              ['trebleGainDb', 'Agudos'],
            ] as const
          ).map(([key, label]) => (
            <label key={key} style={{ display: 'grid', gap: 4, fontSize: 12, fontWeight: 600 }}>
              <div style={{ display: 'flex', justifyContent: 'space-between' }}>
                <span>{label}</span>
                <span className="tabular">{effects[key]} dB</span>
              </div>
              <input
                type="range"
                min={-8}
                max={8}
                step={1}
                value={effects[key]}
                onChange={(e) => setEffects({ ...effects, enabled: true, [key]: Number(e.target.value) })}
                style={{ accentColor: 'var(--primary)' }}
              />
            </label>
          ))}
        </div>
      </div>
    </div>
  );
}

export function SleepTimerSheet({ onClose }: { onClose: () => void }) {
  const { sleepTimerRemainingSec, setSleepTimerMinutes } = useAudioEngine();
  const options = [5, 10, 15, 30, 45, 60];

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal-sheet" role="dialog" aria-modal="true" aria-label="Temporizador de sono" onClick={(e) => e.stopPropagation()}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 12 }}>
          <h2 className="section-title">Temporizador de Sono</h2>
          <button type="button" className="touch-target" onClick={onClose} aria-label="Fechar">
            <X size={20} />
          </button>
        </div>
        {sleepTimerRemainingSec !== null && (
          <div className="card" style={{ marginBottom: 12, display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <span className="tabular" style={{ fontWeight: 800, color: 'var(--primary)' }}>
              Pausa em {Math.floor(sleepTimerRemainingSec / 60)}:{String(sleepTimerRemainingSec % 60).padStart(2, '0')}
            </span>
            <button type="button" className="btn-secondary" onClick={() => setSleepTimerMinutes(null)}>
              Cancelar
            </button>
          </div>
        )}
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)', gap: 8 }}>
          {options.map((m) => (
            <button
              key={m}
              type="button"
              className="btn-secondary tabular"
              onClick={() => {
                setSleepTimerMinutes(m);
                onClose();
              }}
            >
              {m} min
            </button>
          ))}
        </div>
      </div>
    </div>
  );
}

export function CarModeOverlay({ onExit, onBookmark }: { onExit: () => void; onBookmark: () => void }) {
  const { state } = useAppState();
  const { currentItem, isPlaying, togglePlayPause, seekByMs, playEpisode } = useAudioEngine();

  useEffect(() => {
    let lock: { release: () => Promise<void> } | null = null;
    const nav = navigator as unknown as { wakeLock?: { request: (t: 'screen') => Promise<{ release: () => Promise<void> }> } };
    nav.wakeLock?.request('screen').then((s) => {
      lock = s;
    }).catch(() => undefined);
    return () => {
      lock?.release().catch(() => undefined);
    };
  }, []);

  if (!currentItem) return null;
  const title = currentItem.kind === 'episode' ? currentItem.episode.title : currentItem.station.name;
  const nextEpId = state.queue[0];
  const nextEp = nextEpId ? state.episodes.find((e) => e.id === nextEpId) : undefined;

  return (
    <div
      className="modal-backdrop"
      style={{ padding: 0, background: 'var(--bg)', alignItems: 'stretch' }}
      data-testid="car_mode_overlay"
    >
      <div
        style={{
          width: '100%',
          maxWidth: 760,
          margin: '0 auto',
          minHeight: '100dvh',
          padding: 'calc(var(--safe-top) + 18px) 20px calc(var(--safe-bottom) + 20px)',
          display: 'flex',
          flexDirection: 'column',
          justifyContent: 'space-between',
          gap: 18,
        }}
      >
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
          <span style={{ fontSize: 13, fontWeight: 900, letterSpacing: '0.08em', color: 'var(--primary)' }}>
            MODO CARRO
          </span>
          <button type="button" className="btn-secondary" onClick={onExit}>
            <X size={20} /> Sair
          </button>
        </div>

        <h1 style={{ margin: 0, textAlign: 'center', fontSize: 26, fontWeight: 900, lineHeight: 1.25 }}>
          {title}
        </h1>

        <div style={{ display: 'grid', gridTemplateColumns: '1fr 1.3fr 1fr', gap: 14, alignItems: 'center' }}>
          <button
            type="button"
            className="btn-secondary"
            style={{ minHeight: 92, flexDirection: 'column' }}
            onClick={() => seekByMs(-15000)}
          >
            <RotateCcw size={32} />
            <span>-15s</span>
          </button>
          <button
            type="button"
            onClick={togglePlayPause}
            style={{
              minHeight: 120,
              borderRadius: 'var(--radius-lg)',
              background: 'var(--play)',
              color: '#ffffff',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
            }}
            aria-label={isPlaying ? 'Pausar' : 'Reproduzir'}
          >
            {isPlaying ? <Pause size={54} /> : <Play size={54} />}
          </button>
          <button
            type="button"
            className="btn-secondary"
            style={{ minHeight: 92, flexDirection: 'column' }}
            onClick={() => seekByMs(30000)}
          >
            <RotateCw size={32} />
            <span>+30s</span>
          </button>
        </div>

        <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 12 }}>
          <button type="button" className="btn-secondary" style={{ minHeight: 72 }} onClick={onBookmark}>
            <BookmarkPlus size={22} /> Marcador rápido
          </button>
          <button
            type="button"
            className="btn-secondary"
            style={{ minHeight: 72 }}
            disabled={!nextEp}
            onClick={() => nextEp && playEpisode(nextEp, 0)}
          >
            <SkipForward size={22} /> Seguinte da fila
          </button>
        </div>
      </div>
    </div>
  );
}
