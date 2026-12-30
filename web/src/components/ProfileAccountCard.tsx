import {
  CheckCircle2,
  CloudOff,
  Loader2,
  LogOut,
  RefreshCw,
  User as UserIcon,
  AlertCircle,
  Cloud,
} from 'lucide-react';
import type { User } from 'firebase/auth';
import type { SyncStateKind } from '../types/models';

interface ProfileAccountCardProps {
  user: User | null;
  isFirebaseConfigured: boolean;
  syncState: SyncStateKind;
  lastSyncLabel: string;
  refreshing: boolean;
  visibleAuthError: string | null;
  onRefreshLibrary: () => void;
  onSyncNow: () => void;
  onSignIn: () => void;
  onSignOut: () => void;
}

const SYNC_PILL_LABEL: Record<SyncStateKind, string> = {
  synced: 'Sincronizado',
  syncing: 'A sincronizar',
  offline: 'Offline',
  error: 'Erro',
  local: 'Local',
};

export function ProfileAccountCard({
  user,
  isFirebaseConfigured,
  syncState,
  lastSyncLabel,
  refreshing,
  visibleAuthError,
  onRefreshLibrary,
  onSyncNow,
  onSignIn,
  onSignOut,
}: ProfileAccountCardProps) {
  const pillColor =
    syncState === 'synced'
      ? 'var(--success)'
      : syncState === 'syncing'
        ? 'var(--primary)'
        : syncState === 'offline'
          ? 'var(--streak-amber)'
          : syncState === 'error'
            ? 'var(--live-red)'
            : 'var(--text-secondary)';

  const renderSyncIcon = () => {
    if (syncState === 'syncing') {
      return <Loader2 size={17} className="spin" aria-hidden="true" />;
    }
    if (syncState === 'synced') return <CheckCircle2 size={17} aria-hidden="true" />;
    if (syncState === 'offline') return <CloudOff size={17} aria-hidden="true" />;
    if (syncState === 'error') return <AlertCircle size={17} aria-hidden="true" />;
    return <Cloud size={17} aria-hidden="true" />;
  };

  return (
    <section className="card profile-account-card" aria-label="Conta e sincronização">
      <div className="profile-account-header">
        <div className="profile-account-row">
          <span className="profile-account-icon" aria-hidden="true">
            <UserIcon size={17} />
          </span>
          <div className="profile-account-text">
            <div className="profile-account-title">
              {user ? 'Conta Google' : 'Sincronização entre dispositivos'}
            </div>
            <div className="profile-account-sub truncate-1">
              {user
                ? user.email || user.displayName || 'Sessão ativa'
                : 'Inicie sessão com Google para retomar episódios entre o Android e a Web.'}
            </div>
          </div>
        </div>

        <div className="profile-account-divider" aria-hidden="true" />

        <div className="profile-account-row">
          <span
            className="profile-account-icon"
            style={{
              color: pillColor,
              background: `color-mix(in srgb, ${pillColor} 12%, transparent)`,
            }}
            aria-hidden="true"
          >
            {renderSyncIcon()}
          </span>
          <div className="profile-account-text">
            <div className="profile-account-title">Sincronização cloud</div>
            <div className="profile-account-sub truncate-1">{lastSyncLabel}</div>
          </div>
          <span
            className="profile-sync-pill"
            style={{
              color: pillColor,
              borderColor: `color-mix(in srgb, ${pillColor} 36%, transparent)`,
              background: `color-mix(in srgb, ${pillColor} 12%, transparent)`,
            }}
            data-testid="profile_sync_badge"
          >
            <span
              className="profile-sync-dot"
              style={{ background: pillColor }}
              aria-hidden="true"
            />
            {SYNC_PILL_LABEL[syncState]}
          </span>
        </div>
      </div>

      {visibleAuthError && (
        <div role="alert" className="profile-auth-error" data-testid="profile_auth_error">
          {visibleAuthError}
        </div>
      )}

      <div className="profile-account-actions">
        <button
          type="button"
          className="btn-secondary profile-action-btn"
          disabled={refreshing}
          onClick={onRefreshLibrary}
          data-testid="profile_refresh_library_btn"
        >
          <RefreshCw size={15} className={refreshing ? 'spin' : undefined} aria-hidden="true" />
          {refreshing ? 'A atualizar...' : 'Atualizar'}
        </button>

        {isFirebaseConfigured &&
          (user ? (
            <>
              <button
                type="button"
                className="btn-primary profile-action-btn"
                disabled={syncState === 'syncing'}
                onClick={onSyncNow}
                data-testid="profile_sync_now_btn"
              >
                {syncState === 'syncing' ? 'A sincronizar...' : 'Sincronizar'}
              </button>
              <button
                type="button"
                className="btn-secondary profile-action-btn profile-signout-btn"
                onClick={onSignOut}
                data-testid="profile_sign_out_btn"
              >
                <LogOut size={15} aria-hidden="true" /> Sair
              </button>
            </>
          ) : (
            <button
              type="button"
              className="btn-primary profile-action-btn"
              onClick={onSignIn}
              data-testid="profile_google_signin_btn"
            >
              Entrar com Google
            </button>
          ))}
      </div>
    </section>
  );
}
