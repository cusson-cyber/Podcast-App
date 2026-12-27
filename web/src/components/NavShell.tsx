import {
  CircleUser,
  Compass,
  Filter,
  FolderKanban,
  Headphones,
  History,
  Inbox,
  LayoutGrid,
  ListMusic,
  Mic2,
  Radio,
  Settings,
  Sparkles,
} from 'lucide-react';
import type { ReactNode } from 'react';
import type { AppScreen, TabId } from '../types/models';

const MOBILE_TABS: Array<{ id: TabId; label: string; icon: typeof LayoutGrid }> = [
  { id: 'podcasts', label: 'Podcasts', icon: LayoutGrid },
  { id: 'discover', label: 'Descobrir', icon: Compass },
  { id: 'foryou', label: 'Para Você', icon: Headphones },
  { id: 'radios', label: 'Rádios', icon: Radio },
  { id: 'profile', label: 'Perfil', icon: CircleUser },
];

interface NavShellProps {
  screen: AppScreen;
  onNavigate: (screen: AppScreen) => void;
  updateAvailable: boolean;
  onApplyUpdate: () => void;
  hasPlayer: boolean;
  detailMode: boolean;
  inboxCount: number;
  children: ReactNode;
}

export function NavShell({
  screen,
  onNavigate,
  updateAvailable,
  onApplyUpdate,
  hasPlayer,
  detailMode,
  inboxCount,
  children,
}: NavShellProps) {
  const isTabActive = (tab: TabId) => screen.name === 'tab' && screen.tab === tab;
  const isScreenActive = (name: AppScreen['name']) => screen.name === name;

  const railButton = (
    key: string,
    label: string,
    Icon: typeof LayoutGrid,
    active: boolean,
    onClick: () => void,
    badge?: number
  ) => (
    <button
      key={key}
      type="button"
      className={`nav-item${active ? ' active' : ''}`}
      onClick={onClick}
      aria-current={active ? 'page' : undefined}
      data-testid={`nav_rail_${key}`}
    >
      <span className="nav-pill">
        <Icon size={18} strokeWidth={active ? 2.4 : 1.9} />
      </span>
      <span className="truncate-1" style={{ flex: 1, textAlign: 'left' }}>
        {label}
      </span>
      {badge && badge > 0 ? (
        <span
          className="tabular"
          style={{
            fontSize: 10,
            fontWeight: 800,
            color: active ? 'var(--play)' : 'var(--text-secondary)',
          }}
        >
          {badge > 99 ? '99+' : badge}
        </span>
      ) : null}
    </button>
  );

  return (
    <div className="app-shell">
      {updateAvailable && (
        <div className="pwa-update-banner" role="status" aria-live="polite">
          <span>Nova versão da LydraCast disponível</span>
          <button
            type="button"
            className="pwa-update-btn"
            onClick={onApplyUpdate}
            data-testid="pwa_update_btn"
          >
            Atualizar
          </button>
        </div>
      )}

      {/* Full Desktop Sidebar (>= 1024px) styled after Android LydraCast */}
      <aside className="side-rail" aria-label="Menu lateral principal">
        <div className="rail-brand">
          <img
            src="/lydracast-icon.jpg"
            alt="LydraCast"
            width={36}
            height={36}
            style={{
              borderRadius: 10,
              objectFit: 'cover',
              border: '0.5px solid var(--outline-hairline)',
              flexShrink: 0,
            }}
          />
          <div style={{ minWidth: 0 }}>
            <div className="rail-brand-title">LydraCast</div>
            <div className="rail-brand-sub">Podcasts &amp; Rádios</div>
          </div>
        </div>

        <div className="rail-group-label">Ouvir</div>
        <nav className="rail-nav">
          {railButton('podcasts', 'Podcasts', LayoutGrid, isTabActive('podcasts'), () =>
            onNavigate({ name: 'tab', tab: 'podcasts' })
          )}
          {railButton('discover', 'Descobrir', Compass, isTabActive('discover'), () =>
            onNavigate({ name: 'tab', tab: 'discover' })
          )}
          {railButton('foryou', 'Para Você', Headphones, isTabActive('foryou'), () =>
            onNavigate({ name: 'tab', tab: 'foryou' })
          )}
          {railButton('radios', 'Rádios', Radio, isTabActive('radios'), () =>
            onNavigate({ name: 'tab', tab: 'radios' })
          )}
          {railButton(
            'live_streams',
            'Sala ao vivo',
            Mic2,
            isScreenActive('live_streams') || isScreenActive('live_room'),
            () => onNavigate({ name: 'live_streams' })
          )}
        </nav>

        <div className="rail-group-label">Organizar</div>
        <nav className="rail-nav">
          {railButton(
            'inbox',
            'Caixa de Entrada',
            Inbox,
            isScreenActive('inbox'),
            () => onNavigate({ name: 'inbox' }),
            inboxCount
          )}
          {railButton('filters', 'Filtros', Filter, isScreenActive('filters'), () =>
            onNavigate({ name: 'filters' })
          )}
          {railButton(
            'smart_folders',
            'Pastas Inteligentes',
            FolderKanban,
            isScreenActive('smart_folders') || isScreenActive('smart_folder_detail'),
            () => onNavigate({ name: 'smart_folders' })
          )}
          {railButton('playlists', 'Playlists', ListMusic, isScreenActive('playlists'), () =>
            onNavigate({ name: 'playlists' })
          )}
          {railButton('history', 'Histórico', History, isScreenActive('history'), () =>
            onNavigate({ name: 'history' })
          )}
        </nav>

        <div className="rail-group-label">Conta</div>
        <nav className="rail-nav">
          {railButton('profile', 'Perfil & Stats', CircleUser, isTabActive('profile'), () =>
            onNavigate({ name: 'tab', tab: 'profile' })
          )}
          {railButton('ai_insights', 'IA Insights', Sparkles, isScreenActive('ai_insights'), () =>
            onNavigate({ name: 'ai_insights' })
          )}
          {railButton('settings', 'Definições', Settings, isScreenActive('settings'), () =>
            onNavigate({ name: 'settings' })
          )}
        </nav>
      </aside>

      {/* Main Content */}
      <main
        className={`app-main${hasPlayer ? '' : ' no-player'}${detailMode ? ' detail-mode' : ''}`}
      >
        {children}
      </main>

      {/* Mobile (< 600px icon-only) & Tablet (600–1023px centered scaled) Bottom Bar */}
      <div className="bottom-nav-wrap">
        <nav className="bottom-nav" aria-label="Navegação inferior">
          {MOBILE_TABS.map(({ id, label, icon: Icon }) => {
            const active = isTabActive(id);
            return (
              <button
                key={id}
                type="button"
                className={`nav-item${active ? ' active' : ''}`}
                onClick={() => onNavigate({ name: 'tab', tab: id })}
                aria-label={label}
                aria-current={active ? 'page' : undefined}
                data-testid={`nav_bottom_${id}`}
              >
                <span className="nav-pill">
                  <Icon size={22} strokeWidth={active ? 2.4 : 1.9} />
                </span>
                <span className="nav-label truncate-1">{label}</span>
              </button>
            );
          })}
        </nav>
      </div>
    </div>
  );
}
