import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { LYDRA_CATEGORIES } from '../data/curatedData';
import { useAppState } from './appState';
import { MAX_HISTORY_ITEMS } from './appStateHelpers';
import { useAudioEngine } from './audioEngine';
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
} from './forYouEngine';
import { generateForYouHook, searchExternalForYouEpisodes } from './forYouExternalService';
import { readCachedSheetCatalog } from './lydraSheetService';
import { isShowMuted, muteShow, useMutedShows } from './mutedShowsStore';
import type { PodcastChannel, PodcastEpisode } from '../types/models';

const SPEED_STEPS = [0.8, 1, 1.25, 1.5, 1.75, 2];

export function useForYouController() {
  const {
    state,
    user,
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
  const audio = useAudioEngine();

  const uid = user?.uid ?? null;
  const { mutedShows, lastMutedEvent } = useMutedShows();
  const lastTrackedEpRef = useRef<string | null>(null);
  const autoPreparedInitialRef = useRef(false);

  const [profile, setProfile] = useState(() => loadBehaviorProfile(uid));
  const [catOrder, setCatOrder] = useState<string[]>(() => loadCategoryOrder(uid));
  const [refreshSalt, setRefreshSalt] = useState(0);
  const [visibleCount, setVisibleCount] = useState(14);
  const [activeIndex, setActiveIndex] = useState(0);

  const [externalEpisodes, setExternalEpisodes] = useState<PodcastEpisode[]>([]);
  const [isSearchingExternal, setIsSearchingExternal] = useState(false);
  const [externalError, setExternalError] = useState<string | null>(null);
  const [showNoticeBanner, setShowNoticeBanner] = useState(false);

  const [hookModalRec, setHookModalRec] = useState<ForYouRecommendation | null>(null);
  const [aiHooks, setAiHooks] = useState<Record<string, ForYouAiHook>>({});
  const [loadingHookId, setLoadingHookId] = useState<string | null>(null);

  // Isolate behavioral profile and transient recommendations whenever authenticated user changes.
  useEffect(() => {
    setProfile(loadBehaviorProfile(uid));
    setCatOrder(loadCategoryOrder(uid));
    setExternalEpisodes([]);
    setExternalError(null);
    setAiHooks({});
    setHookModalRec(null);
    setActiveIndex(0);
    autoPreparedInitialRef.current = false;
    lastTrackedEpRef.current = null;
  }, [uid]);

  const categories = useMemo(() => {
    const sheetCats = readCachedSheetCatalog()?.categories ?? [];
    return mergeOrderedCategories([...LYDRA_CATEGORIES, ...sheetCats], catOrder);
  }, [catOrder]);

  const completedSet = useMemo(() => new Set(state.completedEpisodeIds), [state.completedEpisodeIds]);
  const likedSet = useMemo(() => new Set(state.likedEpisodeIds), [state.likedEpisodeIds]);

  const recommendations = useMemo(
    () =>
      buildForYouFeed({
        localEpisodes: state.episodes,
        externalEpisodes,
        subscribedChannels: state.subscribedChannels,
        completedIds: completedSet,
        likedIds: likedSet,
        profile,
        categoryFilter: state.forYouCategory,
        countryFilter: state.forYouCountry,
        languageFilter: state.forYouLanguage || 'Todas',
        durationFilter: state.forYouDuration,
        getEffectiveCategory,
        refreshSalt,
      }).filter((rec) => !isShowMuted(rec.episode.feedUrl, rec.episode.creatorName, mutedShows)),
    [
      completedSet,
      externalEpisodes,
      getEffectiveCategory,
      likedSet,
      mutedShows,
      profile,
      refreshSalt,
      state.episodes,
      state.forYouCategory,
      state.forYouCountry,
      state.forYouDuration,
      state.forYouLanguage,
      state.subscribedChannels,
    ]
  );

  const items = useMemo(() => recommendations.slice(0, visibleCount), [recommendations, visibleCount]);
  const safeIndex = items.length === 0 ? 0 : Math.min(activeIndex, items.length - 1);
  const activeRec = items[safeIndex] ?? null;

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
        if (res.length === 0) {
          setExternalError('Nenhum episódio encontrado fora do catálogo para estes filtros.');
        }
      } catch {
        setExternalError('Falha ao consultar diretórios externos.');
      } finally {
        setIsSearchingExternal(false);
      }
    },
    []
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
    const t = window.setTimeout(() => setShowNoticeBanner(false), 4500);
    return () => window.clearTimeout(t);
  }, [isSearchingExternal, showNoticeBanner]);

  const activateEpisodeForRec = useCallback(
    (rec: ForYouRecommendation, startOverrideMs?: number) => {
      const ep = rec.episode;
      mergeEpisodes([ep]);
      lastTrackedEpRef.current = ep.id;
      const saved = startOverrideMs ?? state.episodeProgress[ep.id] ?? 0;
      const total = ep.fullDurationMs || 1;
      setProfile((prev) => learnOnProgress(prev, ep, rec.category, saved / total, uid));
      audio.playEpisode(ep, saved).catch(() => undefined);
    },
    [audio, mergeEpisodes, state.episodeProgress, uid]
  );

  useEffect(() => {
    if (autoPreparedInitialRef.current || items.length === 0) return;
    autoPreparedInitialRef.current = true;
    const curr = audio.currentItem;
    if (curr?.kind === 'episode') {
      const existingIdx = items.findIndex((r) => r.episode.id === curr.episode.id);
      if (existingIdx >= 0) {
        setActiveIndex(existingIdx);
        lastTrackedEpRef.current = curr.episode.id;
      }
      return;
    }
    if (!curr) activateEpisodeForRec(items[0]);
  }, [activateEpisodeForRec, audio.currentItem, items]);

  const handleSlideChange = useCallback(
    (nextIdx: number) => {
      if (items.length === 0) return;
      const clamped = Math.max(0, Math.min(items.length - 1, nextIdx));
      setActiveIndex(clamped);
      if (clamped >= visibleCount - 2 && recommendations.length > visibleCount) {
        setVisibleCount((v) => v + 10);
      }
      const nextRec = items[clamped];
      if (!nextRec) return;
      const isAlreadyLoaded =
        audio.currentItem?.kind === 'episode' && audio.currentItem.episode.id === nextRec.episode.id;
      if (!isAlreadyLoaded) activateEpisodeForRec(nextRec);
    },
    [activateEpisodeForRec, audio.currentItem, items, recommendations.length, visibleCount]
  );

  useEffect(() => {
    const trackedId = lastTrackedEpRef.current;
    if (!trackedId || !state.autoPlayNext || state.queue.length > 0 || !completedSet.has(trackedId)) return;
    const idx = items.findIndex((r) => r.episode.id === trackedId);
    if (idx >= 0 && idx + 1 < items.length) {
      setActiveIndex(idx + 1);
      activateEpisodeForRec(items[idx + 1], 0);
    }
  }, [activateEpisodeForRec, completedSet, items, state.autoPlayNext, state.queue.length]);

  const handleTogglePlay = (rec: ForYouRecommendation) => {
    const isCurrent =
      audio.currentItem?.kind === 'episode' && audio.currentItem.episode.id === rec.episode.id;
    if (isCurrent) {
      lastTrackedEpRef.current = rec.episode.id;
      audio.togglePlayPause();
    } else {
      activateEpisodeForRec(rec);
    }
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
    const idx = items.findIndex((r) => r.episode.id === rec.episode.id);
    if (idx >= 0) setActiveIndex(idx);
    const isCurrent =
      audio.currentItem?.kind === 'episode' && audio.currentItem.episode.id === rec.episode.id;
    if (isCurrent) {
      audio.seekToMs(ms);
      if (!audio.isPlaying) audio.togglePlayPause();
    } else {
      activateEpisodeForRec(rec, ms);
    }
  };

  const cycleSpeed = () => {
    const idx = SPEED_STEPS.findIndex((s) => Math.abs(s - audio.playbackSpeed) < 0.05);
    const next = SPEED_STEPS[(idx + 1) % SPEED_STEPS.length];
    audio.setPlaybackSpeed(next);
    setPlaybackPrefs({ playbackSpeed: next });
  };

  const historyEpisodes = useMemo(
    () =>
      Array.from(new Set(state.historyEpisodeIds))
        .slice(0, MAX_HISTORY_ITEMS)
        .map((id) => state.episodes.find((e) => e.id === id))
        .filter((e): e is PodcastEpisode => Boolean(e)),
    [state.episodes, state.historyEpisodeIds]
  );

  return {
    state,
    audio,
    mutedShows,
    lastMutedEvent,
    categories,
    recommendations,
    items,
    safeIndex,
    activeRec,
    likedSet,
    historyEpisodes,
    externalEpisodes,
    isSearchingExternal,
    externalError,
    showNoticeBanner,
    setShowNoticeBanner,
    hookModalRec,
    setHookModalRec,
    aiHooks,
    loadingHookId,
    setActiveIndex,
    setVisibleCount,
    setExternalEpisodes,
    setRefreshSalt,
    setCatOrder: (ordered: string[]) => {
      setCatOrder(ordered);
      saveCategoryOrder(ordered, uid);
    },
    runExternalSearch,
    activateEpisodeForRec,
    handleSlideChange,
    handleTogglePlay,
    handleOpenHookModal,
    handleJumpToKeyMoment,
    cycleSpeed,
    likeActive: (rec: ForYouRecommendation) => {
      mergeEpisodes([rec.episode]);
      toggleLike(rec.episode.id);
      setProfile((p) => learnOnLike(p, rec.episode, rec.category, uid));
    },
    dislikeActive: (rec: ForYouRecommendation) => {
      setProfile((p) => learnOnDislike(p, rec.episode, rec.category, uid));
      const targetFeed = rec.episode.feedUrl;
      const targetName = rec.episode.creatorName;
      const nextRec =
        items.find(
          (candidate, idx) =>
            idx > safeIndex &&
            candidate.episode.id !== rec.episode.id &&
            (candidate.episode.feedUrl !== targetFeed || !targetFeed) &&
            candidate.episode.creatorName.toLowerCase() !== targetName.toLowerCase()
        ) ??
        items.find(
          (candidate, idx) =>
            idx < safeIndex &&
            candidate.episode.id !== rec.episode.id &&
            (candidate.episode.feedUrl !== targetFeed || !targetFeed) &&
            candidate.episode.creatorName.toLowerCase() !== targetName.toLowerCase()
        );
      muteShow({
        name: targetName,
        feedUrl: targetFeed,
        artworkUrl: rec.episode.creatorAvatar,
      });
      if (nextRec) {
        const nextIdx = Math.max(0, Math.min(safeIndex, Math.max(0, items.length - 2)));
        setActiveIndex(nextIdx);
        const isCurrentLoaded =
          audio.currentItem?.kind === 'episode' && audio.currentItem.episode.id === rec.episode.id;
        if (isCurrentLoaded) activateEpisodeForRec(nextRec);
      }
    },
    subscribeActive: (rec: ForYouRecommendation) => {
      const e = rec.episode;
      const ch: PodcastChannel = {
        id: e.channelId,
        title: e.creatorName,
        author: e.creatorName,
        feedUrl: e.feedUrl,
        imageUrl: e.creatorAvatar,
        category: rec.category,
        language: e.language,
        country: e.country,
      };
      toggleSubscribeChannel(ch);
      setProfile((p) => learnOnSubscribe(p, ch, uid));
    },
    boostSimilar: (rec: ForYouRecommendation) => {
      setProfile((p) => learnBoostSimilar(p, rec.episode, rec.category, uid));
      setRefreshSalt((s) => s + 1);
      setActiveIndex(0);
      showToast(`A priorizar mais episódios como "${rec.category}".`);
    },
    setForYouFilter,
    setPlaybackPrefs,
    toggleQueue,
    addBookmark,
    mergeEpisodes,
    showToast,
  };
}
