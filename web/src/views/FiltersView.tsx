import { useEffect, useMemo, useRef, useState } from 'react';
import { FiltersDailyBriefingCard } from '../components/FiltersDailyBriefingCard';
import { EmptyLibraryState, FiltersEpisodeRow } from '../components/FiltersEpisodeRow';
import {
  FiltersHeaderSection,
  FiltersLiveAndResumeCards,
} from '../components/FiltersHeaderAndQuickCards';
import {
  CoreLibraryCardsGrid,
  DownloadsStorageSummaryBanner,
  SmartPlaylistsSection,
} from '../components/FiltersLibrarySections';
import { MagicMixAiHubModal } from '../components/FiltersMagicMixHubModal';
import {
  AddToPlaylistModal,
  ClearDownloadsConfirmModal,
  CreatePlaylistModal,
  PlaylistDetailModal,
} from '../components/FiltersPlaylistModals';
import { SmartQueueBuilderModal } from '../components/FiltersSmartQueueModal';
import {
  FiltersDownloadsSection,
  FiltersPodcastsListSection,
  FiltersUserPlaylistsSection,
} from '../components/FiltersViewSections';
import { StorageManagerModal } from '../components/StorageManagerModal';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import {
  generateDailyBriefingData,
  isMorningBriefingWindow,
  type DailyBriefingData,
} from '../services/filtersAiService';
import { subscribeActiveLiveRooms } from '../services/liveRoomsService';
import { useFiltersLibraryData } from '../services/useFiltersLibraryData';
import type { AppScreen, LiveRoomDoc, PodcastChannel, PodcastEpisode } from '../types/models';

type FilterChipKey = 'Todos' | 'Playlist' | 'Downloads' | 'Episódios' | 'Podcast';
const FILTER_CHIPS: FilterChipKey[] = ['Todos', 'Playlist', 'Downloads', 'Episódios', 'Podcast'];

export interface FiltersViewProps {
  onOpenEpisode: (ep: PodcastEpisode) => void;
  onOpenChannel?: (channel: PodcastChannel) => void;
  onNavigate?: (screen: AppScreen) => void;
}

