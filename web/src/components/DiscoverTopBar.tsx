import { useEffect, useRef, useState, type FormEvent } from 'react';
import {
  ArrowLeft,
  ClipboardPaste,
  EyeOff,
  LayoutGrid,
  List,
  MoreVertical,
  RefreshCw,
  Rss,
  Search,
  X,
} from 'lucide-react';

import { DiscoverRegionPicker } from './DiscoverRegionPicker';
import type { DiscoveryRegion } from '../types/models';

interface DiscoverTopBarProps {
  isSearchExpanded: boolean;
  query: string;
  country: string;
  selectedRegion: DiscoveryRegion;
  viewMode: 'grid' | 'list';
  refreshing: boolean;
  onExpandSearch: () => void;
  onCloseSearch: () => void;
  onQueryChange: (next: string) => void;
  onCountryChange: (next: string) => void;
  onSelectRegion: (next: DiscoveryRegion) => void;
  onToggleViewMode: () => void;
  onRefresh: () => void;
  onOpenRssModal: () => void;
  onPasteRssClick: () => void;
  mutedCount?: number;
  onOpenMutedShows?: () => void;
}

export function DiscoverTopBar({
  isSearchExpanded,
  query,
  country,
  selectedRegion,
  viewMode,
  refreshing,
  onExpandSearch,
  onCloseSearch,
  onQueryChange,
  onCountryChange,
  onSelectRegion,
  onToggleViewMode,
  onRefresh,
  onOpenRssModal,
  onPasteRssClick,
  mutedCount = 0,
  onOpenMutedShows,
}: DiscoverTopBarProps) {
  const inputRef = useRef<HTMLInputElement | null>(null);
  const menuWrapRef = useRef<HTMLDivElement | null>(null);
  const [menuOpen, setMenuOpen] = useState(false);

  useEffect(() => {
    if (isSearchExpanded) {
      setMenuOpen(false);
      window.setTimeout(() => inputRef.current?.focus(), 40);
    }
  }, [isSearchExpanded]);

  useEffect(() => {
    if (!menuOpen) return;
    const onPointerDown = (e: MouseEvent) => {
      if (menuWrapRef.current && !menuWrapRef.current.contains(e.target as Node)) {
        setMenuOpen(false);
      }
    };
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setMenuOpen(false);
    };
    window.addEventListener('mousedown', onPointerDown);
    window.addEventListener('keydown', onKeyDown);
    return () => {
      window.removeEventListener('mousedown', onPointerDown);
      window.removeEventListener('keydown', onKeyDown);
    };
  }, [menuOpen]);

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    inputRef.current?.focus();
  };

  return (
    <header className="discover-topbar">
      <div className="discover-topbar-row">
        {!isSearchExpanded ? (
          <>
            <h1
              className="page-title"
              style={{
                flex: 1,
                minWidth: 0,
                overflow: 'hidden',
                textOverflow: 'ellipsis',
                whiteSpace: 'nowrap',
              }}
            >
              Descobrir
            </h1>
            <div style={{ display: 'flex', alignItems: 'center', gap: 2, flexShrink: 0 }}>
              <DiscoverRegionPicker
                selectedRegion={selectedRegion}
                onSelectRegion={onSelectRegion}
                compact
              />
              <button
                type="button"
                className="android-icon-btn"
                onClick={onExpandSearch}
                aria-label="Pesquisar"
                data-testid="discover_search_button"
              >
                <span className="android-icon-btn-box circular">
                  <Search size={18} />
                </span>
              </button>
              <div className="discover-overflow-wrap" ref={menuWrapRef}>
                <button
                  type="button"
                  className="android-icon-btn"
                  onClick={() => setMenuOpen((prev) => !prev)}
                  aria-label="Mais opções"
                  aria-haspopup="menu"
                  aria-expanded={menuOpen}
                  data-testid="discover_more_menu_button"
                >
                  <span className="android-icon-btn-box">
                    <MoreVertical size={18} />
                  </span>
                </button>
                {menuOpen && (
                  <div
                    className="discover-overflow-menu"
                    role="menu"
                    aria-label="Ações de Descobrir"
                  >
                    <button
                      type="button"
                      role="menuitem"
                      className="discover-overflow-item"
                      onClick={() => {
                        setMenuOpen(false);
                        onOpenRssModal();
                      }}
                      data-testid="discover_add_rss_button"
                    >
                      <Rss size={18} color="var(--primary)" />
                      <span>Adicionar link RSS</span>
                    </button>
                    <button
                      type="button"
                      role="menuitem"
                      className="discover-overflow-item"
                      onClick={() => {
                        setMenuOpen(false);
                        onToggleViewMode();
                      }}
                      data-testid="discover_view_toggle_button"
                    >
                      {viewMode === 'grid' ? (
                        <List size={18} color="var(--primary)" />
                      ) : (
                        <LayoutGrid size={18} color="var(--primary)" />
                      )}
                      <span>
                        {viewMode === 'grid' ? 'Mudar para lista' : 'Mudar para grelha'}
                      </span>
                    </button>
                    <button
                      type="button"
                      role="menuitem"
                      className="discover-overflow-item"
                      disabled={refreshing}
                      onClick={() => {
                        setMenuOpen(false);
                        onRefresh();
                      }}
                      data-testid="discover_refresh_button"
                    >
                      <RefreshCw
                        size={18}
                        color="var(--play)"
                        className={refreshing ? 'spin' : undefined}
                      />
                      <span>{refreshing ? 'A atualizar...' : 'Atualizar'}</span>
                    </button>
                    {onOpenMutedShows && (
                      <button
                        type="button"
                        role="menuitem"
                        className="discover-overflow-item"
                        onClick={() => {
                          setMenuOpen(false);
                          onOpenMutedShows();
                        }}
                        data-testid="discover_muted_shows_button"
                      >
                        <EyeOff size={18} color="var(--text-secondary)" />
                        <span>
                          {mutedCount > 0 ? `Canais ocultos (${mutedCount})` : 'Canais ocultos'}
                        </span>
                      </button>
                    )}
                  </div>
                )}
              </div>
            </div>
          </>
        ) : (
          <form onSubmit={handleSubmit} style={{ display: 'flex', alignItems: 'center', gap: 6, width: '100%' }}>
            <button
              type="button"
              className="touch-target"
              onClick={onCloseSearch}
              aria-label="Voltar"
              data-testid="discover_search_back_button"
            >
              <ArrowLeft size={20} />
            </button>
            <div className="discover-search-pill">
              <Search size={16} color="var(--text-secondary)" />
              <input
                ref={inputRef}
                className="discover-search-input"
                value={query}
                onChange={(e) => onQueryChange(e.target.value)}
                onFocus={onExpandSearch}
                placeholder="Pesquisar podcasts ou colar URL RSS..."
                data-testid="discover_search_input"
              />
              <select
                aria-label="País da pesquisa"
                value={country}
                onChange={(e) => onCountryChange(e.target.value)}
                style={{
                  background: 'transparent',
                  border: 'none',
                  fontSize: 11,
                  fontWeight: 700,
                  color: 'var(--primary)',
                  outline: 'none',
                }}
              >
                <option value="PT">PT</option>
                <option value="AO">AO</option>
                <option value="BR">BR</option>
                <option value="US">Global</option>
              </select>
              {query && (
                <button
                  type="button"
                  className="touch-target"
                  onClick={() => onQueryChange('')}
                  aria-label="Limpar pesquisa"
                >
                  <X size={16} />
                </button>
              )}
            </div>
          </form>
        )}
      </div>

      {isSearchExpanded && query.trim().length === 0 && (
        <div className="chip-row">
          <button
            type="button"
            className="quick-chip coral"
            onClick={onPasteRssClick}
            data-testid="discover_paste_rss_chip"
          >
            <ClipboardPaste size={14} color="var(--primary)" /> Colar link RSS
          </button>
          <button
            type="button"
            className="quick-chip"
            onClick={onOpenRssModal}
            data-testid="discover_manual_rss_chip"
          >
            <Rss size={14} /> Inserir URL RSS
          </button>
        </div>
      )}
    </header>
  );
}
