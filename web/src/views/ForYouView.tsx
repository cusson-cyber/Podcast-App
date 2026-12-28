import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Globe } from 'lucide-react';
import { ForYouCard } from '../components/ForYouCard';
import type { ForYouDrawerMode } from '../components/ForYouCardInlineDrawer';
import {
  ForYouHeaderAndPills,
  ForYouModalsHost,
} from '../components/ForYouHeaderAndModals';
import { LYDRA_CATEGORIES } from '../data/curatedData';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import {
  buildForYouFeed,
  buildLocalAiHook,
  learnBoostSimilar,
  learnOnDislike,
  learnOnLike,
  learnOnProgress,
  learnOnSubscribe,
  loadBehaviorProfile,
  loadCategoryOrder,
  mergeOrderedCategories,
  saveCategoryOrder,
  type ForYouAiHook,
  type ForYouRecommendation,
} from '../services/forYouEngine';
import { generateForYouHook, searchExternalForYouEpisodes } from '../services/forYouExternalService';
import { readCachedSheetCatalog } from '../services/lydraSheetService';
import type { PodcastChannel, PodcastEpisode } from '../types/models';

interface ForYouViewProps {
  onOpenEpisode: (episode: PodcastEpisode) => void;
  onOpenChannel: (channel: PodcastChannel) => void;
  onOpenFullPlayer: () => void;
  onOpenSettings: () => void;
}

