import { useMemo, useState } from 'react';
import {
  BookmarkPlus,
  Check,
  Heart,
  ListPlus,
  Pause,
  Play,
  Plus,
  Settings,
  SlidersHorizontal,
  Sparkles,
} from 'lucide-react';
import { ForYouFiltersModal } from '../components/ForYouFiltersModal';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import type { ForYouDurationFilter, PodcastEpisode } from '../types/models';

interface ForYouViewProps {
  onOpenEpisode: (episode: PodcastEpisode) => void;
  onOpenSettings: () => void;
}

const DURATION_LABEL: Record<ForYouDurationFilter, string> = {
  all: 'Todas durações',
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

  const [visibleCount, setVisibleCount] = useState(10);
  const [showFilters, setShowFilters] = useState(false);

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

  const activeFilterCount =
    (state.forYouCountry !== 'Todos' ? 1 : 0) +
    (state.forYouCategory !== 'Todos' ? 1 : 0) +
    ((state.forYouLanguage || 'Todas') !== 'Todas' ? 1 : 0) +
    (state.forYouDuration !== 'all' ? 1 : 0);

  const items = filtered.slice(0, visibleCount);

  return (
    <div>
      {/* Compact Header */}
      <header className="page-header" style={{ marginBottom: 10 }}>
        <div>
          <h1 className="page-title">Para Você</h1>
          <p className="page-subtitle">
            {filtered.length} episódio{filtered.length === 1 ? '' : 's'} selecionados
          </p>
        </div>
        <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
          <button
            type="button"
            className={`quick-chip${activeFilterCount > 0 ? ' selected' : ''}`}
            onClick={() => setShowFilters(true)}
            data-testid="foryou_open_filters_btn"
          >
            <SlidersHorizontal size={15} />
            <span>Filtros{activeFilterCount > 0 ? ` (${activeFilterCount})` : ''}</span>
          </button>
          <button
            type="button"
            className="icon-btn-uniform"
            onClick={onOpenSettings}
            aria-label="Definições"
          >
            <Settings size={20} />
          </button>
        </div>
      </header>

      {/* Active Filter Summary Pills */}
      {activeFilterCount > 0 && (
        <div className="chip-row" style={{ marginBottom: 14 }}>
          {state.forYouCountry !== 'Todos' && (
            <button
              type="button"
              className="chip selected"
              onClick={() =>
                setForYouFilter('Todos', state.forYouCategory, state.forYouLanguage, state.forYouDuration)
              }
            >
              {state.forYouCountry} ×
            </button>
          )}
          {(state.forYouLanguage || 'Todas') !== 'Todas' && (
            <button
              type="button"
              className="chip selected"
              onClick={() =>
                setForYouFilter(state.forYouCountry, state.forYouCategory, 'Todas', state.forYouDuration)
              }
            >
              {state.forYouLanguage} ×
            </button>
          )}
          {state.forYouCategory !== 'Todos' && (
            <button
              type="button"
              className="chip selected"
              onClick={() =>
                setForYouFilter(state.forYouCountry, 'Todos', state.forYouLanguage, state.forYouDuration)
              }
            >
              {state.forYouCategory} ×
            </button>
          )}
          {state.forYouDuration !== 'all' && (
            <button
              type="button"
              className="chip selected"
              onClick={() =>
                setForYouFilter(state.forYouCountry, state.forYouCategory, state.forYouLanguage, 'all')
              }
            >
              {DURATION_LABEL[state.forYouDuration]} ×
            </button>
          )}
          <button
            type="button"
            className="chip"
            onClick={() => setForYouFilter('Todos', 'Todos', 'Todas', 'all')}
          >
            Limpar tudo
          </button>
        </div>
      )}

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
        <div style={{ display: 'grid', gap: 14 }}>
          {items.map((ep) => {
            const inQueue = state.queue.includes(ep.id);
            const liked = state.likedEpisodeIds.includes(ep.id);
            const isSubscribed =
              subscribedKeys.has(ep.channelId) || (Boolean(ep.feedUrl) && subscribedKeys.has(ep.feedUrl));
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
                <div className="foryou-card-ambient">
                  <img
                    src={ep.creatorAvatar || '/lydracast-icon.jpg'}
                    alt=""
                    aria-hidden="true"
                    className="foryou-card-bg"
                  />

                  {/* Main Card Content */}
                  <div style={{ flex: 1, minWidth: 0, display: 'grid', gap: 10, position: 'relative', zIndex: 2 }}>
                    <div style={{ display: 'flex', gap: 12, alignItems: 'flex-start' }}>
                      <img
                        src={ep.creatorAvatar || '/lydracast-icon.jpg'}
                        alt={ep.title}
                        style={{
                          width: 72,
                          height: 72,
                          borderRadius: 14,
                          objectFit: 'cover',
                          flexShrink: 0,
                          border: '1px solid var(--outline-hairline)',
                          background: 'var(--surface-elevated)',
                        }}
                        onError={(e) => {
                          e.currentTarget.src = '/lydracast-icon.jpg';
                        }}
                      />
                      <div style={{ flex: 1, minWidth: 0 }}>
                        <div style={{ fontSize: 11, fontWeight: 800, color: 'var(--primary)' }} className="truncate-1">
                          {effectiveCat} · {ep.country} · {ep.language}
                        </div>
                        <h3 style={{ margin: '3px 0', fontSize: 16, fontWeight: 900, lineHeight: 1.25 }}>
                          {ep.title}
                        </h3>
                        <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                          <span style={{ fontSize: 12, color: 'var(--text-secondary)' }} className="truncate-1">
                            {ep.creatorName} · {ep.fullDuration}
                          </span>
                          <button
                            type="button"
                            className={`quick-chip${isSubscribed ? ' selected' : ''}`}
                            style={{ height: 28, padding: '0 9px', fontSize: 11 }}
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
                      </div>
                    </div>

                    <p style={{ margin: 0, fontSize: 13, color: 'var(--text-secondary)', lineHeight: 1.45 }} className="truncate-2">
                      {ep.description}
                    </p>

                    {/* Manual Play Control & Inline Progress */}
                    <div style={{ display: 'grid', gap: 6 }}>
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
                        <span>{isEpPlaying ? 'Pausar' : savedPos > 0 ? 'Retomar' : 'Ouvir'}</span>
                      </button>
                      {pct > 0 && (
                        <div style={{ height: 3, borderRadius: 2, background: 'var(--outline-hairline)', overflow: 'hidden' }}>
                          <div style={{ height: '100%', width: `${pct}%`, background: 'var(--play)' }} />
                        </div>
                      )}
                    </div>
                  </div>

                  {/* Floating Vertical Action Rail */}
                  <div className="foryou-action-rail" onClick={(e) => e.stopPropagation()}>
                    <button
                      type="button"
                      className="touch-target"
                      onClick={() => toggleLike(ep.id)}
                      aria-label={liked ? 'Remover gosto' : 'Gostar'}
                      style={{ color: liked ? 'var(--live-red)' : 'var(--text-secondary)' }}
                    >
                      <Heart size={18} fill={liked ? 'currentColor' : 'none'} />
                    </button>
                    <button
                      type="button"
                      className="touch-target"
                      onClick={() => addBookmark(ep, savedPos, 'Guardado de Para Você')}
                      aria-label="Guardar marcador"
                      style={{ color: 'var(--text-secondary)' }}
                    >
                      <BookmarkPlus size={18} />
                    </button>
                    <button
                      type="button"
                      className="touch-target"
                      onClick={() => toggleQueue(ep.id)}
                      aria-label={inQueue ? 'Remover da fila' : 'Adicionar à fila'}
                      style={{ color: inQueue ? 'var(--primary)' : 'var(--text-secondary)' }}
                    >
                      {inQueue ? <Check size={18} /> : <ListPlus size={18} />}
                    </button>
                    <button
                      type="button"
                      className="touch-target"
                      onClick={() => onOpenEpisode(ep)}
                      aria-label="Detalhes e IA"
                      style={{ color: 'var(--ai)' }}
                    >
                      <Sparkles size={18} />
                    </button>
                  </div>
                </div>
              </article>
            );
          })}

          {filtered.length > visibleCount && (
            <button
              type="button"
              className="btn-secondary"
              onClick={() => setVisibleCount((c) => c + 10)}
            >
              Carregar mais episódios
            </button>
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
            setVisibleCount(10);
          }}
          onClose={() => setShowFilters(false)}
        />
      )}
    </div>
  );
}
