import { useMemo, useState } from 'react';
import {
  Bookmark,
  Cloud,
  HardDrive,
  KeyRound,
  LogOut,
  Mic2,
  RefreshCw,
  Settings,
  ShieldCheck,
  Smartphone,
  Sparkles,
  Trash2,
  User as UserIcon,
} from 'lucide-react';
import { StorageManagerModal } from '../components/StorageManagerModal';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import { BYOK_PROVIDERS } from '../services/byokVault';
import {
  formatAuthError,
  isFirebaseConfigured,
  signInWithGoogle,
} from '../services/firebaseClient';
import { clearRssCache } from '../services/rssAndProxy';
import type { AppScreen } from '../types/models';

interface ProfileViewProps {
  onNavigate: (screen: AppScreen) => void;
}

export function ProfileView({ onNavigate }: ProfileViewProps) {
  const {
    state,
    user,
    authError,
    clearAuthError,
    syncState,
    syncStatus,
    lastSyncedAtMs,
    syncNow,
    refreshLibrary,
    byokEntries,
    vaultEncrypted,
    clearAllKeys,
    signOutUser,
    showToast,
  } = useAppState();
  const { stopAndClear } = useAudioEngine();
  const [showStorage, setShowStorage] = useState(false);
  const [refreshing, setRefreshing] = useState(false);
  const [localAuthErr, setLocalAuthErr] = useState<string | null>(null);
  const visibleAuthError = localAuthErr || authError;

  const syncBadgeColor =
    syncState === 'synced'
      ? 'var(--success)'
      : syncState === 'syncing'
        ? 'var(--primary)'
        : syncState === 'error'
          ? 'var(--live-red)'
          : 'var(--text-secondary)';

  const configuredByokCount = useMemo(
    () => BYOK_PROVIDERS.filter((p) => Boolean(byokEntries[p.id].apiKey.trim())).length,
    [byokEntries]
  );

  const lastSyncLabel = useMemo(() => {
    if (!lastSyncedAtMs) return 'Apenas local';
    const dt = new Date(lastSyncedAtMs);
    const hh = String(dt.getHours()).padStart(2, '0');
    const mm = String(dt.getMinutes()).padStart(2, '0');
    return `Sincronizado às ${hh}:${mm}`;
  }, [lastSyncedAtMs]);

  const pwaInfo = useMemo(() => {
    if (typeof window === 'undefined') return { standalone: false, isIosSafari: false };
    const standalone =
      window.matchMedia?.('(display-mode: standalone)').matches ||
      Boolean((navigator as { standalone?: boolean }).standalone);
    const ua = navigator.userAgent || '';
    const isIos = /iPad|iPhone|iPod/.test(ua);
    const isSafari = /Safari/.test(ua) && !/CriOS|FxiOS|EdgiOS/.test(ua);
    return { standalone, isIosSafari: isIos && isSafari };
  }, []);

  const handleRefreshLibrary = async () => {
    setRefreshing(true);
    try {
      await refreshLibrary();
    } finally {
      setRefreshing(false);
    }
  };

  const handleClearRssCache = () => {
    const removed = clearRssCache();
    showToast(
      removed > 0
        ? `Cache RSS limpo (${removed} feed(s)).`
        : 'Cache RSS já estava vazio.'
    );
  };

  const weeklyDays = useMemo(() => {
    const days: Array<{ key: string; label: string; minutes: number }> = [];
    const weekday = ['Dom', 'Seg', 'Ter', 'Qua', 'Qui', 'Sex', 'Sáb'];
    for (let i = 6; i >= 0; i -= 1) {
      const d = new Date(Date.now() - i * 86400000);
      const key = d.toISOString().slice(0, 10);
      days.push({
        key,
        label: weekday[d.getDay()],
        minutes: +(state.listeningStats.dailyListeningMinutes[key] || 0).toFixed(1),
      });
    }
    return days;
  }, [state.listeningStats.dailyListeningMinutes]);

  const maxMinutes = Math.max(10, ...weeklyDays.map((d) => d.minutes));
  const topTopics = useMemo(
    () =>
      Object.entries(state.listeningStats.topicMinutes || {})
        .sort((a, b) => b[1] - a[1])
        .slice(0, 5),
    [state.listeningStats.topicMinutes]
  );

  const topEpisode = useMemo(() => {
    const firstId = state.historyEpisodeIds[0];
    return firstId ? state.episodes.find((e) => e.id === firstId) : state.episodes[0];
  }, [state.episodes, state.historyEpisodeIds]);

  const totalMinutes = Math.round(state.listeningStats.totalMinutesListened);
  const totalFormatted =
    totalMinutes >= 60 ? `${Math.floor(totalMinutes / 60)}h ${totalMinutes % 60}m` : `${totalMinutes}m`;
  const daysListened = Math.max(
    Object.values(state.listeningStats.dailyListeningMinutes).filter((v) => v > 0).length,
    state.listeningStats.streakDays
  );

  return (
    <div>
      {/* Android ProfileHeroHeader replica */}
      <section className="profile-hero" aria-label="Perfil LydraCast">
        <div className="profile-hero-ambient" aria-hidden="true" />
        {topEpisode?.creatorAvatar && (
          <img
            src={topEpisode.creatorAvatar}
            alt=""
            className="profile-hero-ambient-art"
            aria-hidden="true"
            onError={(e) => {
              e.currentTarget.style.display = 'none';
            }}
          />
        )}
        <div className="profile-hero-fade" aria-hidden="true" />

        <div className="profile-hero-topbar">
          <span className="profile-watermark">LYDRACAST</span>
          <button
            type="button"
            className="android-icon-btn"
            onClick={() => onNavigate({ name: 'settings' })}
            aria-label="Abrir definições"
            data-testid="profile_settings_btn"
          >
            <span className="android-icon-btn-box circular">
              <Settings size={19} />
            </span>
          </button>
        </div>

        <div className="profile-avatar-frame">
          <div className="profile-avatar-inner">
            {user?.photoURL ? (
              <img
                src={user.photoURL}
                alt={user.displayName || 'Avatar'}
                style={{ width: '100%', height: '100%', objectFit: 'cover' }}
              />
            ) : (
              <UserIcon size={30} />
            )}
          </div>
          <span className="profile-streak-badge tabular" aria-label={`Sequência de ${state.listeningStats.streakDays} dias`}>
            🔥 {state.listeningStats.streakDays}
          </span>
        </div>

        <div style={{ marginTop: 12, fontSize: 17, fontWeight: 900, zIndex: 2 }}>
          {user?.displayName || 'Visitante'}
        </div>
        <div
          style={{
            marginTop: 4,
            fontSize: 11,
            color: 'var(--text-secondary)',
            display: 'inline-flex',
            alignItems: 'center',
            gap: 6,
            zIndex: 2,
            flexWrap: 'wrap',
            justifyContent: 'center',
          }}
        >
          <span
            className="chip tabular"
            style={{
              minHeight: 24,
              padding: '0 8px',
              fontSize: 10.5,
              fontWeight: 700,
              color: syncBadgeColor,
              borderColor: syncBadgeColor,
            }}
            data-testid="profile_sync_badge"
          >
            <Cloud size={11} /> {syncStatus}
          </span>
          <span>{lastSyncLabel}</span>
          {user?.email ? <span>· {user.email}</span> : null}
        </div>

        {topTopics[0] && (
          <div className="profile-top-tag truncate-1">
            MAIS OUVIDO: {topTopics[0][0].toUpperCase()}
          </div>
        )}

        <div style={{ display: 'flex', gap: 8, marginTop: 12, zIndex: 2, flexWrap: 'wrap', justifyContent: 'center' }}>
          <button
            type="button"
            className="quick-chip"
            disabled={refreshing}
            onClick={handleRefreshLibrary}
            data-testid="profile_refresh_library_btn"
          >
            <RefreshCw size={14} /> {refreshing ? 'A atualizar...' : 'Atualizar biblioteca'}
          </button>
          {isFirebaseConfigured &&
            (user ? (
              <>
                <button
                  type="button"
                  className="quick-chip coral"
                  onClick={() => syncNow()}
                  data-testid="profile_sync_now_btn"
                >
                  Sincronizar agora
                </button>
                <button
                  type="button"
                  className="quick-chip"
                  onClick={() => signOutUser(stopAndClear)}
                  data-testid="profile_sign_out_btn"
                >
                  <LogOut size={14} /> Sair
                </button>
              </>
            ) : (
              <button
                type="button"
                className="btn-primary"
                style={{ minHeight: 42, fontSize: 13, borderRadius: 12 }}
                data-testid="profile_google_signin_btn"
                onClick={() => {
                  setLocalAuthErr(null);
                  clearAuthError();
                  signInWithGoogle().catch((err) => {
                    const msg = formatAuthError(err);
                    setLocalAuthErr(msg);
                    showToast(msg);
                  });
                }}
              >
                Entrar com Google
              </button>
            ))}
        </div>

        {!user && isFirebaseConfigured && (
          <p style={{ margin: '8px 0 0', fontSize: 11.5, color: 'var(--text-secondary)', zIndex: 2, maxWidth: 320, textAlign: 'center', lineHeight: 1.4 }}>
            Inicie sessão com Google para sincronizar subscrições, fila e progresso com o app Android em tempo real.
          </p>
        )}

        {visibleAuthError && (
          <div
            role="alert"
            style={{
              marginTop: 10,
              padding: '8px 12px',
              borderRadius: 10,
              border: '1px solid var(--live-red)',
              background: 'var(--surface)',
              color: 'var(--live-red)',
              fontSize: 11.5,
              lineHeight: 1.4,
              maxWidth: 360,
              textAlign: 'center',
              zIndex: 2,
            }}
            data-testid="profile_auth_error"
          >
            {visibleAuthError}
          </div>
        )}
      </section>

      {/* Android ProfileStatsRow (3 compact stat cards) */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)', gap: 6, marginBottom: 14 }}>
        <div className="android-stat-card">
          <div className="android-stat-val tabular">{totalFormatted}</div>
          <div className="android-stat-label">Total ouvido</div>
        </div>
        <div className="android-stat-card">
          <div className="android-stat-val tabular">{daysListened}</div>
          <div className="android-stat-label">Dias ouvidos</div>
        </div>
        <div className="android-stat-card">
          <div className="android-stat-val tabular">{state.likedEpisodeIds.length}</div>
          <div className="android-stat-label">Favoritos</div>
        </div>
      </div>

      {/* Weekly Listening Chart */}
      <section className="card" style={{ marginBottom: 14 }}>
        <h2 className="section-title" style={{ marginBottom: 14, fontSize: 15 }}>Escuta Semanal (min)</h2>
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(7, 1fr)', gap: 8, alignItems: 'end', height: 124 }}>
          {weeklyDays.map((day) => {
            const pct = Math.max(5, Math.round((day.minutes / maxMinutes) * 100));
            return (
              <div key={day.key} style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', gap: 6, height: '100%', justifyContent: 'flex-end' }}>
                <span style={{ fontSize: 10, color: 'var(--text-secondary)' }} className="tabular">
                  {day.minutes > 0 ? Math.round(day.minutes) : ''}
                </span>
                <div
                  style={{
                    width: '100%',
                    maxWidth: 26,
                    height: `${pct}%`,
                    background: day.minutes > 0 ? 'var(--primary)' : 'var(--outline-hairline)',
                    borderRadius: 6,
                  }}
                />
                <span style={{ fontSize: 11, fontWeight: 600, color: 'var(--text-secondary)' }}>{day.label}</span>
              </div>
            );
          })}
        </div>
      </section>

      {/* Bookmarks preview mirroring Android ProfileBookmarksSection */}
      <section className="card" style={{ marginBottom: 14, display: 'grid', gap: 8 }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
          <Bookmark size={17} color="var(--primary)" />
          <h2 className="section-title" style={{ fontSize: 14 }}>
            Marcadores &amp; Notas ({state.bookmarks.length})
          </h2>
        </div>
        {state.bookmarks.length === 0 ? (
          <p style={{ margin: 0, fontSize: 12, color: 'var(--text-secondary)', lineHeight: 1.45 }}>
            Guarde momentos no Player ou no detalhe do episódio para consultar e partilhar notas aqui.
          </p>
        ) : (
          state.bookmarks.slice(0, 3).map((bm) => (
            <div
              key={bm.id}
              style={{
                borderTop: '0.5px solid var(--outline-hairline)',
                paddingTop: 8,
                fontSize: 12,
              }}
            >
              <div style={{ fontWeight: 700 }} className="truncate-1">{bm.episodeTitle}</div>
              <div style={{ color: 'var(--text-secondary)', marginTop: 2 }}>{bm.note}</div>
            </div>
          ))
        )}
      </section>

      {/* Local BYOK Key Vault Status */}
      <section className="card" style={{ marginBottom: 14, display: 'grid', gap: 8 }}>
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 8 }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
            <KeyRound size={17} color="var(--ai)" />
            <h2 className="section-title" style={{ fontSize: 14 }}>Cofre BYOK (Local)</h2>
          </div>
          {vaultEncrypted && (
            <span
              className="chip"
              style={{ fontSize: 10.5, minHeight: 28, padding: '0 8px', color: 'var(--success)' }}
            >
              <ShieldCheck size={12} /> AES-GCM
            </span>
          )}
        </div>
        <div style={{ fontSize: 12, color: 'var(--text-secondary)', lineHeight: 1.4 }}>
          {configuredByokCount > 0
            ? `${configuredByokCount} de ${BYOK_PROVIDERS.length} chave(s) guardada(s) apenas localmente neste dispositivo. Nunca enviadas para o Firestore.`
            : 'Guardado apenas localmente neste dispositivo. Nenhuma chave configurada.'}
        </div>
        <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
          <button
            type="button"
            className="btn-secondary"
            onClick={() => onNavigate({ name: 'settings' })}
            data-testid="profile_manage_byok_btn"
          >
            Gerir chaves
          </button>
          {configuredByokCount > 0 && (
            <button
              type="button"
              className="btn-secondary"
              style={{ color: 'var(--live-red)' }}
              onClick={clearAllKeys}
              data-testid="profile_clear_byok_btn"
            >
              <Trash2 size={15} /> Limpar chaves
            </button>
          )}
        </div>
      </section>

      {/* Quick Tools & Cache */}
      <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 10, marginBottom: 14 }}>
        <button type="button" className="btn-secondary" onClick={() => setShowStorage(true)}>
          <HardDrive size={16} /> Armazenamento
        </button>
        <button
          type="button"
          className="btn-secondary"
          onClick={handleClearRssCache}
          data-testid="profile_clear_rss_cache_btn"
        >
          <Trash2 size={16} /> Limpar cache RSS
        </button>
        <button type="button" className="btn-secondary" onClick={() => onNavigate({ name: 'live_streams' })}>
          <Mic2 size={16} color="var(--live-red)" /> Sala ao vivo
        </button>
        <button type="button" className="btn-secondary" onClick={() => onNavigate({ name: 'ai_insights' })}>
          <Sparkles size={16} color="var(--ai)" /> IA Insights
        </button>
        <button
          type="button"
          className="btn-secondary"
          style={{ gridColumn: '1 / -1' }}
          onClick={() => onNavigate({ name: 'settings' })}
        >
          <Settings size={16} /> Definições &amp; BYOK
        </button>
      </div>

      {/* PWA Install Status */}
      <section className="card" style={{ display: 'flex', alignItems: 'center', gap: 10, fontSize: 12 }}>
        <Smartphone size={18} color={pwaInfo.standalone ? 'var(--success)' : 'var(--primary)'} />
        <div style={{ color: 'var(--text-secondary)', lineHeight: 1.4 }}>
          <strong style={{ color: 'var(--text-primary)' }}>
            {pwaInfo.standalone ? 'App instalada (PWA)' : 'Instalar no ecrã principal'}
          </strong>
          {!pwaInfo.standalone && (
            <div>
              {pwaInfo.isIosSafari
                ? 'No iPhone Safari: toque em Partilhar → Adicionar ao ecrã principal.'
                : 'Use o menu do navegador para instalar a LydraCast como app.'}
            </div>
          )}
        </div>
      </section>

      {showStorage && <StorageManagerModal onClose={() => setShowStorage(false)} />}
    </div>
  );
}
