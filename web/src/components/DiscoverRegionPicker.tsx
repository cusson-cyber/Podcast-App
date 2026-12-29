import { useEffect, useState } from 'react';
import { Check, ChevronDown, Globe, X } from 'lucide-react';
import type { DiscoveryRegion } from '../types/models';
import {
  DISCOVERY_REGION_OPTIONS,
  getRegionLabel,
} from '../services/curatedRegionService';

interface DiscoverRegionPickerProps {
  selectedRegion: DiscoveryRegion;
  onSelectRegion: (region: DiscoveryRegion) => void;
  compact?: boolean;
}

export function DiscoverRegionPicker({
  selectedRegion,
  onSelectRegion,
  compact = false,
}: DiscoverRegionPickerProps) {
  const [open, setOpen] = useState(false);

  useEffect(() => {
    if (!open) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setOpen(false);
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open]);

  const currentLabel = getRegionLabel(selectedRegion);
  const pillButton = (
    <button
      type="button"
      className={`discover-region-pill${compact ? ' compact' : ''}`}
      onClick={() => setOpen(true)}
      aria-haspopup="dialog"
      aria-expanded={open}
      aria-label={`Região: ${currentLabel}`}
      data-testid="discover_region_picker_btn"
    >
      <Globe size={15} className="discover-region-globe" aria-hidden="true" />
      <span className="discover-region-text">Região:</span>
      <strong className="discover-region-value">{currentLabel}</strong>
      <ChevronDown size={14} aria-hidden="true" />
    </button>
  );

  return (
    <>
      {compact ? pillButton : <div className="discover-region-bar">{pillButton}</div>}

      {open && (
        <div
          className="discover-region-backdrop"
          onClick={() => setOpen(false)}
          role="presentation"
        >
          <div
            className="discover-region-sheet"
            role="dialog"
            aria-modal="true"
            aria-labelledby="discover-region-sheet-title"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="discover-region-sheet-handle" aria-hidden="true" />
            <div className="discover-region-sheet-header">
              <div>
                <h2 id="discover-region-sheet-title" className="discover-region-sheet-title">
                  Região
                </h2>
                <p className="discover-region-sheet-subtitle">
                  Filtra os podcasts curados da aba Descobrir
                </p>
              </div>
              <button
                type="button"
                className="touch-target"
                onClick={() => setOpen(false)}
                aria-label="Fechar seletor de região"
                data-testid="discover_region_close_btn"
              >
                <X size={20} />
              </button>
            </div>

            <div className="discover-region-options" role="listbox" aria-label="Opções de região">
              {DISCOVERY_REGION_OPTIONS.map((opt) => {
                const isSelected = opt.code === selectedRegion;
                return (
                  <button
                    key={opt.code}
                    type="button"
                    role="option"
                    aria-selected={isSelected}
                    className={`discover-region-option${isSelected ? ' selected' : ''}`}
                    onClick={() => {
                      onSelectRegion(opt.code);
                      setOpen(false);
                    }}
                    data-testid={`discover_region_option_${opt.code}`}
                  >
                    <span className="discover-region-option-code">
                      {opt.code === 'ALL' ? 'GLOBAL' : opt.code}
                    </span>
                    <span className="discover-region-option-label">{opt.label}</span>
                    {isSelected && <Check size={18} className="discover-region-check" aria-hidden="true" />}
                  </button>
                );
              })}
            </div>
          </div>
        </div>
      )}
    </>
  );
}
