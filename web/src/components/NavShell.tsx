import { Compass, Home, Library, Radio, Settings, Sparkles } from 'lucide-react';
import type { ReactNode } from 'react';
import type { TabId } from '../types/models';

interface NavItemDef {
  id: TabId;
  label: string;
  icon: typeof Home;
}

const NAV_ITEMS: NavItemDef[] = [
  { id: 'home', label: 'Início', icon: Home },
  { id: 'foryou', label: 'Para Você', icon: Compass },
  { id: 'radios', label: 'Rádios', icon: Radio },
  { id: 'library', label: 'Biblioteca', icon: Library },
  { id: 'ai', label: 'IA Insights', icon: Sparkles },
];

interface NavShellProps {
  activeTab: TabId;
  onSelectTab: (tab: TabId) => void;
  onOpenSettings: () => void;
  inSettings: boolean;
  updateAvailable: boolean;
  onApplyUpdate: () => void;
  hasPlayer: boolean;
  detailMode: boolean;
  children: ReactNode;
}

export function NavShell({
  activeTab,
  onSelectTab,
  onOpenSettings,
  inSettings,
  updateAvailable,
  onApplyUpdate,
  hasPlayer,
  detailMode,
  children,
}: NavShellProps) {
  return (
    <div className="app-shell">
      {updateAvailable && (
        <div className="pwa-update-banner" role="status" aria-live="polite">
          <span>Nova versão da Lydra disponível</span>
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

      {/* Desktop Side Rail (>= 1024px) */}
      <aside className="side-rail" aria-label="Navegação principal">
        <div className="rail-brand">
          <img src="/icon.svg" alt="Lydra" width={36} height={36} style={{ borderRadius: 10 }} />
          <span>LYDRA</span>
        </div>

        <nav className="rail-nav">
          {NAV_ITEMS.map(({ id, label, icon: Icon }) => {
            const active = !inSettings && !detailMode && activeTab === id;
            return (
              <button
                key={id}
                type="button"
                className={`nav-item${active ? ' active' : ''}`}
                onClick={() => onSelectTab(id)}
                aria-current={active ? 'page' : undefined}
                data-testid={`nav_rail_${id}`}
              >
                <span className="nav-pill">
                  <Icon size={20} strokeWidth={active ? 2.4 : 1.9} />
                </span>
                <span>{label}</span>
              </button>
            );
          })}
        </nav>

        <button
          type="button"
          className={`nav-item${inSettings ? ' active' : ''}`}
          onClick={onOpenSettings}
          aria-label="Definições"
          data-testid="nav_rail_settings"
        >
          <span className="nav-pill">
            <Settings size={20} strokeWidth={inSettings ? 2.4 : 1.9} />
          </span>
          <span>Definições</span>
        </button>
      </aside>

      {/* Main Content */}
      <main
        className={`app-main${hasPlayer ? '' : ' no-player'}${detailMode ? ' detail-mode' : ''}`}
      >
        {children}
      </main>

      {/* Mobile & Large Portrait Tablet Bottom Navigation (< 1024px) */}
      <div className="bottom-nav-wrap">
        <nav className="bottom-nav" aria-label="Navegação inferior">
          {NAV_ITEMS.map(({ id, label, icon: Icon }) => {
            const active = !inSettings && !detailMode && activeTab === id;
            return (
              <button
                key={id}
                type="button"
                className={`nav-item${active ? ' active' : ''}`}
                onClick={() => onSelectTab(id)}
                aria-current={active ? 'page' : undefined}
                data-testid={`nav_bottom_${id}`}
              >
                <span className="nav-pill">
                  <Icon size={20} strokeWidth={active ? 2.4 : 1.9} />
                </span>
                <span className="truncate-1">{label}</span>
              </button>
            );
          })}
        </nav>
      </div>
    </div>
  );
}
