import { useState, type FormEvent } from 'react';
import { X } from 'lucide-react';
import { LYDRA_COUNTRIES } from '../data/curatedData';
import type { RadioStation } from '../types/models';

interface AddRadioModalProps {
  onClose: () => void;
  onAdd: (station: Omit<RadioStation, 'id' | 'isCustom'>) => void;
}

export function AddRadioModal({ onClose, onAdd }: AddRadioModalProps) {
  const [name, setName] = useState('');
  const [streamUrl, setStreamUrl] = useState('');
  const [region, setRegion] = useState('Angola');
  const [category, setCategory] = useState('Notícias');
  const [imageUrl, setImageUrl] = useState('');
  const [error, setError] = useState('');

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    if (!name.trim()) {
      setError('Indique o nome da estação.');
      return;
    }
    if (!/^https?:\/\//i.test(streamUrl.trim())) {
      setError('Indique um URL http:// ou https:// válido.');
      return;
    }
    onAdd({
      name: name.trim(),
      streamUrl: streamUrl.trim(),
      region,
      category: category.trim() || 'Geral',
      imageUrl: imageUrl.trim() || '/icon.svg',
      description: 'Estação personalizada adicionada localmente.',
    });
    onClose();
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div
        className="modal-sheet"
        role="dialog"
        aria-modal="true"
        aria-label="Adicionar estação de rádio"
        onClick={(e) => e.stopPropagation()}
      >
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 14 }}>
          <h2 className="section-title">Adicionar Rádio</h2>
          <button type="button" className="touch-target" onClick={onClose} aria-label="Fechar">
            <X size={20} />
          </button>
        </div>

        <form onSubmit={handleSubmit} style={{ display: 'grid', gap: 12 }}>
          <label style={{ display: 'grid', gap: 4, fontSize: 12, fontWeight: 600 }}>
            Nome da estação
            <input
              className="input-field"
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="Ex: Rádio Luanda"
              data-testid="add_radio_name_input"
            />
          </label>

          <label style={{ display: 'grid', gap: 4, fontSize: 12, fontWeight: 600 }}>
            URL do Stream (MP3 / AAC / M3U8)
            <input
              className="input-field"
              value={streamUrl}
              onChange={(e) => setStreamUrl(e.target.value)}
              placeholder="https://..."
              type="url"
              data-testid="add_radio_url_input"
            />
          </label>

          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 10 }}>
            <label style={{ display: 'grid', gap: 4, fontSize: 12, fontWeight: 600 }}>
              País / Região
              <select
                className="select-field"
                value={region}
                onChange={(e) => setRegion(e.target.value)}
              >
                {LYDRA_COUNTRIES.filter((c) => c !== 'Todos').map((c) => (
                  <option key={c} value={c}>
                    {c}
                  </option>
                ))}
              </select>
            </label>

            <label style={{ display: 'grid', gap: 4, fontSize: 12, fontWeight: 600 }}>
              Categoria
              <input
                className="input-field"
                value={category}
                onChange={(e) => setCategory(e.target.value)}
                placeholder="Notícias, Música..."
              />
            </label>
          </div>

          <label style={{ display: 'grid', gap: 4, fontSize: 12, fontWeight: 600 }}>
            Capa (URL opcional)
            <input
              className="input-field"
              value={imageUrl}
              onChange={(e) => setImageUrl(e.target.value)}
              placeholder="https://..."
            />
          </label>

          {error && (
            <div style={{ color: 'var(--live-red)', fontSize: 12, fontWeight: 600 }}>{error}</div>
          )}

          <button type="submit" className="btn-primary" data-testid="add_radio_submit_btn">
            Guardar estação
          </button>
        </form>
      </div>
    </div>
  );
}

interface RadioFilterModalProps {
  countries: string[];
  categories: string[];
  selectedCountry: string;
  selectedCategory: string;
  onChangeCountry: (country: string) => void;
  onChangeCategory: (category: string) => void;
  onReset: () => void;
  onClose: () => void;
}

export function RadioFilterModal({
  countries,
  categories,
  selectedCountry,
  selectedCategory,
  onChangeCountry,
  onChangeCategory,
  onReset,
  onClose,
}: RadioFilterModalProps) {
  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div
        className="modal-sheet"
        role="dialog"
        aria-modal="true"
        aria-label="Filtrar rádios por país e categoria"
        onClick={(e) => e.stopPropagation()}
      >
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 14 }}>
          <h2 className="section-title">Filtros de Rádio</h2>
          <button type="button" className="touch-target" onClick={onClose} aria-label="Fechar">
            <X size={20} />
          </button>
        </div>

        <div className="section-label" style={{ marginTop: 0 }}>
          País / Região
        </div>
        <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8, marginBottom: 16 }}>
          {countries.map((country) => (
            <button
              key={country}
              type="button"
              className={`chip${selectedCountry === country ? ' selected' : ''}`}
              onClick={() => onChangeCountry(country)}
            >
              {country}
            </button>
          ))}
        </div>

        <div className="section-label">Categoria</div>
        <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8, marginBottom: 20 }}>
          {categories.map((cat) => (
            <button
              key={cat}
              type="button"
              className={`chip${selectedCategory === cat ? ' selected' : ''}`}
              onClick={() => onChangeCategory(cat)}
            >
              {cat}
            </button>
          ))}
        </div>

        <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 10 }}>
          <button type="button" className="btn-secondary" onClick={onReset}>
            Limpar filtros
          </button>
          <button type="button" className="btn-primary" onClick={onClose}>
            Aplicar
          </button>
        </div>
      </div>
    </div>
  );
}
