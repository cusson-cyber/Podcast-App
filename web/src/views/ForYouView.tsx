import { useMemo, useState } from 'react';
import {
  BookmarkPlus,
  BookOpen,
  Check,
  ChevronDown,
  Filter,
  Heart,
  ListPlus,
  Pause,
  Play,
  Plus,
  Settings,
  SlidersHorizontal,
  Sparkles,
} from 'lucide-react';
import {
  ForYouCardInlineDrawer,
  type ForYouDrawerMode,
} from '../components/ForYouCardInlineDrawer';
import { ForYouFiltersModal } from '../components/ForYouFiltersModal';
import { PodcastArtwork } from '../components/PodcastArtwork';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import type { ForYouDurationFilter, PodcastEpisode } from '../types/models';

interface ForYouViewProps {
  onOpenEpisode: (episode: PodcastEpisode) => void;
  onOpenSettings: () => void;
}

const DURATION_LABEL: Record<ForYouDurationFilter, string> = {
  all: 'Duração',
  short: '< 15m',
  medium: '15–45m',
  long: '45m+',
};

function matchesDuration(durationMs: number, filter: ForYouDurationFilter): boolean {
  if (filter === 'all') return true;
  if (!durationMs || durationMs <= 0) return filter === 'medium';
  const min = durationMs / 60000;
  if (filter === 'short') return min < 15;
  if (filter === 'medium') return min >= 15 && min <= 45;
  return min > 45;
}

