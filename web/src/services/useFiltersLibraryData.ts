import { useMemo } from 'react';
import type { PodcastEpisode } from '../types/models';
import type { LocalPersistedState } from './appStateHelpers';
import type { OfflineAudioMeta } from './offlineStore';
import { isEpisodeFromSubscribedChannel } from './subscriptionMatch';

export function useFiltersLibraryData(
  state: LocalPersistedState,
  downloadedMap: Record<string, OfflineAudioMeta>,
  searchQuery: string,
  selectedSection: string | null
) {
  const completedSet = useMemo(() => new Set(state.completedEpisodeIds), [state.completedEpisodeIds]);
  const archivedSet = useMemo(() => new Set(state.archivedEpisodeIds), [state.archivedEpisodeIds]);
  const savedSet = useMemo(() => new Set(state.savedEpisodeIds), [state.savedEpisodeIds]);
  const likedSet = useMemo(() => new Set(state.likedEpisodeIds), [state.likedEpisodeIds]);
  const queueSet = useMemo(() => new Set(state.queue), [state.queue]);

  const query = searchQuery.trim().toLowerCase();
  const matchesQuery = (ep: PodcastEpisode) =>
    !query ||
    ep.title.toLowerCase().includes(query) ||
    ep.creatorName.toLowerCase().includes(query) ||
    ep.topic.toLowerCase().includes(query);

  const subscribedEpisodes = useMemo(
    () => state.episodes.filter((ep) => isEpisodeFromSubscribedChannel(state.subscribedChannels, ep)),
    [state.episodes, state.subscribedChannels]
  );

  const inboxCount = useMemo(
    () => subscribedEpisodes.filter((ep) => !archivedSet.has(ep.id) && !completedSet.has(ep.id)).length,
    [archivedSet, completedSet, subscribedEpisodes]
  );

  const continueListening = useMemo(
    () =>
      state.episodes.filter(
        (ep) => (state.episodeProgress[ep.id] || 0) > 0 && !completedSet.has(ep.id)
      ),
    [completedSet, state.episodeProgress, state.episodes]
  );

  const historyEpisodes = useMemo(() => {
    const byId = new Map(state.episodes.map((e) => [e.id, e]));
    return state.historyEpisodeIds
      .map((id) => byId.get(id))
      .filter((ep): ep is PodcastEpisode => Boolean(ep));
  }, [state.episodes, state.historyEpisodeIds]);

  const likedEpisodes = useMemo(
    () => state.episodes.filter((ep) => likedSet.has(ep.id)),
    [likedSet, state.episodes]
  );

  const savedEpisodes = useMemo(
    () => state.episodes.filter((ep) => savedSet.has(ep.id) || Boolean(downloadedMap[ep.id])),
    [downloadedMap, savedSet, state.episodes]
  );

  const recentSubscribed = useMemo(() => {
    const cutoff = Date.now() - 48 * 3600_000;
    return subscribedEpisodes.filter((ep) => {
      if (!ep.publishedAt) return !completedSet.has(ep.id);
      const parsed = Date.parse(ep.publishedAt);
      return Number.isFinite(parsed) ? parsed >= cutoff : !completedSet.has(ep.id);
    });
  }, [completedSet, subscribedEpisodes]);

  const heardYesterday = useMemo(() => {
    const yesterdayKey = new Date(Date.now() - 86_400_000).toISOString().slice(0, 10);
    return state.episodes.filter((ep) => {
      const ts = state.episodePlayedAt[ep.id];
      return ts ? new Date(ts).toISOString().slice(0, 10) === yesterdayKey : false;
    });
  }, [state.episodePlayedAt, state.episodes]);

  const downloadedEpisodes = useMemo(
    () => state.episodes.filter((ep) => Boolean(downloadedMap[ep.id])),
    [downloadedMap, state.episodes]
  );

  const recommendationsForYou = useMemo(
    () =>
      subscribedEpisodes
        .filter((ep) => !completedSet.has(ep.id) && !archivedSet.has(ep.id))
        .slice(0, 6),
    [archivedSet, completedSet, subscribedEpisodes]
  );

  const totalBytes = useMemo(
    () => Object.values(downloadedMap).reduce((sum, meta) => sum + (meta.sizeBytes || 0), 0),
    [downloadedMap]
  );

  const weeklyMinutes = useMemo(() => {
    let total = 0;
    for (let i = 0; i < 7; i += 1) {
      const dayKey = new Date(Date.now() - i * 86_400_000).toISOString().slice(0, 10);
      total += state.listeningStats.dailyListeningMinutes[dayKey] || 0;
    }
    return Math.round(total);
  }, [state.listeningStats.dailyListeningMinutes]);

  const weeklyEpisodesCount = useMemo(() => {
    const cutoff = Date.now() - 7 * 86_400_000;
    const recentTs = Object.values(state.episodePlayedAt).filter((ts) => ts >= cutoff).length;
    return Math.max(recentTs, state.historyEpisodeIds.length);
  }, [state.episodePlayedAt, state.historyEpisodeIds.length]);

  const lastResumeEp = useMemo(() => {
    if (state.activeEpisodeId) {
      const active = state.episodes.find((e) => e.id === state.activeEpisodeId);
      if (active && !completedSet.has(active.id)) return active;
    }
    return continueListening[0] ?? null;
  }, [completedSet, continueListening, state.activeEpisodeId, state.episodes]);

  const filteredChannels = useMemo(
    () =>
      state.subscribedChannels.filter(
        (ch) => !query || ch.title.toLowerCase().includes(query) || ch.author.toLowerCase().includes(query)
      ),
    [query, state.subscribedChannels]
  );

  const sectionEpisodes = useMemo(() => {
    const raw =
      selectedSection === 'Continuar'
        ? continueListening
        : selectedSection === 'Histórico'
          ? historyEpisodes
          : selectedSection === 'Favoritos'
            ? likedEpisodes
            : selectedSection === 'Salvos'
              ? savedEpisodes
              : selectedSection === 'Novidades'
                ? recentSubscribed
                : selectedSection === 'Ontem'
                  ? heardYesterday
                  : selectedSection === 'Downloads'
                    ? downloadedEpisodes
                    : selectedSection === 'Para Você'
                      ? recommendationsForYou
                      : [];
    return raw.filter(matchesQuery);
  }, [
    continueListening,
    downloadedEpisodes,
    heardYesterday,
    historyEpisodes,
    likedEpisodes,
    query,
    recentSubscribed,
    recommendationsForYou,
    savedEpisodes,
    selectedSection,
  ]);

  return {
    completedSet,
    archivedSet,
    savedSet,
    queueSet,
    subscribedEpisodes,
    inboxCount,
    continueListening,
    historyEpisodes,
    likedEpisodes,
    savedEpisodes,
    recentSubscribed,
    heardYesterday,
    downloadedEpisodes,
    recommendationsForYou,
    totalBytes,
    weeklyMinutes,
    weeklyEpisodesCount,
    lastResumeEp,
    filteredChannels,
    filteredRecommendations: recommendationsForYou.filter(matchesQuery),
    filteredDownloaded: downloadedEpisodes.filter(matchesQuery),
    filteredRecentEpisodes: state.episodes.filter(matchesQuery).slice(0, 10),
    sectionEpisodes,
  };
}
