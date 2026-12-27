import { useMemo, useState } from 'react';
import { ListPlus, Play, Settings } from 'lucide-react';
import { LYDRA_CATEGORIES, LYDRA_COUNTRIES } from '../data/curatedData';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import type { PodcastEpisode } from '../types/models';

interface ForYouViewProps {
  onOpenEpisode: (episode: PodcastEpisode) => void;
  onOpenSettings: () => void;
}

export function ForYouView({ onOpenEpisode, onOpenSettings }: ForYouViewProps) {
  const { state, setForYouFilter, toggleQueue, getEffectiveCategory } = useAppState();
  const { playEpisode } = useAudioEngine();
  const [visibleCount, setVisibleCount] = useState(10);

  const filtered = useMemo(() => {
    return state.episodes.filter((ep) => {
      const effectiveCat = getEffectiveCategory(ep.channelId, ep.topic);
      const matchCountry =
        state.forYouCountry === 'Todos' ||
        ep.country.toLowerCase() === state.forYouCountry.toLowerCase();
      const matchCat =
        state.forYouCategory === 'Todos' ||
        effectiveCat.toLowerCase() === state.forYouCategory.toLowerCase();
      const matchLang =
        !state.forYouLanguage ||
        state.forYouLanguage === 'Todas' ||
        ep.language.toUpperCase() === state.forYouLanguage.toUpperCase();
      return matchCountry && matchCat && matchLang;
    });
  }, [getEffectiveCategory, state.episodes, state.forYouCategory, state.forYouCountry, state.forYouLanguage]);

  const languages = ['Todas', 'PT', 'EN', 'FR'];
  const items = filtered.slice(0, visibleCount);

  return (
    <div>
      <header className="page-header">
        <div>
          <h1 className="page-title">Para Você</h1>
          <p className="page-subtitle">
            {filtered.length} episódio{filtered.length === 1 ? '' : 's'} filtrados sem repetições
          </p>
        </div>
        <button
          type="button"
          className="icon-btn-uniform"
          onClick={onOpenSettings}
          aria-label="Definições"
        >
          <Settings size={20} />
        </button>
      </header>

      {/* Independent Country Filter */}
      <div className="section-label" style={{ marginTop: 4 }}>
        País / Região
      </div>
      <div className="chip-row" style={{ marginBottom: 10 }}>
        {LYDRA_COUNTRIES.map((country) => (
          <button
            key={country}
            type="button"
            className={`chip${state.forYouCountry === country ? ' selected' : ''}`}
            onClick={() => {
              setForYouFilter(country, state.forYouCategory, state.forYouLanguage);
              setVisibleCount(10);
            }}
            data-testid={`foryou_country_${country}`}
          >
            {country}
          </button>
        ))}
      </div>

      {/* Independent Language Filter */}
      <div className="section-label" style={{ marginTop: 8 }}>
        Idioma
      </div>
      <div className="chip-row" style={{ marginBottom: 10 }}>
        {languages.map((lang) => (
          <button
            key={lang}
            type="button"
            className={`chip${(state.forYouLanguage || 'Todas') === lang ? ' selected' : ''}`}
            onClick={() => {
              setForYouFilter(state.forYouCountry, state.forYouCategory, lang);
              setVisibleCount(10);
            }}
            data-testid={`foryou_lang_${lang}`}
          >
            {lang}
          </button>
        ))}
      </div>

      {/* Independent Category Filter */}
      <div className="section-label" style={{ marginTop: 8 }}>
        Categoria
      </div>
      <div className="chip-row" style={{ marginBottom: 16 }}>
        {LYDRA_CATEGORIES.map((category) => (
          <button
            key={category}
            type="button"
            className={`chip${state.forYouCategory === category ? ' selected' : ''}`}
            onClick={() => {
              setForYouFilter(state.forYouCountry, category, state.forYouLanguage);
              setVisibleCount(10);
            }}
            data-testid={`foryou_cat_${category}`}
          >
            {category}
          </button>
        ))}
      </div>

      {items.length === 0 ? (
        <div className="card" style={{ textAlign: 'center', padding: 28 }}>
          <p style={{ margin: '0 0 12px', color: 'var(--text-secondary)', fontSize: 14 }}>
            Nenhum episódio corresponde à combinação {state.forYouCountry} + {state.forYouLanguage || 'Todas'} + {state.forYouCategory}.
          </p>
          <button
            type="button"
            className="btn-secondary"
            onClick={() => setForYouFilter('Todos', 'Todos', 'Todas')}
          >
            Limpar filtros
          </button>
        </div>
      ) : (
        <div style={{ display: 'grid', gap: 12 }}>
          {items.map((ep) => {
            const inQueue = state.queue.includes(ep.id);
            const effectiveCat = getEffectiveCategory(ep.channelId, ep.topic);
            return (
              <article
                key={ep.id}
                className="card card-interactive"
                style={{ cursor: 'pointer', display: 'grid', gap: 10 }}
                onClick={() => onOpenEpisode(ep)}
                data-testid={`foryou_card_${ep.id}`}
              >
                <div style={{ display: 'flex', gap: 12, alignItems: 'flex-start' }}>
                  <img
                    src={ep.creatorAvatar || '/icon.svg'}
                    alt={ep.title}
                    style={{
                      width: 68,
                      height: 68,
                      borderRadius: 12,
                      objectFit: 'cover',
                      flexShrink: 0,
                      background: 'var(--surface-elevated)',
                    }}
                    onError={(e) => {
                      e.currentTarget.src = '/icon.svg';
                    }}
                  />
                  <div style={{ flex: 1, minWidth: 0 }}>
                    <div style={{ fontSize: 11, fontWeight: 700, color: 'var(--primary)' }} className="truncate-1">
                      {effectiveCat} · {ep.country} · {ep.language}
                    </div>
                    <h3 style={{ margin: '3px 0', fontSize: 16, fontWeight: 800, lineHeight: 1.25 }}>
                      {ep.title}
                    </h3>
                    <div style={{ fontSize: 12, color: 'var(--text-secondary)' }} className="truncate-1">
                      {ep.creatorName} · {ep.fullDuration}
                    </div>
                  </div>
                </div>

                <p style={{ margin: 0, fontSize: 13, color: 'var(--text-secondary)', lineHeight: 1.45 }} className="truncate-2">
                  {ep.description}
                </p>

                <div style={{ display: 'flex', gap: 8 }}>
                  <button
                    type="button"
                    className="btn-primary"
                    style={{ flex: 1 }}
                    onClick={(e) => {
                      e.stopPropagation();
                      playEpisode(ep, state.episodeProgress[ep.id] ?? 0);
                    }}
                  >
                    <Play size={16} /> Ouvir
                  </button>
                  <button
                    type="button"
                    className="btn-secondary"
                    style={{
                      borderColor: inQueue ? 'var(--primary)' : undefined,
                      color: inQueue ? 'var(--primary)' : undefined,
                    }}
                    onClick={(e) => {
                      e.stopPropagation();
                      toggleQueue(ep.id);
                    }}
                  >
                    <ListPlus size={16} /> {inQueue ? 'Na fila' : '+ Fila'}
                  </button>
                </div>
              </article>
            );
          })}

          {filtered.length > visibleCount && (
            <button
              type="button"
              className="btn-secondary"
              onClick={() => setVisibleCount((c) => c + 10)}
            >
              Carregar mais episódios
            </button>
          )}
        </div>
      )}
    </div>
  );
}
