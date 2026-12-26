import { Compass, Play, Radio, Settings } from 'lucide-react';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import { formatDurationMs } from '../services/rssAndProxy';
import type { PodcastEpisode, TabId } from '../types/models';

interface HomeViewProps {
  onOpenEpisode: (episode: PodcastEpisode) => void;
  onNavigateTab: (tab: TabId) => void;
  onOpenSettings: () => void;
}

export function HomeView({ onOpenEpisode, onNavigateTab, onOpenSettings }: HomeViewProps) {
  const { state, getEffectiveCategory } = useAppState();
  const { playEpisode } = useAudioEngine();

  const continueEpisode =
    state.historyEpisodeIds
      .map((id) => state.episodes.find((ep) => ep.id === id))
      .find((ep): ep is PodcastEpisode => Boolean(ep && !state.completedEpisodeIds.includes(ep.id))) ??
    state.episodes[0];

  const continuePos = continueEpisode ? state.episodeProgress[continueEpisode.id] ?? 0 : 0;
  const continuePct =
    continueEpisode && continueEpisode.fullDurationMs > 0
      ? Math.min(100, (continuePos / continueEpisode.fullDurationMs) * 100)
      : 0;

  return (
    <div>
      <header className="page-header">
        <div>
          <h1 className="page-title">Lydra</h1>
          <p className="page-subtitle">Podcasts, rádio em direto e estudo pessoal</p>
        </div>
        <button
          type="button"
          className="icon-btn-uniform"
          onClick={onOpenSettings}
          aria-label="Abrir definições"
          data-testid="home_settings_btn"
        >
          <Settings size={20} />
        </button>
      </header>

      {/* Quick Actions */}
      <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 10, marginBottom: 16 }}>
        <button
          type="button"
          className="btn-secondary"
          onClick={() => onNavigateTab('radios')}
          style={{ justifyContent: 'flex-start' }}
          data-testid="home_quick_radios"
        >
          <Radio size={18} color="var(--live-red)" />
          <span className="truncate-1">Rádios em direto</span>
        </button>
        <button
          type="button"
          className="btn-secondary"
          onClick={() => onNavigateTab('foryou')}
          style={{ justifyContent: 'flex-start' }}
          data-testid="home_quick_foryou"
        >
          <Compass size={18} color="var(--primary)" />
          <span className="truncate-1">Explorar Para Você</span>
        </button>
      </div>

      {/* Continue Listening */}
      {continueEpisode && (
        <>
          <div className="section-label">Continuar a ouvir</div>
          <div
            className="card card-interactive"
            style={{ display: 'flex', gap: 14, alignItems: 'center', cursor: 'pointer' }}
            onClick={() => onOpenEpisode(continueEpisode)}
            data-testid="home_continue_card"
          >
            <img
              src={continueEpisode.creatorAvatar || '/icon.svg'}
              alt={continueEpisode.title}
              style={{
                width: 72,
                height: 72,
                borderRadius: 12,
                objectFit: 'cover',
                flexShrink: 0,
                background: 'var(--surface-elevated)',
              }}
              onError={(e) => {
                e.currentTarget.src = '/icon.svg';
              }}
            />
            <div style={{ flex: 1, minWidth: 0 }}>
              <div style={{ fontSize: 11, fontWeight: 700, color: 'var(--primary)' }} className="truncate-1">
                {getEffectiveCategory(continueEpisode.channelId, continueEpisode.topic)}
              </div>
              <div style={{ fontSize: 15, fontWeight: 800, marginTop: 2 }} className="truncate-2">
                {continueEpisode.title}
              </div>
              <div style={{ fontSize: 12, color: 'var(--text-secondary)', marginTop: 2 }} className="truncate-1">
                {continueEpisode.creatorName} · {formatDurationMs(continueEpisode.fullDurationMs)}
              </div>
              <div className="signal-bar" style={{ marginTop: 8 }}>
                <div
                  className="signal-bar-fill"
                  style={{ width: `${continuePct}%`, background: 'var(--primary)' }}
                />
              </div>
            </div>
            <button
              type="button"
              className="touch-target"
              aria-label="Reproduzir episódio"
              style={{
                borderRadius: 'var(--radius-full)',
                background: 'var(--primary)',
                color: '#ffffff',
                flexShrink: 0,
              }}
              onClick={(e) => {
                e.stopPropagation();
                playEpisode(continueEpisode, continuePos);
              }}
            >
              <Play size={20} />
            </button>
          </div>
        </>
      )}

      {/* Subscribed Channels */}
      {state.subscribedChannels.length > 0 && (
        <>
          <div className="section-header">
            <h2 className="section-title">Canais subscritos</h2>
            <button
              type="button"
              style={{ fontSize: 12, fontWeight: 700, color: 'var(--primary)', minHeight: 48 }}
              onClick={() => onNavigateTab('library')}
            >
              Gerir
            </button>
          </div>
          <div className="h-carousel">
            {state.subscribedChannels.map((ch) => (
              <div key={ch.id} className="h-carousel-card" style={{ width: 156 }}>
                <img
                  src={ch.imageUrl || '/icon.svg'}
                  alt={ch.title}
                  style={{ width: '100%', aspectRatio: '1', borderRadius: 10, objectFit: 'cover' }}
                  onError={(e) => {
                    e.currentTarget.src = '/icon.svg';
                  }}
                />
                <div style={{ fontSize: 13, fontWeight: 700 }} className="truncate-1">
                  {ch.title}
                </div>
                <div style={{ fontSize: 11, color: 'var(--text-secondary)' }} className="truncate-1">
                  {getEffectiveCategory(ch.id, ch.category)}
                </div>
              </div>
            ))}
          </div>
        </>
      )}

      {/* Recent Episodes */}
      <div className="section-header">
        <h2 className="section-title">Episódios recentes</h2>
      </div>
      <div style={{ display: 'grid', gap: 10 }}>
        {state.episodes.slice(0, 12).map((ep) => (
          <article
            key={ep.id}
            className="card card-interactive"
            style={{ display: 'flex', gap: 12, alignItems: 'center', cursor: 'pointer' }}
            onClick={() => onOpenEpisode(ep)}
            data-testid={`home_ep_${ep.id}`}
          >
            <img
              src={ep.creatorAvatar || '/icon.svg'}
              alt={ep.title}
              style={{ width: 56, height: 56, borderRadius: 10, objectFit: 'cover', flexShrink: 0 }}
              onError={(e) => {
                e.currentTarget.src = '/icon.svg';
              }}
            />
            <div style={{ flex: 1, minWidth: 0 }}>
              <div style={{ fontSize: 14, fontWeight: 700 }} className="truncate-1">
                {ep.title}
              </div>
              <div style={{ fontSize: 12, color: 'var(--text-secondary)', marginTop: 2 }} className="truncate-1">
                {ep.creatorName} · {ep.country} · {ep.fullDuration}
              </div>
            </div>
            <button
              type="button"
              className="touch-target"
              aria-label={`Reproduzir ${ep.title}`}
              style={{ color: 'var(--primary)' }}
              onClick={(e) => {
                e.stopPropagation();
                playEpisode(ep, state.episodeProgress[ep.id] ?? 0);
              }}
            >
              <Play size={20} />
            </button>
          </article>
        ))}
      </div>
    </div>
  );
}