export function ForYouView({ onOpenEpisode, onOpenSettings }: ForYouViewProps) {
  const {
    state,
    setForYouFilter,
    toggleQueue,
    toggleLike,
    toggleSubscribeChannel,
    addBookmark,
    getEffectiveCategory,
    showToast,
  } = useAppState();
  const { currentItem, isPlaying, positionMs, durationMs, playEpisode, togglePlayPause } =
    useAudioEngine();

  const [visibleCount, setVisibleCount] = useState(12);
  const [showFilters, setShowFilters] = useState(false);
  const [drawerState, setDrawerState] = useState<{ epId: string; mode: ForYouDrawerMode } | null>(
    null
  );

  const toggleCardDrawer = (epId: string, mode: ForYouDrawerMode) => {
    setDrawerState((curr) =>
      curr && curr.epId === epId && curr.mode === mode ? null : { epId, mode }
    );
  };

  const subscribedKeys = useMemo(() => {
    const keys = new Set<string>();
    state.subscribedChannels.forEach((c) => {
      keys.add(c.id);
      if (c.feedUrl) keys.add(c.feedUrl);
    });
    return keys;
  }, [state.subscribedChannels]);

  const filtered = useMemo(() => {
    return state.episodes.filter((ep) => {
      const effectiveCat = getEffectiveCategory(ep.channelId, ep.topic);
      const matchCountry =
        state.forYouCountry === 'Todos' ||
        ep.country.toLowerCase() === state.forYouCountry.toLowerCase();
      const matchCat =
        state.forYouCategory === 'Todos' ||
        effectiveCat.toLowerCase() === state.forYouCategory.toLowerCase();
      const matchLang =
        !state.forYouLanguage ||
        state.forYouLanguage === 'Todas' ||
        ep.language.toUpperCase() === state.forYouLanguage.toUpperCase();
      const matchDur = matchesDuration(ep.fullDurationMs, state.forYouDuration);
      return matchCountry && matchCat && matchLang && matchDur;
    });
  }, [
    getEffectiveCategory,
    state.episodes,
    state.forYouCategory,
    state.forYouCountry,
    state.forYouDuration,
    state.forYouLanguage,
  ]);

  const hasCustomFilters =
    state.forYouCountry !== 'Todos' ||
    (state.forYouLanguage || 'Todas') !== 'Todas' ||
    state.forYouDuration !== 'all';
  const hasCategoryFilter = state.forYouCategory !== 'Todos';

  const items = filtered.slice(0, visibleCount);

  return (
    <div className="foryou-root">
      {/* Android-style Compact Header + Dual Pill Filter Row */}
      <header className="page-header" style={{ marginBottom: 0, flexShrink: 0 }}>
        <div>
          <h1 className="page-title">Para Você</h1>
          <p className="page-subtitle" style={{ fontSize: 12 }}>
            {filtered.length} episódio{filtered.length === 1 ? '' : 's'}
          </p>
        </div>
        <button
          type="button"
          className="icon-btn-uniform"
          onClick={onOpenSettings}
          aria-label="Definições"
        >
          <Settings size={20} />
        </button>
      </header>

      <div className="foryou-pill-pair" style={{ flexShrink: 0 }}>
        <button
          type="button"
          className={`foryou-pill-btn${hasCategoryFilter ? ' active' : ''}`}
          onClick={() => setShowFilters(true)}
          data-testid="foryou_all_categories_btn"
        >
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: 6, minWidth: 0 }}>
            <Filter size={14} />
            <span className="truncate-1">
              {hasCategoryFilter ? state.forYouCategory : 'Todas categorias'}
            </span>
          </span>
          <ChevronDown size={15} />
        </button>
        <button
          type="button"
          className={`foryou-pill-btn${hasCustomFilters ? ' active' : ''}`}
          onClick={() => setShowFilters(true)}
          data-testid="foryou_open_filters_btn"
        >
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: 6, minWidth: 0 }}>
            <SlidersHorizontal size={14} />
            <span className="truncate-1">
              {hasCustomFilters
                ? [
                    state.forYouCountry !== 'Todos' ? state.forYouCountry : null,
                    (state.forYouLanguage || 'Todas') !== 'Todas' ? state.forYouLanguage : null,
                    state.forYouDuration !== 'all' ? DURATION_LABEL[state.forYouDuration] : null,
                  ]
                    .filter(Boolean)
                    .join(' · ')
                : 'Filtros'}
            </span>
          </span>
          <ChevronDown size={15} />
        </button>
      </div>

      {items.length === 0 ? (
        <div className="card" style={{ textAlign: 'center', padding: 28 }}>
          <p style={{ margin: '0 0 12px', color: 'var(--text-secondary)', fontSize: 14 }}>
            Nenhum episódio corresponde aos filtros ativos.
          </p>
          <button
            type="button"
            className="btn-secondary"
            onClick={() => setForYouFilter('Todos', 'Todos', 'Todas', 'all')}
          >
            Limpar filtros
          </button>
        </div>
      ) : (
        <div className="foryou-feed-list" data-testid="foryou_feed_list">
          {items.map((ep) => {
            const inQueue = state.queue.includes(ep.id);
            const liked = state.likedEpisodeIds.includes(ep.id);
            const isSubscribed =
              subscribedKeys.has(ep.channelId) ||
              (Boolean(ep.feedUrl) && subscribedKeys.has(ep.feedUrl));
            const effectiveCat = getEffectiveCategory(ep.channelId, ep.topic);
            const isCurrent = currentItem?.kind === 'episode' && currentItem.episode.id === ep.id;
            const isEpPlaying = isCurrent && isPlaying;
            const savedPos = isCurrent ? positionMs : state.episodeProgress[ep.id] ?? 0;
            const totalMs = (isCurrent ? durationMs : 0) || ep.fullDurationMs || 1;
            const pct = Math.min(100, Math.round((savedPos / totalMs) * 100));

            return (
              <article
                key={ep.id}
                className="foryou-card"
                style={{ cursor: 'pointer', borderColor: isCurrent ? 'var(--primary)' : undefined }}
                onClick={() => onOpenEpisode(ep)}
                data-testid={`foryou_card_${ep.id}`}
              >
                <PodcastArtwork
                  src={ep.creatorAvatar}
                  alt=""
                  title={ep.creatorName}
                  author={ep.creatorName}
                  feedUrl={ep.feedUrl}
                  ariaHidden
                  className="foryou-card-bg"
                />
                <div className="foryou-snap-scrim" aria-hidden="true" />

                <div className="foryou-snap-body">
                  {/* Left / Main TikTok-Style Card Content */}
                  <div className="foryou-snap-main">
                    <div className="foryou-snap-toprow">
                      <span
                        className="chip"
                        style={{
                          minHeight: 28,
                          padding: '0 10px',
                          fontSize: 11,
                          fontWeight: 800,
                          color: 'var(--primary)',
                        }}
                      >
                        {effectiveCat} · {ep.country}
                      </span>
                      <button
                        type="button"
                        className={`quick-chip${isSubscribed ? ' selected' : ''}`}
                        style={{ height: 32, padding: '0 10px', fontSize: 11 }}
                        onClick={(e) => {
                          e.stopPropagation();
                          toggleSubscribeChannel({
                            id: ep.channelId,
                            title: ep.creatorName,
                            author: ep.creatorName,
                            feedUrl: ep.feedUrl,
                            imageUrl: ep.creatorAvatar,
                            category: effectiveCat,
                            language: ep.language,
                            country: ep.country,
                          });
                        }}
                      >
                        {isSubscribed ? <Check size={12} /> : <Plus size={12} />}
                        <span>{isSubscribed ? 'Subscrito' : 'Seguir'}</span>
                      </button>
                    </div>

                    <div className="foryou-snap-center">
                      <PodcastArtwork
                        src={ep.creatorAvatar}
                        alt={ep.title}
                        title={ep.creatorName}
                        author={ep.creatorName}
                        feedUrl={ep.feedUrl}
                        className="foryou-card-art"
                      />
                      <div style={{ minWidth: 0, display: 'grid', gap: 5 }}>
                        <h3 style={{ margin: 0, fontSize: 16, fontWeight: 900, lineHeight: 1.25 }} className="truncate-2">
                          {ep.title}
                        </h3>
                        <div style={{ fontSize: 12, fontWeight: 700, color: 'var(--text-secondary)' }} className="truncate-1">
                          {ep.creatorName} · {ep.fullDuration} · {ep.language}
                        </div>
                        <p style={{ margin: 0, fontSize: 13, color: 'var(--text-secondary)', lineHeight: 1.42 }} className="truncate-2">
                          {ep.description}
                        </p>
                      </div>
                    </div>

                    {/* Manual Play Control + Inline Progress Bar */}
                    <div className="foryou-snap-footer">
                      <button
                        type="button"
                        className="btn-primary"
                        onClick={(e) => {
                          e.stopPropagation();
                          if (isCurrent) togglePlayPause();
                          else playEpisode(ep, savedPos).catch(() => showToast('Áudio indisponível neste browser.'));
                        }}
                        data-testid={`foryou_play_${ep.id}`}
                      >
                        {isEpPlaying ? <Pause size={16} /> : <Play size={16} />}
                        <span>{isEpPlaying ? 'Pausar' : savedPos > 0 ? 'Retomar' : 'Ouvir episódio'}</span>
                      </button>
                      {pct > 0 && (
                        <div style={{ height: 3, borderRadius: 2, background: 'var(--outline-hairline)', overflow: 'hidden' }}>
                          <div style={{ height: '100%', width: `${pct}%`, background: 'var(--play)' }} />
                        </div>
                      )}
                    </div>
                  </div>

                  {/* Floating Vertical Action Pills */}
                  <div className="foryou-floating-rail" onClick={(e) => e.stopPropagation()}>
                    <button
                      type="button"
                      className="touch-target"
                      onClick={() => toggleLike(ep.id)}
                      aria-label={liked ? 'Remover gosto' : 'Gostar'}
                      style={{ color: liked ? 'var(--live-red)' : 'var(--text-secondary)' }}
                    >
                      <Heart size={19} fill={liked ? 'currentColor' : 'none'} />
                    </button>
                    <button
                      type="button"
                      className="touch-target"
                      onClick={() => addBookmark(ep, savedPos, 'Guardado de Para Você')}
                      aria-label="Guardar marcador"
                      style={{ color: 'var(--text-secondary)' }}
                    >
                      <BookmarkPlus size={19} />
                    </button>
                    <button
                      type="button"
                      className="touch-target"
                      onClick={() => toggleQueue(ep.id)}
                      aria-label={inQueue ? 'Remover da fila' : 'Adicionar à fila'}
                      style={{ color: inQueue ? 'var(--primary)' : 'var(--text-secondary)' }}
                    >
                      {inQueue ? <Check size={19} /> : <ListPlus size={19} />}
                    </button>
                    <button
                      type="button"
                      className="touch-target"
                      onClick={() => toggleCardDrawer(ep.id, 'chapters')}
                      aria-label="Capítulos e transcrição"
                      style={{
                        color:
                          drawerState?.epId === ep.id && drawerState.mode !== 'summary'
                            ? 'var(--primary)'
                            : 'var(--text-secondary)',
                      }}
                    >
                      <BookOpen size={19} />
                    </button>
                    <button
                      type="button"
                      className="touch-target"
                      onClick={() => toggleCardDrawer(ep.id, 'summary')}
                      aria-label="Resumo IA"
                      style={{
                        color:
                          drawerState?.epId === ep.id && drawerState.mode === 'summary'
                            ? 'var(--primary)'
                            : 'var(--ai)',
                      }}
                    >
                      <Sparkles size={19} />
                    </button>
                  </div>
                </div>

                {drawerState?.epId === ep.id && (
                  <div className="foryou-inline-drawer-wrap" onClick={(e) => e.stopPropagation()}>
                    <ForYouCardInlineDrawer
                      episode={ep}
                      initialMode={drawerState.mode}
                      onClose={() => setDrawerState(null)}
                      onOpenEpisode={onOpenEpisode}
                      onOpenSettings={onOpenSettings}
                    />
                  </div>
                )}
              </article>
            );
          })}

          {filtered.length > visibleCount && (
            <div className="foryou-load-more-snap">
              <button
                type="button"
                className="btn-secondary"
                onClick={() => setVisibleCount((c) => c + 10)}
              >
                Carregar mais episódios ({filtered.length - visibleCount} restantes)
              </button>
            </div>
          )}
        </div>
      )}

      {showFilters && (
        <ForYouFiltersModal
          country={state.forYouCountry}
          category={state.forYouCategory}
          language={state.forYouLanguage || 'Todas'}
          duration={state.forYouDuration}
          onApply={(country, category, language, duration) => {
            setForYouFilter(country, category, language, duration);
            setVisibleCount(12);
          }}
          onClose={() => setShowFilters(false)}
        />
      )}
    </div>
  );
}
