import { useMemo, useState } from 'react';
import {
  Bookmark,
  Cloud,
  HardDrive,
  LogOut,
  Mic2,
  Settings,
  Sparkles,
  User as UserIcon,
} from 'lucide-react';
import { StorageManagerModal } from '../components/StorageManagerModal';
import { useAppState } from '../services/appState';
import { isFirebaseConfigured, signInWithGoogle, signOutAccount } from '../services/firebaseClient';
import type { AppScreen } from '../types/models';

interface ProfileViewProps {
  onNavigate: (screen: AppScreen) => void;
}

export function ProfileView({ onNavigate }: ProfileViewProps) {
  const { state, user, syncStatus, syncNow, showToast } = useAppState();
  const [showStorage, setShowStorage] = useState(false);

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
            marginTop: 2,
            fontSize: 11,
            color: 'var(--text-secondary)',
            display: 'inline-flex',
            alignItems: 'center',
            gap: 5,
            zIndex: 2,
          }}
        >
          <Cloud size={12} /> {syncStatus}
          {user?.email ? ` · ${user.email}` : ''}
        </div>

        {topTopics[0] && (
          <div className="profile-top-tag truncate-1">
            MAIS OUVIDO: {topTopics[0][0].toUpperCase()}
          </div>
        )}

        {isFirebaseConfigured && (
          <div style={{ display: 'flex', gap: 8, marginTop: 12, zIndex: 2 }}>
            {user ? (
              <>
                <button type="button" className="quick-chip coral" onClick={() => syncNow()}>
                  Sincronizar
                </button>
                <button type="button" className="quick-chip" onClick={() => signOutAccount()}>
                  <LogOut size={14} /> Sair
                </button>
              </>
            ) : (
              <button
                type="button"
                className="btn-primary"
                style={{ minHeight: 42, fontSize: 13, borderRadius: 12 }}
                onClick={() =>
                  signInWithGoogle().catch((err) =>
                    showToast(err instanceof Error ? err.message : 'Falha no login Google.')
                  )
                }
              >
                Entrar com Google
              </button>
            )}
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

      {/* Quick Tools */}
      <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 10 }}>
        <button type="button" className="btn-secondary" onClick={() => setShowStorage(true)}>
          <HardDrive size={16} /> Armazenamento
        </button>
        <button type="button" className="btn-secondary" onClick={() => onNavigate({ name: 'live_streams' })}>
          <Mic2 size={16} color="var(--live-red)" /> Sala ao vivo
        </button>
        <button type="button" className="btn-secondary" onClick={() => onNavigate({ name: 'ai_insights' })}>
          <Sparkles size={16} color="var(--ai)" /> IA Insights
        </button>
        <button type="button" className="btn-secondary" onClick={() => onNavigate({ name: 'settings' })}>
          <Settings size={16} /> Definições &amp; BYOK
        </button>
      </div>

      {showStorage && <StorageManagerModal onClose={() => setShowStorage(false)} />}
    </div>
  );
}
