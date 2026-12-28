import { useEffect, useRef, type FormEvent } from 'react';
import {
  ArrowLeft,
  ClipboardPaste,
  LayoutGrid,
  List,
  RefreshCw,
  Rss,
  Search,
  X,
} from 'lucide-react';

interface DiscoverTopBarProps {
  isSearchExpanded: boolean;
  query: string;
  country: string;
  viewMode: 'grid' | 'list';
  refreshing: boolean;
  onExpandSearch: () => void;
  onCloseSearch: () => void;
  onQueryChange: (next: string) => void;
  onCountryChange: (next: string) => void;
  onToggleViewMode: () => void;
  onRefresh: () => void;
  onOpenRssModal: () => void;
  onPasteRssClick: () => void;
}

export function DiscoverTopBar({
  isSearchExpanded,
  query,
  country,
  viewMode,
  refreshing,
  onExpandSearch,
  onCloseSearch,
  onQueryChange,
  onCountryChange,
  onToggleViewMode,
  onRefresh,
  onOpenRssModal,
  onPasteRssClick,
}: DiscoverTopBarProps) {
  const inputRef = useRef<HTMLInputElement | null>(null);

  useEffect(() => {
    if (isSearchExpanded) {
      window.setTimeout(() => inputRef.current?.focus(), 40);
    }
  }, [isSearchExpanded]);

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    inputRef.current?.focus();
  };

  return (
    <header className="discover-topbar">
      <div className="discover-topbar-row">
        {!isSearchExpanded ? (
          <>
            <h1 className="page-title" style={{ flex: 1 }}>Descobrir</h1>
            <div style={{ display: 'flex', alignItems: 'center' }}>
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
              <button
                type="button"
                className="android-icon-btn"
                onClick={onOpenRssModal}
                aria-label="Adicionar link RSS"
                data-testid="discover_add_rss_button"
              >
                <span className="android-icon-btn-box" style={{ color: 'var(--primary)' }}>
                  <Rss size={18} />
                </span>
              </button>
              <button
                type="button"
                className="android-icon-btn"
                onClick={onToggleViewMode}
                aria-label="Alternar grelha e lista"
                data-testid="discover_view_toggle_button"
              >
                <span className="android-icon-btn-box" style={{ color: 'var(--primary)' }}>
                  {viewMode === 'grid' ? <List size={18} /> : <LayoutGrid size={18} />}
                </span>
              </button>
              <button
                type="button"
                className="android-icon-btn"
                onClick={onRefresh}
                disabled={refreshing}
                aria-label="Atualizar planilha"
                data-testid="discover_refresh_button"
              >
                <span className="android-icon-btn-box" style={{ color: 'var(--play)' }}>
                  <RefreshCw size={18} className={refreshing ? 'spin' : undefined} />
                </span>
              </button>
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