export function ForYouView({
  onOpenEpisode,
  onOpenChannel,
  onOpenFullPlayer,
  onOpenSettings,
}: ForYouViewProps) {
  const {
    state,
    setForYouFilter,
    setPlaybackPrefs,
    toggleQueue,
    toggleLike,
    toggleSubscribeChannel,
    addBookmark,
    mergeEpisodes,
    getEffectiveCategory,
    showToast,
  } = useAppState();
  const {
    currentItem,
    isPlaying,
    positionMs,
    durationMs,
    playEpisode,
    togglePlayPause,
    seekToMs,
    seekByMs,
    getSignalLevel,
  } = useAudioEngine();

  const feedListRef = useRef<HTMLDivElement | null>(null);
  const lastTrackedForYouEpRef = useRef<string | null>(null);

  const [profile, setProfile] = useState(() => loadBehaviorProfile());
  const [catOrder, setCatOrder] = useState<string[]>(() => loadCategoryOrder());
  const [refreshSalt, setRefreshSalt] = useState(0);
  const [visibleCount, setVisibleCount] = useState(12);

  const [externalEpisodes, setExternalEpisodes] = useState<PodcastEpisode[]>([]);
  const [isSearchingExternal, setIsSearchingExternal] = useState(false);
  const [externalError, setExternalError] = useState<string | null>(null);
  const [showNoticeBanner, setShowNoticeBanner] = useState(false);

  const [showFilters, setShowFilters] = useState(false);
  const [showCategoryPicker, setShowCategoryPicker] = useState(false);
  const [showQueueModal, setShowQueueModal] = useState(false);
  const [hookModalRec, setHookModalRec] = useState<ForYouRecommendation | null>(null);
  const [aiHooks, setAiHooks] = useState<Record<string, ForYouAiHook>>({});
  const [loadingHookId, setLoadingHookId] = useState<string | null>(null);
  const [quoteRec, setQuoteRec] = useState<ForYouRecommendation | null>(null);
  const [drawerState, setDrawerState] = useState<{ epId: string; mode: ForYouDrawerMode } | null>(
    null
  );

  const categories = useMemo(() => {
    const sheetCats = readCachedSheetCatalog()?.categories ?? [];
    return mergeOrderedCategories([...LYDRA_CATEGORIES, ...sheetCats], catOrder);
  }, [catOrder]);

  const subscribedKeys = useMemo(() => {
    const keys = new Set<string>();
    state.subscribedChannels.forEach((c) => {
      keys.add(c.id);
      if (c.feedUrl) keys.add(c.feedUrl);
    });
    return keys;
  }, [state.subscribedChannels]);

  const completedSet = useMemo(() => new Set(state.completedEpisodeIds), [state.completedEpisodeIds]);
  const likedSet = useMemo(() => new Set(state.likedEpisodeIds), [state.likedEpisodeIds]);

  const recommendations = useMemo(
    () =>
      buildForYouFeed({
        localEpisodes: state.episodes,
        externalEpisodes,
        subscribedKeys,
        completedIds: completedSet,
        likedIds: likedSet,
        profile,
        categoryFilter: state.forYouCategory,
        countryFilter: state.forYouCountry,
        languageFilter: state.forYouLanguage || 'Todas',
        durationFilter: state.forYouDuration,
        getEffectiveCategory,
        refreshSalt,
      }),
    [
      completedSet,
      externalEpisodes,
      getEffectiveCategory,
      likedSet,
      profile,
      refreshSalt,
      state.episodes,
      state.forYouCategory,
      state.forYouCountry,
      state.forYouDuration,
      state.forYouLanguage,
      subscribedKeys,
    ]
  );

  const runExternalSearch = useCallback(
    async (cat: string, country: string, lang: string, revealNotice = true) => {
      setIsSearchingExternal(true);
      setExternalError(null);
      if (revealNotice) setShowNoticeBanner(true);
      try {
        const res = await searchExternalForYouEpisodes({
          category: cat,
          country,
          language: lang || 'Todas',
          limit: 14,
        });
        setExternalEpisodes(res);
        if (res.length > 0) mergeEpisodes(res);
        else setExternalError('Nenhum episódio encontrado fora do catálogo para estes filtros.');
      } catch {
        setExternalError('Falha ao consultar diretórios externos.');
      } finally {
        setIsSearchingExternal(false);
      }
    },
    [mergeEpisodes]
  );

  useEffect(() => {
    const localMatches = recommendations.filter((r) => !r.isExternalSource).length;
    if (localMatches < 3 && externalEpisodes.length === 0 && !isSearchingExternal) {
      runExternalSearch(state.forYouCategory, state.forYouCountry, state.forYouLanguage || 'Todas', false);
    }
  }, [
    externalEpisodes.length,
    isSearchingExternal,
    recommendations,
    runExternalSearch,
    state.forYouCategory,
    state.forYouCountry,
    state.forYouLanguage,
  ]);

  useEffect(() => {
    if (!showNoticeBanner || isSearchingExternal) return undefined;
    const t = window.setTimeout(() => setShowNoticeBanner(false), 5000);
    return () => window.clearTimeout(t);
  }, [isSearchingExternal, showNoticeBanner]);

  useEffect(() => {
    const trackedId = lastTrackedForYouEpRef.current;
    if (!trackedId || !state.autoPlayNext || state.queue.length > 0) return;
    if (!completedSet.has(trackedId)) return;
    const idx = recommendations.findIndex((r) => r.episode.id === trackedId);
    if (idx >= 0 && idx + 1 < recommendations.length) {
      const nextRec = recommendations[idx + 1];
      lastTrackedForYouEpRef.current = nextRec.episode.id;
      const cardEl = feedListRef.current?.querySelector(`[data-episode-id="${nextRec.episode.id}"]`);
      cardEl?.scrollIntoView({ behavior: 'smooth', block: 'start' });
      playEpisode(nextRec.episode, 0).catch(() => undefined);
    }
  }, [completedSet, playEpisode, recommendations, state.autoPlayNext, state.queue.length]);

  const handleTogglePlay = (rec: ForYouRecommendation) => {
    const ep = rec.episode;
    const isCurrent = currentItem?.kind === 'episode' && currentItem.episode.id === ep.id;
    lastTrackedForYouEpRef.current = ep.id;
    if (isCurrent) {
      togglePlayPause();
      return;
    }
    mergeEpisodes([ep]);
    const saved = state.episodeProgress[ep.id] ?? 0;
    const total = ep.fullDurationMs || 1;
    setProfile((prev) => learnOnProgress(prev, ep, rec.category, saved / total));
    playEpisode(ep, saved).catch(() => showToast('Áudio indisponível neste browser.'));
  };

  const handleOpenHookModal = (rec: ForYouRecommendation) => {
    setHookModalRec(rec);
    const id = rec.episode.id;
    if (!aiHooks[id]) {
      setAiHooks((prev) => ({ ...prev, [id]: buildLocalAiHook(rec) }));
      setLoadingHookId(id);
      generateForYouHook(rec)
        .then((hook) => setAiHooks((prev) => ({ ...prev, [id]: hook })))
        .finally(() => setLoadingHookId((curr) => (curr === id ? null : curr)));
    }
  };

  const handleJumpToKeyMoment = (rec: ForYouRecommendation, ms: number) => {
    mergeEpisodes([rec.episode]);
    lastTrackedForYouEpRef.current = rec.episode.id;
    const isCurrent = currentItem?.kind === 'episode' && currentItem.episode.id === rec.episode.id;
    if (isCurrent) {
      seekToMs(ms);
      if (!isPlaying) togglePlayPause();
    } else {
      playEpisode(rec.episode, ms).catch(() => showToast('Áudio indisponível neste browser.'));
    }
  };

  const items = recommendations.slice(0, visibleCount);
  const activeEpId = currentItem?.kind === 'episode' ? currentItem.episode.id : null;
  const historyEpisodes = useMemo(
    () =>
      state.historyEpisodeIds
        .map((id) => state.episodes.find((e) => e.id === id))
        .filter((e): e is PodcastEpisode => Boolean(e)),
    [state.episodes, state.historyEpisodeIds]
  );

  return (
    <div className="foryou-root">
      <ForYouHeaderAndPills
        totalCount={recommendations.length}
        selectedCategory={state.forYouCategory}
        country={state.forYouCountry}
        language={state.forYouLanguage || 'Todas'}
        duration={state.forYouDuration}
        autoPlayNext={state.autoPlayNext}
        hasExternalActive={externalEpisodes.length > 0 || isSearchingExternal || Boolean(externalError)}
        isSearchingExternal={isSearchingExternal}
        externalError={externalError}
        externalCount={externalEpisodes.length}
        showNoticeBanner={showNoticeBanner}
        onToggleNoticeBanner={() => setShowNoticeBanner((v) => !v)}
        onRefresh={() => {
          setRefreshSalt((s) => s + 1);
          setVisibleCount(12);
          runExternalSearch(state.forYouCategory, state.forYouCountry, state.forYouLanguage || 'Todas', true);
          showToast('Recomendações atualizadas.');
        }}
        onToggleAutoplay={() => {
          const next = !state.autoPlayNext;
          setPlaybackPrefs({ autoPlayNext: next });
          showToast(next ? 'Autoplay ativado.' : 'Autoplay desativado.');
        }}
        onOpenSettings={onOpenSettings}
        onOpenCategoryPicker={() => setShowCategoryPicker(true)}
        onOpenFilters={() => setShowFilters(true)}
      />

      {items.length === 0 ? (
        <div className="card" style={{ textAlign: 'center', padding: 28 }}>
          <p style={{ margin: '0 0 12px', color: 'var(--text-secondary)', fontSize: 14 }}>
            {isSearchingExternal
              ? 'A aguardar episódios personalizados dos diretórios externos...'
              : 'Nenhum episódio corresponde aos filtros ativos.'}
          </p>
          <div style={{ display: 'flex', justifyContent: 'center', gap: 8, flexWrap: 'wrap' }}>
            <button
              type="button"
              className="btn-primary"
              onClick={() => runExternalSearch(state.forYouCategory, state.forYouCountry, state.forYouLanguage || 'Todas', true)}
            >
              <Globe size={15} /> Buscar fora do LydraCast
            </button>
            <button
              type="button"
              className="btn-secondary"
              onClick={() => {
                setExternalEpisodes([]);
                setForYouFilter('Todos', 'Todos', 'Todas', 'all');
              }}
            >
              Limpar filtros
            </button>
          </div>
        </div>
      ) : (
        <div ref={feedListRef} className="foryou-feed-list" data-testid="foryou_feed_list">
          {items.map((rec) => {
            const ep = rec.episode;
            const isSubscribed = subscribedKeys.has(ep.channelId) || (Boolean(ep.feedUrl) && subscribedKeys.has(ep.feedUrl));
            return (
              <ForYouCard
                key={ep.id}
                rec={rec}
                isCurrent={activeEpId === ep.id}
                isPlaying={isPlaying}
                positionMs={positionMs}
                durationMs={durationMs}
                savedPosMs={state.episodeProgress[ep.id] ?? 0}
                isLiked={likedSet.has(ep.id)}
                isQueued={state.queue.includes(ep.id)}
                isBookmarked={state.bookmarks.some((b) => b.episodeId === ep.id)}
                isSubscribed={isSubscribed}
                drawerMode={drawerState?.epId === ep.id ? drawerState.mode : null}
                getSignalLevel={getSignalLevel}
                onSeekToMs={seekToMs}
                onSeekByMs={seekByMs}
                onTogglePlayPause={() => handleTogglePlay(rec)}
                onOpenDescriptionHook={() => handleOpenHookModal(rec)}
                onOpenChannel={onOpenChannel}
                onOpenEpisode={(e) => {
                  mergeEpisodes([e]);
                  onOpenEpisode(e);
                }}
                onOpenFullPlayer={() => {
                  mergeEpisodes([ep]);
                  if (activeEpId !== ep.id) handleTogglePlay(rec);
                  onOpenFullPlayer();
                }}
                onOpenQueueSheet={() => setShowQueueModal(true)}
                onToggleQueue={() => {
                  mergeEpisodes([ep]);
                  toggleQueue(ep.id);
                }}
                onToggleLike={() => {
                  mergeEpisodes([ep]);
                  toggleLike(ep.id);
                  setProfile((p) => learnOnLike(p, ep, rec.category));
                }}
                onDislike={() => {
                  setProfile((p) => learnOnDislike(p, ep, rec.category));
                  showToast(`Menos episódios de "${ep.creatorName}".`);
                }}
                onToggleSubscribe={() => {
                  const ch: PodcastChannel = {
                    id: ep.channelId,
                    title: ep.creatorName,
                    author: ep.creatorName,
                    feedUrl: ep.feedUrl,
                    imageUrl: ep.creatorAvatar,
                    category: rec.category,
                    language: ep.language,
                    country: ep.country,
                  };
                  toggleSubscribeChannel(ch);
                  setProfile((p) => learnOnSubscribe(p, ch));
                }}
                onBookmark={() => {
                  mergeEpisodes([ep]);
                  addBookmark(ep, activeEpId === ep.id ? positionMs : state.episodeProgress[ep.id] ?? 0, 'Guardado de Para Você');
                }}
                onToggleDrawer={(mode) =>
                  setDrawerState((curr) => (curr && curr.epId === ep.id && curr.mode === mode ? null : { epId: ep.id, mode }))
                }
                onShare={() => setQuoteRec(rec)}
                onOpenSettings={onOpenSettings}
                onCloseDrawer={() => setDrawerState(null)}
              />
            );
          })}

          {recommendations.length > visibleCount && (
            <div className="foryou-load-more-snap">
              <button type="button" className="btn-secondary" onClick={() => setVisibleCount((c) => c + 10)}>
                Carregar mais episódios ({recommendations.length - visibleCount} restantes)
              </button>
            </div>
          )}
        </div>
      )}

      <ForYouModalsHost
        showCategoryPicker={showCategoryPicker}
        showFilters={showFilters}
        showQueueModal={showQueueModal}
        hookModalRec={hookModalRec}
        quoteRec={quoteRec}
        categories={categories}
        selectedCategory={state.forYouCategory}
        country={state.forYouCountry}
        language={state.forYouLanguage || 'Todas'}
        duration={state.forYouDuration}
        isUsingExternal={externalEpisodes.length > 0}
        items={items}
        activeEpId={activeEpId}
        historyEpisodes={historyEpisodes}
        aiHooks={aiHooks}
        loadingHookId={loadingHookId}
        isPlaying={isPlaying}
        positionMs={positionMs}
        episodeProgress={state.episodeProgress}
        onSelectCategory={(cat) => {
          setForYouFilter(state.forYouCountry, cat, state.forYouLanguage, state.forYouDuration);
          setExternalEpisodes([]);
          setVisibleCount(12);
        }}
        onReorderCategories={(ordered) => {
          setCatOrder(ordered);
          saveCategoryOrder(ordered);
        }}
        onApplyFilters={(country, category, language, duration) => {
          setForYouFilter(country, category, language, duration);
          setExternalEpisodes([]);
          setVisibleCount(12);
        }}
        onForceExternalSearch={() =>
          runExternalSearch(state.forYouCategory, state.forYouCountry, state.forYouLanguage || 'Todas', true)
        }
        onSelectRecommendation={(_idx, rec) => {
          feedListRef.current?.querySelector(`[data-episode-id="${rec.episode.id}"]`)?.scrollIntoView({ behavior: 'smooth', block: 'start' });
          handleTogglePlay(rec);
        }}
        onPlayHistoryEpisode={(ep) => playEpisode(ep, 0).catch(() => showToast('Áudio indisponível.'))}
        onJumpToKeyMoment={handleJumpToKeyMoment}
        onMoreLikeThis={(rec) => {
          setProfile((p) => learnBoostSimilar(p, rec.episode, rec.category));
          setRefreshSalt((s) => s + 1);
          showToast(`A priorizar mais episódios como "${rec.category}".`);
        }}
        onTogglePlay={handleTogglePlay}
        onOpenFullEpisode={(ep) => {
          mergeEpisodes([ep]);
          onOpenEpisode(ep);
        }}
        onCloseAll={(which) => {
          if (which === 'cat') setShowCategoryPicker(false);
          else if (which === 'filters') setShowFilters(false);
          else if (which === 'queue') setShowQueueModal(false);
          else if (which === 'hook') setHookModalRec(null);
          else setQuoteRec(null);
        }}
      />
    </div>
  );
}
