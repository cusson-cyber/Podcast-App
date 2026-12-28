import {
  CircleUser,
  Compass,
  Filter,
  FolderKanban,
  Headphones,
  Inbox,
  LayoutGrid,
  Mic2,
  Radio,
  Settings,
} from 'lucide-react';
import type { ReactNode } from 'react';
import type { AppScreen, TabId } from '../types/models';

const PRIMARY_TABS: Array<{ id: TabId; label: string; icon: typeof LayoutGrid }> = [
  { id: 'podcasts', label: 'Podcasts', icon: LayoutGrid },
  { id: 'discover', label: 'Descobrir', icon: Compass },
  { id: 'filters', label: 'Filtros', icon: Filter },
  { id: 'foryou', label: 'Para Você', icon: Headphones },
  { id: 'profile', label: 'Perfil', icon: CircleUser },
];

interface NavShellProps {
  screen: AppScreen;
  onNavigate: (screen: AppScreen) => void;
  updateAvailable: boolean;
  onApplyUpdate: () => void;
  hasPlayer: boolean;
  detailMode: boolean;
  immersive?: boolean;
  inboxCount: number;
  rightPane?: ReactNode;
  children: ReactNode;
}

export function NavShell({
  screen,
  onNavigate,
  updateAvailable,
  onApplyUpdate,
  hasPlayer,
  detailMode,
  immersive = false,
  inboxCount,
  rightPane,
  children,
}: NavShellProps) {
  const isTabActive = (tab: TabId) =>
    (screen.name === 'tab' && screen.tab === tab) || (tab === 'filters' && screen.name === 'filters');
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
      aria-label={label}
      aria-current={active ? 'page' : undefined}
      data-testid={`nav_rail_${key}`}
    >
      <span className="nav-pill">
        <Icon size={20} strokeWidth={active ? 2.4 : 1.9} />
      </span>
      <span className="truncate-1" style={{ maxWidth: '100%' }}>
        {label}
      </span>
      {badge && badge > 0 ? (
        <span className="rail-badge-dot tabular">{badge > 99 ? '99+' : badge}</span>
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

      {/* Compact Android Icon-First Navigation Rail (>= 1024px) */}
      <aside className="side-rail" aria-label="Navegação lateral principal">
        <button
          type="button"
          className="rail-brand"
          onClick={() => onNavigate({ name: 'tab', tab: 'podcasts' })}
          aria-label="LydraCast Início"
        >
          <img
            src="/lydracast-icon.jpg"
            alt="LydraCast"
            width={36}
            height={36}
            style={{
              borderRadius: 11,
              objectFit: 'cover',
              border: '0.5px solid var(--outline-hairline)',
            }}
          />
        </button>

        <nav className="rail-nav">
          {PRIMARY_TABS.map(({ id, label, icon }) =>
            railButton(id, label, icon, isTabActive(id), () =>
              onNavigate({ name: 'tab', tab: id })
            )
          )}
        </nav>

        <div className="rail-divider" aria-hidden="true" />

        <nav className="rail-nav">
          {railButton(
            'radios',
            'Rádios',
            Radio,
            isScreenActive('radios') || isScreenActive('radio_detail'),
            () => onNavigate({ name: 'radios' })
          )}
          {railButton(
            'live_streams',
            'Ao vivo',
            Mic2,
            isScreenActive('live_streams') || isScreenActive('live_room'),
            () => onNavigate({ name: 'live_streams' })
          )}
          {railButton(
            'inbox',
            'Entrada',
            Inbox,
            isScreenActive('inbox'),
            () => onNavigate({ name: 'inbox' }),
            inboxCount
          )}
          {railButton(
            'smart_folders',
            'Pastas',
            FolderKanban,
            isScreenActive('smart_folders') || isScreenActive('smart_folder_detail'),
            () => onNavigate({ name: 'smart_folders' })
          )}
          {railButton('settings', 'Definições', Settings, isScreenActive('settings'), () =>
            onNavigate({ name: 'settings' })
          )}
        </nav>
      </aside>

      {/* Center Browsing / Detail Workspace Pane */}
      <main
        className={`app-main${hasPlayer ? '' : ' no-player'}${detailMode ? ' detail-mode' : ''}${immersive ? ' foryou-immersive' : ''}`}
      >
        {children}
      </main>

      {/* Right Docked Player Pane (>= 1024px) */}
      {rightPane && (
        <aside className="split-player-pane" aria-label="Leitor principal">
          {rightPane}
        </aside>
      )}

      {/* Mobile (< 600px icon-only) & Tablet (600–1023px centered scaled) 5-Tab Bar */}
      <div className="bottom-nav-wrap">
        <nav className="bottom-nav" aria-label="Navegação inferior">
          {PRIMARY_TABS.map(({ id, label, icon: Icon }) => {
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
