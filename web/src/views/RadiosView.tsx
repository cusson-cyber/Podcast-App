import { useMemo, useState } from 'react';
import { Bookmark, BookmarkCheck, Filter, LayoutGrid, List, Pause, Play, Plus } from 'lucide-react';
import { AddRadioModal, RadioFilterModal } from '../components/RadioModals';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import type { RadioStation } from '../types/models';

export function RadiosView() {
  const { allRadios, state, toggleFavoriteRadio, addCustomRadio } = useAppState();
  const { currentItem, isPlaying, isBuffering, playRadio, togglePlayPause } = useAudioEngine();

  const [segment, setSegment] = useState<'mine' | 'explore'>('explore');
  const [viewMode, setViewMode] = useState<'grid' | 'list'>('grid');
  const [countryFilter, setCountryFilter] = useState('Todos');
  const [categoryFilter, setCategoryFilter] = useState('Todos');
  const [showAddModal, setShowAddModal] = useState(false);
  const [showFilterModal, setShowFilterModal] = useState(false);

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

  const activeRadio: RadioStation | undefined =
    currentItem?.kind === 'radio'
      ? currentItem.station
      : allRadios.find((r) => r.id === state.favoriteRadioIds[0]) ?? allRadios[0];

  const isRadioPlaying = (stationId: string) =>
    currentItem?.kind === 'radio' && currentItem.station.id === stationId && isPlaying;

  const isCurrentStation = (stationId: string) =>
    currentItem?.kind === 'radio' && currentItem.station.id === stationId;

  const handleToggleStation = (station: RadioStation) => {
    if (isCurrentStation(station.id)) togglePlayPause();
    else playRadio(station);
  };

  const hasActiveFilter = countryFilter !== 'Todos' || categoryFilter !== 'Todos';

  return (
    <div>
      {/* Industrial-minimalist header with 4 uniform >= 48px action buttons */}
      <header className="page-header">
        <div>
          <h1 className="page-title">Rádios</h1>
          <p className="page-subtitle">
            <span className="live-dot" aria-hidden="true" />
            <span>{allRadios.length} estações disponíveis</span>
          </p>
        </div>

        <div className="radios-toolbar">
          <button
            type="button"
            className="icon-btn-uniform"
            onClick={() => setShowAddModal(true)}
            aria-label="Adicionar estação de rádio"
            data-testid="radios_add_btn"
          >
            <Plus size={20} />
          </button>
          <button
            type="button"
            className={`icon-btn-uniform${hasActiveFilter ? ' active' : ''}`}
            onClick={() => setShowFilterModal(true)}
            aria-label="Filtrar por país e categoria"
            data-testid="radios_filter_btn"
          >
            <Filter size={18} />
          </button>
          <button
            type="button"
            className={`icon-btn-uniform${segment === 'mine' ? ' active' : ''}`}
            onClick={() => setSegment((s) => (s === 'mine' ? 'explore' : 'mine'))}
            aria-label="Atalho de favoritas"
            data-testid="radios_fav_btn"
          >
            <Bookmark size={18} />
          </button>
          <button
            type="button"
            className="icon-btn-uniform"
            onClick={() => setViewMode((m) => (m === 'grid' ? 'list' : 'grid'))}
            aria-label={viewMode === 'grid' ? 'Mudar para vista de lista' : 'Mudar para vista de grelha'}
            data-testid="radios_view_toggle_btn"
          >
            {viewMode === 'grid' ? <List size={20} /> : <LayoutGrid size={20} />}
          </button>
        </div>
      </header>

      {/* Compact EM DIRETO Hero Card with linear signal bar */}
      {activeRadio && (
        <section className="radio-hero" aria-label="Estação em direto">
          <img
            src={activeRadio.imageUrl || '/icon.svg'}
            alt={activeRadio.name}
            className="radio-hero-art"
            onError={(e) => {
              e.currentTarget.src = '/icon.svg';
            }}
          />
          <div style={{ flex: 1, minWidth: 0 }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: 6, marginBottom: 3 }}>
              <span className="live-dot" aria-hidden="true" />
              <span style={{ fontSize: 11, fontWeight: 800, color: 'var(--live-red)', letterSpacing: '0.06em' }}>
                EM DIRETO
              </span>
            </div>
            <div style={{ fontSize: 17, fontWeight: 800 }} className="truncate-1">
              {activeRadio.name}
            </div>
            <div style={{ fontSize: 12, color: 'var(--text-secondary)', marginTop: 2 }} className="truncate-1">
              {activeRadio.region} · {activeRadio.category}
            </div>
            <div className="signal-bar" style={{ marginTop: 10 }}>
              <div
                className={`signal-bar-fill${
                  isCurrentStation(activeRadio.id) && isBuffering ? ' indeterminate' : ''
                }`}
                style={{
                  width:
                    isCurrentStation(activeRadio.id) && isBuffering
                      ? undefined
                      : isRadioPlaying(activeRadio.id)
                      ? '100%'
                      : '22%',
                }}
              />
            </div>
          </div>

          <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
            <button
              type="button"
              className="touch-target"
              onClick={() => handleToggleStation(activeRadio)}
              aria-label={isRadioPlaying(activeRadio.id) ? 'Pausar rádio' : 'Ouvir rádio em direto'}
              data-testid="radio_hero_play_btn"
              style={{
                borderRadius: 'var(--radius-full)',
                background: 'var(--live-red)',
                color: '#ffffff',
              }}
            >
              {isRadioPlaying(activeRadio.id) ? <Pause size={20} /> : <Play size={20} />}
            </button>
            <button
              type="button"
              className="touch-target"
              onClick={() => toggleFavoriteRadio(activeRadio.id)}
              aria-label="Guardar estação nas favoritas"
              style={{
                color: state.favoriteRadioIds.includes(activeRadio.id)
                  ? 'var(--primary)'
                  : 'var(--text-secondary)',
              }}
            >
              {state.favoriteRadioIds.includes(activeRadio.id) ? (
                <BookmarkCheck size={18} />
              ) : (
                <Bookmark size={18} />
              )}
            </button>
          </div>
        </section>
      )}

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
                style={{ borderColor: playing ? 'var(--live-red)' : undefined }}
                data-testid={`radio_card_${station.id}`}
              >
                <img
                  src={station.imageUrl || '/icon.svg'}
                  alt={station.name}
                  className="radio-card-art"
                  onError={(e) => {
                    e.currentTarget.src = '/icon.svg';
                  }}
                />
                <div style={{ fontSize: 13, fontWeight: 700 }} className="truncate-1">
                  {station.name}
                </div>
                <div style={{ fontSize: 11, color: 'var(--text-secondary)' }} className="truncate-1">
                  {station.region} · {station.category}
                </div>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                  <button
                    type="button"
                    className="touch-target"
                    onClick={() => handleToggleStation(station)}
                    aria-label={playing ? `Pausar ${station.name}` : `Ouvir ${station.name}`}
                    style={{
                      color: playing ? 'var(--live-red)' : 'var(--text-primary)',
                      borderRadius: 'var(--radius-full)',
                      border: '1px solid var(--outline)',
                    }}
                  >
                    {playing ? <Pause size={18} /> : <Play size={18} />}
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
                style={{ borderColor: playing ? 'var(--live-red)' : undefined }}
              >
                <img
                  src={station.imageUrl || '/icon.svg'}
                  alt={station.name}
                  className="radio-list-art"
                  onError={(e) => {
                    e.currentTarget.src = '/icon.svg';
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
                  onClick={() => toggleFavoriteRadio(station.id)}
                  aria-label="Alternar favorita"
                  style={{ color: fav ? 'var(--primary)' : 'var(--text-secondary)' }}
                >
                  {fav ? <BookmarkCheck size={18} /> : <Bookmark size={18} />}
                </button>
                <button
                  type="button"
                  className="touch-target"
                  onClick={() => handleToggleStation(station)}
                  aria-label={playing ? `Pausar ${station.name}` : `Ouvir ${station.name}`}
                  style={{ color: playing ? 'var(--live-red)' : 'var(--primary)' }}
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
