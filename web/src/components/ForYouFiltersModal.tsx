import { useState } from 'react';
import { EyeOff, X } from 'lucide-react';
import { LYDRA_CATEGORIES, LYDRA_COUNTRIES } from '../data/curatedData';
import type { ForYouDurationFilter } from '../types/models';

interface ForYouFiltersModalProps {
  country: string;
  category: string;
  language: string;
  duration: ForYouDurationFilter;
  isUsingExternal: boolean;
  onApply: (
    country: string,
    category: string,
    language: string,
    duration: ForYouDurationFilter
  ) => void;
  onForceExternalSearch: () => void;
  mutedCount?: number;
  onOpenMutedShows?: () => void;
  onClose: () => void;
}

const DURATIONS: Array<{ id: ForYouDurationFilter; label: string }> = [
  { id: 'all', label: 'Qualquer' },
  { id: 'short', label: 'Até 15m' },
  { id: 'medium', label: '15–45m' },
  { id: 'long', label: '45m+' },
];

const LANGUAGES = ['Todas', 'PT', 'EN', 'FR'];

export function ForYouFiltersModal({
  country,
  category,
  language,
  duration,
  isUsingExternal,
  onApply,
  onForceExternalSearch,
  mutedCount = 0,
  onOpenMutedShows,
  onClose,
}: ForYouFiltersModalProps) {
  const [draftCountry, setDraftCountry] = useState(country);
  const [draftCategory, setDraftCategory] = useState(category);
  const [draftLang, setDraftLang] = useState(language || 'Todas');
  const [draftDuration, setDraftDuration] = useState<ForYouDurationFilter>(duration);

  const handleReset = () => {
    setDraftCountry('Todos');
    setDraftCategory('Todos');
    setDraftLang('Todas');
    setDraftDuration('all');
  };

  return (
    <div
      className="modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-label="Filtros Para Você"
      onClick={onClose}
    >
      <div className="modal-sheet" onClick={(e) => e.stopPropagation()} style={{ maxHeight: '85dvh', overflowY: 'auto' }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 14 }}>
          <h2 style={{ margin: 0, fontSize: 18, fontWeight: 900 }}>Filtros e Catálogo Externo</h2>
          <button type="button" className="icon-btn-uniform" onClick={onClose} aria-label="Fechar filtros">
            <X size={20} />
          </button>
        </div>

        <div style={{ display: 'grid', gap: 14 }}>
          <div>
            <div className="section-label">Duração</div>
            <div className="chip-row">
              {DURATIONS.map((d) => (
                <button
                  key={d.id}
                  type="button"
                  className={`chip${draftDuration === d.id ? ' selected' : ''}`}
                  onClick={() => setDraftDuration(d.id)}
                  data-testid={`foryou_duration_${d.id}`}
                >
                  {d.label}
                </button>
              ))}
            </div>
          </div>

          <div>
            <div className="section-label">Idioma</div>
            <div className="chip-row">
              {LANGUAGES.map((lang) => (
                <button
                  key={lang}
                  type="button"
                  className={`chip${draftLang === lang ? ' selected' : ''}`}
                  onClick={() => setDraftLang(lang)}
                  data-testid={`foryou_lang_${lang}`}
                >
                  {lang}
                </button>
              ))}
            </div>
          </div>

          <div>
            <div className="section-label">País / Região</div>
            <div className="chip-row">
              {LYDRA_COUNTRIES.map((c) => (
                <button
                  key={c}
                  type="button"
                  className={`chip${draftCountry === c ? ' selected' : ''}`}
                  onClick={() => setDraftCountry(c)}
                  data-testid={`foryou_country_${c}`}
                >
                  {c}
                </button>
              ))}
            </div>
          </div>

          <div>
            <div className="section-label">Categoria</div>
            <div className="chip-row" style={{ flexWrap: 'wrap' }}>
              {LYDRA_CATEGORIES.map((cat) => (
                <button
                  key={cat}
                  type="button"
                  className={`chip${draftCategory === cat ? ' selected' : ''}`}
                  onClick={() => setDraftCategory(cat)}
                  data-testid={`foryou_cat_${cat}`}
                >
                  {cat}
                </button>
              ))}
            </div>
          </div>

          <button
            type="button"
            className={`chip${isUsingExternal ? ' selected' : ''}`}
            style={{
              width: '100%',
              justifyContent: 'flex-start',
              textAlign: 'left',
              padding: '12px 14px',
              borderRadius: 16,
              height: 'auto',
              minHeight: 56,
              flexDirection: 'column',
              alignItems: 'flex-start',
              gap: 2,
            }}
            onClick={() => {
              onApply(draftCountry, draftCategory, draftLang, draftDuration);
              onForceExternalSearch();
              onClose();
            }}
            data-testid="foryou_force_external_btn"
          >
            <span style={{ fontSize: 13.5, fontWeight: 800 }}>
              Forçar busca fora do LydraCast
            </span>
            <span style={{ fontSize: 11, fontWeight: 500, color: 'var(--text-secondary)', whiteSpace: 'normal', lineHeight: 1.35 }}>
              Pesquisar episódios nos diretórios globais Apple Podcasts para estes filtros.
            </span>
          </button>

          {onOpenMutedShows && (
            <button
              type="button"
              className="btn-secondary"
              style={{
                width: '100%',
                minHeight: 48,
                justifyContent: 'space-between',
                padding: '0 14px',
                borderRadius: 14,
              }}
              onClick={() => {
                onClose();
                onOpenMutedShows();
              }}
              data-testid="foryou_muted_shows_btn"
            >
              <span style={{ display: 'inline-flex', alignItems: 'center', gap: 10 }}>
                <EyeOff size={18} color="var(--text-secondary)" aria-hidden="true" />
                <span>{mutedCount > 0 ? `Canais ocultos (${mutedCount})` : 'Canais ocultos'}</span>
              </span>
              <span style={{ fontSize: 12, color: 'var(--primary)', fontWeight: 700 }}>Gerir</span>
            </button>
          )}
        </div>

        <div style={{ display: 'flex', gap: 10, marginTop: 18 }}>
          <button type="button" className="btn-secondary" style={{ flex: 1 }} onClick={handleReset}>
            Limpar
          </button>
          <button
            type="button"
            className="btn-primary"
            style={{ flex: 2 }}
            onClick={() => {
              onApply(draftCountry, draftCategory, draftLang, draftDuration);
              onClose();
            }}
            data-testid="foryou_apply_filters_btn"
          >
            Aplicar Filtros
          </button>
        </div>
      </div>
    </div>
  );
}