export function FiltersView({ onOpenEpisode, onOpenChannel, onNavigate }: FiltersViewProps) {
  const {
    state,
    allRadios,
    downloadedMap,
    downloadingIds,
    toggleQueue,
    queuePlayNext,
    applySmartQueue,
    toggleSavedEpisode,
    downloadEpisode,
    removeDownload,
    clearAllDownloads,
    markCompleted,
    archiveEpisode,
    unarchiveEpisode,
    createPlaylist,
    deletePlaylist,
    toggleEpisodeInPlaylist,
    saveMagicMix,
    deleteMagicMix,
    removeEpisodeFromMagicMix,
    mergeEpisodes,
    dismissDailyBriefingToday,
    showToast,
  } = useAppState();
  const { currentItem, isPlaying, playEpisode, togglePlayPause } = useAudioEngine();

  const [activeFilter, setActiveFilter] = useState<FilterChipKey>('Todos');
  const [selectedSection, setSelectedSection] = useState<string | null>(null);
  const [isSearchExpanded, setIsSearchExpanded] = useState(false);
  const [searchQuery, setSearchQuery] = useState('');
  const [showBriefing, setShowBriefing] = useState(false);
  const [briefingAutoDismiss, setBriefingAutoDismiss] = useState(false);
  const [briefing, setBriefing] = useState<DailyBriefingData | null>(null);
  const [loadingBriefing, setLoadingBriefing] = useState(false);
  const [showSmartQueue, setShowSmartQueue] = useState(false);
  const [showMagicMix, setShowMagicMix] = useState(false);
  const [showCreatePlaylist, setShowCreatePlaylist] = useState(false);
  const [showStorage, setShowStorage] = useState(false);
  const [showClearDownloads, setShowClearDownloads] = useState(false);
  const [selectedPlaylistId, setSelectedPlaylistId] = useState<string | null>(null);
  const [selectedMixId, setSelectedMixId] = useState<string | null>(null);
  const [playlistTargetEp, setPlaylistTargetEp] = useState<PodcastEpisode | null>(null);
  const [liveRooms, setLiveRooms] = useState<LiveRoomDoc[]>([]);
  const autoShownRef = useRef(false);

  const data = useFiltersLibraryData(state, downloadedMap, searchQuery, selectedSection);
  const playingRadioName = currentItem?.kind === 'radio' && isPlaying ? currentItem.station.name : null;
  const activeEpisodeId = currentItem?.kind === 'episode' ? currentItem.episode.id : null;
  const todayKey = new Date().toISOString().slice(0, 10);

  useEffect(() => {
    const unsub = subscribeActiveLiveRooms(setLiveRooms, () => setLiveRooms([]));
    return () => unsub();
  }, []);

  const refreshBriefing = async (force = false) => {
    if (!force && briefing) return;
    setLoadingBriefing(true);
    try {
      const res = await generateDailyBriefingData(data.subscribedEpisodes, state.episodes);
      setBriefing(res);
    } finally {
      setLoadingBriefing(false);
    }
  };

  useEffect(() => {
    if (
      !autoShownRef.current &&
      isMorningBriefingWindow() &&
      !selectedSection &&
      !isSearchExpanded &&
      state.dailyBriefingDismissedDay !== todayKey &&
      state.episodes.length > 0
    ) {
      autoShownRef.current = true;
      setBriefingAutoDismiss(true);
      setShowBriefing(true);
      void refreshBriefing(false);
    }
  }, [isSearchExpanded, selectedSection, state.dailyBriefingDismissedDay, state.episodes.length, todayKey]);

  useEffect(() => {
    if (!showBriefing || !briefingAutoDismiss) return;
    const timer = window.setTimeout(() => {
      setShowBriefing(false);
      setBriefingAutoDismiss(false);
    }, 15_000);
    return () => window.clearTimeout(timer);
  }, [briefingAutoDismiss, showBriefing]);

  const playEpisodeList = (episodes: PodcastEpisode[]) => {
    if (episodes.length === 0) return;
    mergeEpisodes(episodes);
    if (episodes.length > 1) {
      applySmartQueue(
        episodes.slice(1).map((e) => e.id),
        true
      );
    }
    void playEpisode(episodes[0], state.episodeProgress[episodes[0].id] || 0);
  };

  const resolveListEpisodes = (ids: string[]) => {
    const byId = new Map(state.episodes.map((e) => [e.id, e]));
    return ids.map((id) => byId.get(id)).filter((e): e is PodcastEpisode => Boolean(e));
  };

  const briefingEpisodes = useMemo(
    () => (briefing ? resolveListEpisodes(briefing.episodeIds) : []),
    [briefing, state.episodes]
  );

  const libraryHint = useMemo(() => {
    const channels = state.subscribedChannels.slice(0, 8).map((c) => c.title).join(', ');
    const topics = Array.from(
      new Set(state.episodes.map((e) => e.topic).filter((t) => t.trim().length > 0))
    ).slice(0, 6).join(', ');
    return `Canais subscritos: ${channels || 'Nenhum'} | Tópicos: ${topics || 'Geral'}`;
  }, [state.episodes, state.subscribedChannels]);

  const episodeHandlers = {
    activeEpisodeId,
    isPlaying,
    progressMap: state.episodeProgress,
    completedSet: data.completedSet,
    downloadedMap,
    downloadingIds,
    queueSet: data.queueSet,
    savedSet: data.savedSet,
    archivedSet: data.archivedSet,
    onPlayEpisode: (ep: PodcastEpisode) =>
      activeEpisodeId === ep.id
        ? togglePlayPause()
        : void playEpisode(ep, state.episodeProgress[ep.id] || 0),
    onOpenEpisode,
    onToggleQueue: toggleQueue,
    onPlayNext: queuePlayNext,
    onToggleSave: toggleSavedEpisode,
    onToggleDownload: (ep: PodcastEpisode) =>
      downloadedMap[ep.id] ? void removeDownload(ep.id) : void downloadEpisode(ep),
    onMarkPlayed: markCompleted,
    onToggleArchive: (epId: string) =>
      data.archivedSet.has(epId) ? unarchiveEpisode(epId) : archiveEpisode(epId),
  };

  const renderEpisodeRow = (
    ep: PodcastEpisode,
    opts?: { badge?: string; showHistory?: boolean; inProgress?: boolean; offline?: boolean }
  ) => (
    <FiltersEpisodeRow
      key={ep.id}
      episode={ep}
      isPlaying={activeEpisodeId === ep.id && isPlaying}
      progressMs={state.episodeProgress[ep.id] || 0}
      playedAtMs={state.episodePlayedAt[ep.id]}
      isCompleted={data.completedSet.has(ep.id)}
      isDownloaded={Boolean(downloadedMap[ep.id])}
      isDownloading={Boolean(downloadingIds[ep.id])}
      isQueued={data.queueSet.has(ep.id)}
      isSaved={data.savedSet.has(ep.id)}
      isArchived={data.archivedSet.has(ep.id)}
      showHistoryInfo={opts?.showHistory}
      isInProgressSection={opts?.inProgress}
      showOfflineStatus={opts?.offline}
      badgeText={opts?.badge}
      onPlay={() => episodeHandlers.onPlayEpisode(ep)}
      onOpenDetail={() => onOpenEpisode(ep)}
      onToggleQueue={() => toggleQueue(ep.id)}
      onPlayNext={() => queuePlayNext(ep.id)}
      onToggleSave={() => toggleSavedEpisode(ep.id)}
      onToggleDownload={() => episodeHandlers.onToggleDownload(ep)}
      onMarkPlayed={() => markCompleted(ep.id)}
      onToggleArchive={() => episodeHandlers.onToggleArchive(ep.id)}
      onAddToPlaylist={() => setPlaylistTargetEp(ep)}
    />
  );

  const selectedPlaylist = state.playlists.find((p) => p.id === selectedPlaylistId) ?? null;
  const selectedMix = state.magicMixes.find((m) => m.id === selectedMixId) ?? null;
  const aiPool = data.subscribedEpisodes.length > 0 ? data.subscribedEpisodes : state.episodes;

  return (
    <div>
      <FiltersHeaderSection
        selectedSection={selectedSection}
        isSearchExpanded={isSearchExpanded}
        searchQuery={searchQuery}
        streakDays={state.listeningStats.streakDays}
        weeklyMinutes={data.weeklyMinutes}
        weeklyEpisodesCount={data.weeklyEpisodesCount}
        hasAiBadge={Boolean(briefing) || isMorningBriefingWindow()}
        isAiPanelOpen={showBriefing}
        onBackSection={() => setSelectedSection(null)}
        onExpandSearch={() => setIsSearchExpanded(true)}
        onToggleAiPanel={() => {
          if (showBriefing) {
            setShowBriefing(false);
            setBriefingAutoDismiss(false);
          } else {
            setBriefingAutoDismiss(false);
            setShowBriefing(true);
            void refreshBriefing(false);
          }
        }}
        onSearchQueryChange={setSearchQuery}
        onCloseSearch={() => {
          setIsSearchExpanded(false);
          setSearchQuery('');
        }}
      />

      {showBriefing && !selectedSection && !isSearchExpanded && (
        <FiltersDailyBriefingCard
          briefing={briefing}
          briefingEpisodes={briefingEpisodes}
          isLoading={loadingBriefing}
          onRefresh={() => void refreshBriefing(true)}
          onPlayBriefing={() => playEpisodeList(briefingEpisodes)}
          onOpenSmartQueue={() => {
            setShowBriefing(false);
            setShowSmartQueue(true);
          }}
          onOpenMagicMix={() => {
            setShowBriefing(false);
            setShowMagicMix(true);
          }}
          onDismiss={() => {
            setShowBriefing(false);
            setBriefingAutoDismiss(false);
            dismissDailyBriefingToday(todayKey);
          }}
        />
      )}

      {!selectedSection && activeFilter === 'Todos' && (
        <FiltersLiveAndResumeCards
          radiosCount={allRadios.length}
          playingRadioName={playingRadioName}
          activeRoomsCount={liveRooms.length}
          activeRoomTitle={liveRooms[0]?.title ?? null}
          lastEpisode={data.lastResumeEp}
          lastEpisodePosMs={data.lastResumeEp ? state.episodeProgress[data.lastResumeEp.id] || 0 : 0}
          onOpenRadios={() => onNavigate?.({ name: 'radios' })}
          onOpenLiveRooms={() => onNavigate?.({ name: 'live_streams' })}
          onResumeEpisode={(ep) => void playEpisode(ep, state.episodeProgress[ep.id] || 0)}
        />
      )}

      {!selectedSection && (
        <div className="chip-row" style={{ marginBottom: 14 }} data-testid="filters_chip_row">
          {FILTER_CHIPS.map((chip) => (
            <button
              key={chip}
              type="button"
              className={`chip${activeFilter === chip ? ' selected' : ''}`}
              onClick={() => setActiveFilter(chip)}
              data-testid={`filters_chip_${chip.toLowerCase()}`}
            >
              {chip}
            </button>
          ))}
        </div>
      )}

      {selectedSection ? (
        <div style={{ display: 'grid', gap: 10 }}>
          {selectedSection === 'Downloads' && (
            <DownloadsStorageSummaryBanner
              totalBytes={data.totalBytes}
              episodeCount={data.downloadedEpisodes.length}
              maxPerChannel={state.storageAutoRules.maxDownloadsPerChannel ?? 0}
              autoDeleteCompleted={state.storageAutoRules.autoDeleteCompleted}
              onManageClick={() => setShowStorage(true)}
            />
          )}
          {data.sectionEpisodes.length === 0 ? (
            <EmptyLibraryState
              message={selectedSection === 'Downloads' ? 'Não tem nenhum episódio baixado' : `Nenhum item em ${selectedSection}`}
              subtitle={selectedSection === 'Downloads' ? 'Baixe episódios para ouvir offline e sincronizar entre os seus dispositivos.' : undefined}
            />
          ) : (
            data.sectionEpisodes.map((ep) =>
              renderEpisodeRow(ep, {
                badge: selectedSection === 'Downloads' ? 'Offline' : selectedSection === 'Para Você' ? 'IA' : undefined,
                showHistory: selectedSection === 'Histórico',
                inProgress: selectedSection === 'Continuar',
                offline: selectedSection === 'Downloads',
              })
            )
          )}
        </div>
      ) : (
        <>
          {(activeFilter === 'Todos' || activeFilter === 'Episódios') && (
            <CoreLibraryCardsGrid
              inboxCount={data.inboxCount}
              continueCount={data.continueListening.length}
              historyCount={data.historyEpisodes.length}
              likedCount={data.likedEpisodes.length}
              savedCount={data.savedEpisodes.length}
              recentCount={data.recentSubscribed.length}
              yesterdayCount={data.heardYesterday.length}
              onOpenInbox={() => onNavigate?.({ name: 'inbox' })}
              onSelectSection={setSelectedSection}
            />
          )}

          {activeFilter === 'Playlist' && (
            <SmartPlaylistsSection
              recommendationsCount={data.recommendationsForYou.length}
              smartFoldersCount={state.smartFolders.length}
              totalPlaylistsCount={state.playlists.length + state.magicMixes.length}
              onOpenForYouSection={() => setSelectedSection('Para Você')}
              onOpenSmartFolders={() => onNavigate?.({ name: 'smart_folders' })}
              onOpenPlaylists={() => onNavigate?.({ name: 'playlists' })}
            />
          )}

          {activeFilter === 'Downloads' && (
            <FiltersDownloadsSection
              totalBytes={data.totalBytes}
              downloadedCount={data.downloadedEpisodes.length}
              filteredCount={data.filteredDownloaded.length}
              maxPerChannel={state.storageAutoRules.maxDownloadsPerChannel ?? 0}
              autoDeleteCompleted={state.storageAutoRules.autoDeleteCompleted}
              onManageStorage={() => setShowStorage(true)}
              onClearAll={() => setShowClearDownloads(true)}
            >
              {data.filteredDownloaded.length === 0 ? (
                <EmptyLibraryState
                  message="Não tem nenhum episódio baixado"
                  subtitle="Toque no ícone de download em qualquer episódio para ouvir offline."
                />
              ) : (
                data.filteredDownloaded.map((ep) => renderEpisodeRow(ep, { badge: 'Offline', offline: true }))
              )}
            </FiltersDownloadsSection>
          )}

          {activeFilter === 'Todos' && (
            <section style={{ display: 'grid', gap: 10, marginBottom: 16 }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <h2 className="section-title">Para Você (IA)</h2>
                {data.filteredRecommendations.length > 0 && (
                  <button type="button" className="quick-chip" onClick={() => setSelectedSection('Para Você')}>
                    Ver Tudo
                  </button>
                )}
              </div>
              {data.filteredRecommendations.length === 0 ? (
                <EmptyLibraryState message="Subscreva podcasts para ver sugestões personalizadas." />
              ) : (
                data.filteredRecommendations.slice(0, 4).map((ep) => renderEpisodeRow(ep, { badge: 'IA' }))
              )}
            </section>
          )}

          {activeFilter === 'Podcast' && (
            <FiltersPodcastsListSection
              channels={data.filteredChannels}
              onOpenChannel={onOpenChannel}
            />
          )}

          {activeFilter === 'Episódios' && (
            <section style={{ display: 'grid', gap: 10, marginBottom: 16 }}>
              <h2 className="section-title">Episódios Recentes</h2>
              {data.filteredRecentEpisodes.length === 0 ? (
                <EmptyLibraryState message="Nenhum episódio encontrado." />
              ) : (
                data.filteredRecentEpisodes.map((ep) => renderEpisodeRow(ep))
              )}
            </section>
          )}

          {(activeFilter === 'Todos' || activeFilter === 'Playlist') && (
            <FiltersUserPlaylistsSection
              playlists={state.playlists}
              magicMixes={state.magicMixes}
              onOpenAllPlaylists={() => onNavigate?.({ name: 'playlists' })}
              onCreatePlaylist={() => setShowCreatePlaylist(true)}
              onSelectMix={setSelectedMixId}
              onSelectPlaylist={setSelectedPlaylistId}
            />
          )}
        </>
      )}

      {showStorage && <StorageManagerModal onClose={() => setShowStorage(false)} />}
      {showCreatePlaylist && <CreatePlaylistModal onCreate={(name) => createPlaylist(name)} onClose={() => setShowCreatePlaylist(false)} />}
      {showClearDownloads && <ClearDownloadsConfirmModal onConfirm={() => void clearAllDownloads()} onClose={() => setShowClearDownloads(false)} />}
      {showSmartQueue && (
        <SmartQueueBuilderModal
          episodes={aiPool}
          completedIds={data.completedSet}
          onApplyQueue={(ids, replace) => { applySmartQueue(ids, replace); }}
          onClose={() => setShowSmartQueue(false)}
        />
      )}
      {showMagicMix && (
        <MagicMixAiHubModal
          channels={state.subscribedChannels}
          episodes={aiPool}
          queueIds={data.queueSet}
          libraryHint={libraryHint}
          onSaveMix={(title, subtitle, chosen) => { mergeEpisodes(chosen); saveMagicMix(title, subtitle, chosen.map((e) => e.id)); }}
          onPlayMixEpisodes={playEpisodeList}
          onPlayEpisode={(ep) => { mergeEpisodes([ep]); void playEpisode(ep, state.episodeProgress[ep.id] || 0); }}
          onToggleQueue={(ep) => { mergeEpisodes([ep]); toggleQueue(ep.id); }}
          onOpenChannel={(ch) => onOpenChannel?.(ch)}
          onOpenSettings={() => onNavigate?.({ name: 'settings' })}
          onShowToast={showToast}
          onClose={() => setShowMagicMix(false)}
        />
      )}
      {playlistTargetEp && (
        <AddToPlaylistModal
          episode={playlistTargetEp}
          playlists={state.playlists}
          onToggleEpisode={toggleEpisodeInPlaylist}
          onCreatePlaylist={createPlaylist}
          onClose={() => setPlaylistTargetEp(null)}
        />
      )}
      {selectedMix && (
        <PlaylistDetailModal
          title={selectedMix.title}
          episodes={resolveListEpisodes(selectedMix.episodeIds)}
          handlers={episodeHandlers}
          onPlayAll={() => playEpisodeList(resolveListEpisodes(selectedMix.episodeIds))}
          onRemoveEpisode={(epId) => removeEpisodeFromMagicMix(selectedMix.id, epId)}
          onDeletePlaylist={() => deleteMagicMix(selectedMix.id)}
          onClose={() => setSelectedMixId(null)}
        />
      )}
      {selectedPlaylist && (
        <PlaylistDetailModal
          title={selectedPlaylist.name}
          episodes={resolveListEpisodes(selectedPlaylist.episodeIds)}
          handlers={episodeHandlers}
          onPlayAll={() => playEpisodeList(resolveListEpisodes(selectedPlaylist.episodeIds))}
          onRemoveEpisode={(epId) => toggleEpisodeInPlaylist(selectedPlaylist.id, epId)}
          onDeletePlaylist={() => deletePlaylist(selectedPlaylist.id)}
          onClose={() => setSelectedPlaylistId(null)}
        />
      )}
    </div>
  );
}
