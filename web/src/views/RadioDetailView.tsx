import { useEffect, useState } from 'react';
import { ArrowLeft, Bookmark, BookmarkCheck, ExternalLink, Pause, Play } from 'lucide-react';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';

interface RadioDetailViewProps {
  radioId: string;
  onBack: () => void;
}

export function RadioDetailView({ radioId, onBack }: RadioDetailViewProps) {
  const { allRadios, state, toggleFavoriteRadio } = useAppState();
  const { currentItem, isPlaying, playRadio, togglePlayPause, getSignalLevel } = useAudioEngine();
  const [meterPct, setMeterPct] = useState(0);

  const station = allRadios.find((r) => r.id === radioId);
  const isCurrent = currentItem?.kind === 'radio' && currentItem.station.id === radioId;
  const activePlaying = isCurrent && isPlaying;
  const isFav = station ? state.favoriteRadioIds.includes(station.id) : false;

  useEffect(() => {
    if (!activePlaying) {
      setMeterPct(0);
      return undefined;
    }
    const id = window.setInterval(() => {
      const level = getSignalLevel();
      setMeterPct(level >= 0 ? Math.max(16, Math.round(level * 100)) : 72);
    }, 180);
    return () => window.clearInterval(id);
  }, [activePlaying, getSignalLevel]);

  if (!station) {
    return (
      <div className="card">
        <p>Estação não encontrada.</p>
        <button type="button" className="btn-secondary" onClick={onBack}>Voltar</button>
      </div>
    );
  }

  return (
    <div>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 14 }}>
        <button type="button" className="icon-btn-uniform" onClick={onBack} aria-label="Voltar">
          <ArrowLeft size={20} />
        </button>
        <button
          type="button"
          className={`icon-btn-uniform${isFav ? ' active' : ''}`}
          onClick={() => toggleFavoriteRadio(station.id)}
          aria-label="Alternar favorita"
        >
          {isFav ? <BookmarkCheck size={20} /> : <Bookmark size={20} />}
        </button>
      </div>

      <div className="card" style={{ display: 'grid', gap: 16, textAlign: 'center', justifyItems: 'center', marginBottom: 16 }}>
        <img
          src={station.imageUrl || '/icon.svg'}
          alt={station.name}
          style={{ width: 170, height: 170, borderRadius: 20, objectFit: 'cover', border: '1px solid var(--outline)' }}
          onError={(e) => {
            e.currentTarget.src = '/icon.svg';
          }}
        />
        <div>
          <div style={{ display: 'inline-flex', alignItems: 'center', gap: 6, fontSize: 11, fontWeight: 800, color: 'var(--live-red)', letterSpacing: '0.08em' }}>
            <span className="live-dot" aria-hidden="true" /> EM DIRETO
          </div>
          <h1 style={{ margin: '4px 0', fontSize: 24, fontWeight: 900 }}>{station.name}</h1>
          <div style={{ fontSize: 13, color: 'var(--text-secondary)' }}>
            {station.region} · {station.category}
          </div>
        </div>

        {/* Linear Web Audio Signal Meter */}
        <div style={{ width: '100%', maxWidth: 420 }}>
          <div className="signal-bar" style={{ height: 6 }}>
            <div className="signal-bar-fill" style={{ width: `${activePlaying ? meterPct : 10}%` }} />
          </div>
        </div>

        <button
          type="button"
          className="btn-primary"
          style={{ minWidth: 200, background: 'var(--live-red)' }}
          onClick={() => (isCurrent ? togglePlayPause() : playRadio(station))}
        >
          {activePlaying ? <><Pause size={20} /> Pausar emissão</> : <><Play size={20} /> Ouvir em direto</>}
        </button>
      </div>

      <section className="card" style={{ marginBottom: 14, display: 'grid', gap: 8 }}>
        <h2 className="section-title">Sobre a Estação</h2>
        <p style={{ margin: 0, fontSize: 14, color: 'var(--text-secondary)', lineHeight: 1.5 }}>
          {station.description || 'Transmissão contínua em tempo real.'}
        </p>
        {station.websiteUrl && (
          <a href={station.websiteUrl} target="_blank" rel="noopener noreferrer" style={{ display: 'inline-flex', alignItems: 'center', gap: 6, fontSize: 13, fontWeight: 700 }}>
            <ExternalLink size={15} /> Visitar site oficial
          </a>
        )}
      </section>

      {station.programs && station.programs.length > 0 && (
        <section className="card" style={{ display: 'grid', gap: 10 }}>
          <h2 className="section-title">Programação</h2>
          {station.programs.map((prog, idx) => (
            <div key={idx} style={{ borderTop: idx === 0 ? 'none' : '1px solid var(--outline)', paddingTop: idx === 0 ? 0 : 10 }}>
              <div style={{ fontSize: 14, fontWeight: 700 }}>{prog.title}</div>
              <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
                <span className="tabular" style={{ color: 'var(--primary)', fontWeight: 700 }}>{prog.time}</span> · {prog.host}
              </div>
            </div>
          ))}
        </section>
      )}
    </div>
  );
}
