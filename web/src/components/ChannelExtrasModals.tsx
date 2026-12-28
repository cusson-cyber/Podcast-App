import { useState } from 'react';
import { RotateCcw, SlidersHorizontal, X } from 'lucide-react';
import { LYDRA_CATEGORIES } from '../data/curatedData';
import type { ChannelPlaybackProfile } from '../types/models';

export function ChannelPlaybackProfileModal({
  channelTitle,
  profile,
  defaultSpeed,
  defaultIntroMs,
  defaultOutroMs,
  onSave,
  onReset,
  onClose,
}: {
  channelTitle: string;
  profile?: ChannelPlaybackProfile;
  defaultSpeed: number;
  defaultIntroMs: number;
  defaultOutroMs: number;
  onSave: (next: ChannelPlaybackProfile) => void;
  onReset: () => void;
  onClose: () => void;
}) {
  const [speed, setSpeed] = useState(profile?.speed ?? defaultSpeed);
  const [introSec, setIntroSec] = useState(Math.round((profile?.skipIntroMs ?? defaultIntroMs) / 1000));
  const [outroSec, setOutroSec] = useState(Math.round((profile?.skipOutroMs ?? defaultOutroMs) / 1000));

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal-sheet" role="dialog" aria-modal="true" aria-label="Perfil de reprodução do canal" onClick={(e) => e.stopPropagation()}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 12 }}>
          <h2 className="section-title" style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
            <SlidersHorizontal size={18} color="var(--primary)" /> Perfil do Canal
          </h2>
          <button type="button" className="touch-target" onClick={onClose} aria-label="Fechar">
            <X size={20} />
          </button>
        </div>

        <p style={{ margin: '0 0 12px', fontSize: 12.5, color: 'var(--text-secondary)' }}>
          Substitui as definições globais apenas para <strong>{channelTitle}</strong>.
        </p>

        <div style={{ display: 'grid', gap: 12 }}>
          <label style={{ display: 'grid', gap: 4, fontSize: 13, fontWeight: 700 }}>
            <div style={{ display: 'flex', justifyContent: 'space-between' }}>
              <span>Velocidade</span>
              <span className="tabular" style={{ color: 'var(--primary)' }}>{speed.toFixed(2).replace(/\.00$/, '')}×</span>
            </div>
            <input
              type="range"
              min={0.8}
              max={2.5}
              step={0.05}
              value={speed}
              onChange={(e) => setSpeed(Number(e.target.value))}
              style={{ accentColor: 'var(--primary)' }}
            />
          </label>

          <label style={{ display: 'grid', gap: 4, fontSize: 13, fontWeight: 700 }}>
            <div style={{ display: 'flex', justifyContent: 'space-between' }}>
              <span>Saltar introdução</span>
              <span className="tabular">{introSec}s</span>
            </div>
            <input
              type="range"
              min={0}
              max={120}
              step={5}
              value={introSec}
              onChange={(e) => setIntroSec(Number(e.target.value))}
              style={{ accentColor: 'var(--primary)' }}
            />
          </label>

          <label style={{ display: 'grid', gap: 4, fontSize: 13, fontWeight: 700 }}>
            <div style={{ display: 'flex', justifyContent: 'space-between' }}>
              <span>Saltar final</span>
              <span className="tabular">{outroSec}s</span>
            </div>
            <input
              type="range"
              min={0}
              max={120}
              step={5}
              value={outroSec}
              onChange={(e) => setOutroSec(Number(e.target.value))}
              style={{ accentColor: 'var(--primary)' }}
            />
          </label>
        </div>

        <div style={{ display: 'flex', gap: 8, marginTop: 16 }}>
          <button
            type="button"
            className="btn-secondary"
            onClick={() => {
              onReset();
              onClose();
            }}
          >
            <RotateCcw size={15} /> Repor padrão
          </button>
          <button
            type="button"
            className="btn-primary"
            style={{ flex: 1 }}
            onClick={() => {
              onSave({
                speed,
                skipIntroMs: introSec * 1000,
                skipOutroMs: outroSec * 1000,
              });
              onClose();
            }}
          >
            Guardar perfil
          </button>
        </div>
      </div>
    </div>
  );
}

export function CategoryPickerModal({
  selectedCategory,
  onSelect,
  onClose,
}: {
  selectedCategory: string;
  onSelect: (category: string) => void;
  onClose: () => void;
}) {
  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal-sheet" role="dialog" aria-modal="true" aria-label="Alterar categoria" onClick={(e) => e.stopPropagation()}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 12 }}>
          <h2 className="section-title">Categoria do Podcast</h2>
          <button type="button" className="touch-target" onClick={onClose} aria-label="Fechar">
            <X size={20} />
          </button>
        </div>
        <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8 }}>
          {LYDRA_CATEGORIES.filter((c) => c !== 'Todos').map((cat) => (
            <button
              key={cat}
              type="button"
              className={`chip${selectedCategory === cat ? ' selected' : ''}`}
              onClick={() => {
                onSelect(cat);
                onClose();
              }}
            >
              {cat}
            </button>
          ))}
        </div>
      </div>
    </div>
  );
}
