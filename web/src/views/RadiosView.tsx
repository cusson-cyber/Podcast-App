import { useMemo, useState } from 'react';
import {
  ArrowLeft,
  Bookmark,
  BookmarkCheck,
  Heart,
  LayoutGrid,
  List,
  Pause,
  Play,
  Plus,
  SlidersHorizontal,
} from 'lucide-react';
import { FeaturedRadiosCarousel, RadioNowPlayingHero } from '../components/RadioHubWidgets';
import { AddRadioModal, RadioFilterModal } from '../components/RadioModals';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import type { RadioStation } from '../types/models';

export function RadiosView({
  onOpenRadioDetail,
  onBack,
}: {
  onOpenRadioDetail?: (radioId: string) => void;
  onBack?: () => void;
} = {}) {
  const { allRadios, state, toggleFavoriteRadio, addCustomRadio } = useAppState();
  const { currentItem, isPlaying, isBuffering, playRadio, togglePlayPause } = useAudioEngine();

  const [segment, setSegment] = useState<'mine' | 'explore'>('explore');
  const [viewMode, setViewMode] = useState<'grid' | 'list'>('grid');
  const [countryFilter, setCountryFilter] = useState('Todos');
  const [categoryFilter, setCategoryFilter] = useState('Todos');
  const [showAddModal, setShowAddModal] = useState(false);
  const [showFilterModal, setShowFilterModal] = useState(false);

  const activeRadio: RadioStation | undefined =
    currentItem?.kind === 'radio'
      ? currentItem.station
      : allRadios.find((r) => r.id === state.favoriteRadioIds[0]) ?? allRadios[0];

  const isCurrentStation = (stationId: string) =>
    currentItem?.kind === 'radio' && currentItem.station.id === stationId;

  const isRadioPlaying = (stationId: string) => isCurrentStation(stationId) && isPlaying;
  const heroPlaying = activeRadio ? isRadioPlaying(activeRadio.id) : false;
  const heroBuffering = activeRadio ? isCurrentStation(activeRadio.id) && isBuffering : false;

  const countries = useMemo(
    () => ['Todos', ...Array.from(new Set(allRadios.map((r) => r.region)))],
    [allRadios]
  );

  const categories = useMemo(
    () => ['Todos', ...Array.from(new Set(allRadios.map((r) => r.category)))],
    [allRadios]
  );

  const filteredRadios = useMemo(() => {
    const base =
      segment === 'mine'
        ? allRadios.filter((r) => state.favoriteRadioIds.includes(r.id) || r.isCustom)
        : allRadios;
    return base.filter((r) => {
      const okCountry = countryFilter === 'Todos' || r.region === countryFilter;
      const okCat = categoryFilter === 'Todos' || r.category === categoryFilter;
      return okCountry && okCat;
    });
  }, [allRadios, categoryFilter, countryFilter, segment, state.favoriteRadioIds]);

  const handleToggleStation = (station: RadioStation) => {
    if (isCurrentStation(station.id)) togglePlayPause();
    else playRadio(station);
  };

  const hasActiveFilter = countryFilter !== 'Todos' || categoryFilter !== 'Todos';

  return (
    <div>
      {/* Android RadiosTopBar replica */}
      <header className="page-header" style={{ marginBottom: 10 }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
          {onBack && (
            <button type="button" className="icon-btn-uniform" onClick={onBack} aria-label="Voltar">
              <ArrowLeft size={20} />
            </button>
          )}
          <div>
            <h1 className="page-title" style={{ display: 'flex', alignItems: 'center', gap: 7, fontSize: 24 }}>
              <span>Rádios</span>
              <span
                className="live-dot"
                aria-hidden="true"
                style={{
                  width: 7,
                  height: 7,
                  background: heroPlaying ? 'var(--primary)' : 'color-mix(in srgb, var(--primary) 45%, transparent)',
                }}
              />
            </h1>
            <p className="page-subtitle" style={{ fontSize: 11 }}>
              <span>{allRadios.length} estações globais</span>
            </p>
          </div>
        </div>

        <div style={{ display: 'flex', alignItems: 'center' }}>
          <button
            type="button"
            className="android-icon-btn"
            onClick={() => setShowAddModal(true)}
            aria-label="Adicionar estação de rádio"
            data-testid="radios_add_btn"
          >
            <span className="android-icon-btn-box circular">
              <Plus size={19} />
            </span>
          </button>
          <button
            type="button"
            className={`android-icon-btn${hasActiveFilter ? ' active' : ''}`}
            onClick={() => setShowFilterModal(true)}
            aria-label="Filtrar por país e categoria"
            data-testid="radios_filter_btn"
          >
            <span className="android-icon-btn-box">
              <SlidersHorizontal size={18} />
              {hasActiveFilter && <span className="android-icon-dot" />}
            </span>
          </button>
          <button
            type="button"
            className={`android-icon-btn${segment === 'mine' ? ' active' : ''}`}
            onClick={() => setSegment((s) => (s === 'mine' ? 'explore' : 'mine'))}
            aria-label="Atalho de favoritas"
            data-testid="radios_fav_btn"
          >
            <span className="android-icon-btn-box">
              <Heart size={18} fill={segment === 'mine' ? 'currentColor' : 'none'} />
              {(segment === 'mine' || state.favoriteRadioIds.length > 0) && (
                <span className="android-icon-dot" />
              )}
            </span>
          </button>
          <button
            type="button"
            className="android-icon-btn"
            onClick={() => setViewMode((m) => (m === 'grid' ? 'list' : 'grid'))}
            aria-label={viewMode === 'grid' ? 'Mudar para vista de lista' : 'Mudar para vista de grelha'}
            data-testid="radios_view_toggle_btn"
          >
            <span className="android-icon-btn-box">
              {viewMode === 'grid' ? <List size={19} /> : <LayoutGrid size={19} />}
            </span>
          </button>
        </div>
      </header>

      {activeRadio && (
        <RadioNowPlayingHero
          radio={activeRadio}
          isPlaying={heroPlaying}
          isBuffering={heroBuffering}
          isFavorite={state.favoriteRadioIds.includes(activeRadio.id)}
          onToggleFavorite={() => toggleFavoriteRadio(activeRadio.id)}
          onTogglePlay={() => handleToggleStation(activeRadio)}
          onOpenDetails={onOpenRadioDetail ? () => onOpenRadioDetail(activeRadio.id) : undefined}
        />
      )}

      <FeaturedRadiosCarousel
        radios={allRadios}
        isCurrentStation={isCurrentStation}
        isPlaying={isPlaying}
        onToggleStation={handleToggleStation}
        onOpenDetails={onOpenRadioDetail}
      />

      {/* Segmented Control */}
      <div className="segmented" role="tablist" aria-label="Secções de rádio">
        <button
          type="button"
          role="tab"
          aria-selected={segment === 'mine'}
          className={segment === 'mine' ? 'active' : ''}
          onClick={() => setSegment('mine')}
          data-testid="radios_tab_mine"
        >
          As Minhas ({state.favoriteRadioIds.length})
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={segment === 'explore'}
          className={segment === 'explore' ? 'active' : ''}
          onClick={() => setSegment('explore')}
          data-testid="radios_tab_explore"
        >
          Explorar
        </button>
      </div>

      {/* Stations Grid / List */}
      {filteredRadios.length === 0 ? (
        <div className="card" style={{ textAlign: 'center', padding: 28 }}>
          <p style={{ margin: 0, color: 'var(--text-secondary)', fontSize: 13 }}>
            Nenhuma estação encontrada para os filtros selecionados.
          </p>
        </div>
      ) : viewMode === 'grid' ? (
        <div className="radio-grid">
          {filteredRadios.map((station) => {
            const playing = isRadioPlaying(station.id);
            const fav = state.favoriteRadioIds.includes(station.id);
            return (
              <article
                key={station.id}
                className="radio-card"
                style={{
                  borderColor: playing ? 'var(--primary)' : undefined,
                  cursor: onOpenRadioDetail ? 'pointer' : 'default',
                }}
                onClick={() => onOpenRadioDetail?.(station.id)}
                data-testid={`radio_card_${station.id}`}
              >
                <img
                  src={station.imageUrl || '/lydracast-icon.jpg'}
                  alt={station.name}
                  className="radio-card-art"
                  onError={(e) => {
                    e.currentTarget.src = '/lydracast-icon.jpg';
                  }}
                />
                <div style={{ fontSize: 13, fontWeight: 700 }} className="truncate-1">
                  {station.name}
                </div>
                <div style={{ fontSize: 11, color: 'var(--text-secondary)' }} className="truncate-1">
                  {station.region} · {station.category}
                </div>
                <div
                  style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}
                  onClick={(e) => e.stopPropagation()}
                >
                  <button
                    type="button"
                    className="touch-target"
                    onClick={() => handleToggleStation(station)}
                    aria-label={playing ? `Pausar ${station.name}` : `Ouvir ${station.name}`}
                  >
                    <span
                      style={{
                        width: 34,
                        height: 34,
                        borderRadius: 'var(--radius-full)',
                        background: playing ? 'var(--primary)' : 'var(--bg)',
                        border: `0.5px solid ${playing ? 'var(--primary)' : 'var(--outline-hairline)'}`,
                        color: playing ? '#ffffff' : 'var(--text-primary)',
                        display: 'inline-flex',
                        alignItems: 'center',
                        justifyContent: 'center',
                      }}
                    >
                      {playing ? <Pause size={16} /> : <Play size={16} />}
                    </span>
                  </button>
                  <button
                    type="button"
                    className="touch-target"
                    onClick={() => toggleFavoriteRadio(station.id)}
                    aria-label="Alternar favorita"
                    style={{ color: fav ? 'var(--primary)' : 'var(--text-secondary)' }}
                  >
                    {fav ? <BookmarkCheck size={18} /> : <Bookmark size={18} />}
                  </button>
                </div>
              </article>
            );
          })}
        </div>
      ) : (
        <div className="radio-list">
          {filteredRadios.map((station) => {
            const playing = isRadioPlaying(station.id);
            const fav = state.favoriteRadioIds.includes(station.id);
            return (
              <article
                key={station.id}
                className="radio-list-row"
                style={{
                  borderColor: playing ? 'var(--primary)' : undefined,
                  cursor: onOpenRadioDetail ? 'pointer' : 'default',
                }}
                onClick={() => onOpenRadioDetail?.(station.id)}
                data-testid={`radio_row_${station.id}`}
              >
                <img
                  src={station.imageUrl || '/lydracast-icon.jpg'}
                  alt={station.name}
                  className="radio-list-art"
                  onError={(e) => {
                    e.currentTarget.src = '/lydracast-icon.jpg';
                  }}
                />
                <div style={{ flex: 1, minWidth: 0 }}>
                  <div style={{ fontSize: 14, fontWeight: 700 }} className="truncate-1">
                    {station.name}
                  </div>
                  <div style={{ fontSize: 12, color: 'var(--text-secondary)' }} className="truncate-1">
                    {station.region} · {station.category}
                  </div>
                </div>
                <button
                  type="button"
                  className="touch-target"
                  onClick={(e) => {
                    e.stopPropagation();
                    toggleFavoriteRadio(station.id);
                  }}
                  aria-label="Alternar favorita"
                  style={{ color: fav ? 'var(--primary)' : 'var(--text-secondary)' }}
                >
                  {fav ? <BookmarkCheck size={18} /> : <Bookmark size={18} />}
                </button>
                <button
                  type="button"
                  className="touch-target"
                  onClick={(e) => {
                    e.stopPropagation();
                    handleToggleStation(station);
                  }}
                  aria-label={playing ? `Pausar ${station.name}` : `Ouvir ${station.name}`}
                  style={{ color: playing ? 'var(--primary)' : 'var(--text-primary)' }}
                >
                  {playing ? <Pause size={20} /> : <Play size={20} />}
                </button>
              </article>
            );
          })}
        </div>
      )}

      {showAddModal && (
        <AddRadioModal onClose={() => setShowAddModal(false)} onAdd={addCustomRadio} />
      )}
      {showFilterModal && (
        <RadioFilterModal
          countries={countries}
          categories={categories}
          selectedCountry={countryFilter}
          selectedCategory={categoryFilter}
          onChangeCountry={setCountryFilter}
          onChangeCategory={setCategoryFilter}
          onReset={() => {
            setCountryFilter('Todos');
            setCategoryFilter('Todos');
          }}
          onClose={() => setShowFilterModal(false)}
        />
      )}
    </div>
  );
}
