import { useEffect, useMemo, useState } from 'react';
import {
  DiscoverCategoryStrip,
  ManualRssModal,
} from '../components/DiscoverCatalogSections';
import { DiscoverSectionsBody } from '../components/DiscoverSectionsBody';
import { DiscoverTodosMenu } from '../components/DiscoverTodosMenu';
import { DiscoverTopBar } from '../components/DiscoverTopBar';
import { MutedShowUndoBar, MutedShowsModal } from '../components/MutedShowsModal';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import { cacheRecoveredArtwork } from '../services/artworkRecoveryService';
import {
  fetchCuratedFeedsByRegion,
  getRegionLabel,
  getSavedDiscoveryRegion,
  normalizeDiscoveryRegion,
  readCachedRegionCatalog,
  saveDiscoveryRegion,
} from '../services/curatedRegionService';
import {
  buildCategoryOptions,
  buildFeedCategoryKeyMap,
  filterChannelsByCategoryKeys,
  getSavedCategoryPrefs,
  interleaveByCategory,
  normalizeCategoryKeys,
  normalizeCategoryMode,
  saveCategoryPrefs,
  toCategoryKey,
} from '../services/discoveryCategoryPrefs';
import { searchApplePodcasts } from '../services/itunesSearchService';
import {
  buildCatalogFromSheetItems,
  buildFallbackCatalog,
  type SheetCatalog,
} from '../services/lydraSheetService';
import { fetchAndParseRss, isSafeHttpUrl } from '../services/rssAndProxy';
import {
  dismissMutedUndo,
  isShowMuted,
  unmuteAllShows,
  unmuteShow,
  useMutedShows,
} from '../services/mutedShowsStore';
import { isChannelSubscribed } from '../services/subscriptionMatch';
import {
  loadUserBackup,
  updateDiscoveryCategoryPrefsInFirestore,
  updateDiscoveryRegionInFirestore,
} from '../services/syncService';
import type { DiscoveryCategoryMode, DiscoveryRegion, PodcastChannel } from '../types/models';

interface DiscoverViewProps {
  onOpenChannel: (channel: PodcastChannel) => void;
}

export function DiscoverView({ onOpenChannel }: DiscoverViewProps) {
  const { state, user, toggleSubscribeChannel, importRssFeed, mergeEpisodes, showToast } = useAppState();
  const { playEpisode } = useAudioEngine();

  const [selectedRegion, setSelectedRegion] = useState<DiscoveryRegion>(() => getSavedDiscoveryRegion());
  const [catalog, setCatalog] = useState<SheetCatalog>(() => {
    const initialRegion = getSavedDiscoveryRegion();
    return (
      readCachedRegionCatalog(initialRegion) ??
      (initialRegion === 'ALL' ? buildFallbackCatalog() : buildCatalogFromSheetItems([], Date.now(), false))
    );
  });
  const [refreshing, setRefreshing] = useState(false);

  const [isSearchExpanded, setIsSearchExpanded] = useState(false);
  const [viewMode, setViewMode] = useState<'grid' | 'list'>('grid');
  const [query, setQuery] = useState('');
  const [country, setCountry] = useState('PT');
  const [selectedCat, setSelectedCat] = useState('Todos');
  const [categoryMode, setCategoryMode] = useState<DiscoveryCategoryMode>(() => getSavedCategoryPrefs().mode);
  const [selectedCategoryKeys, setSelectedCategoryKeys] = useState<string[]>(() => getSavedCategoryPrefs().selectedKeys);
  const [todosMenuOpen, setTodosMenuOpen] = useState(false);
  const [todosAnchorRect, setTodosAnchorRect] = useState<DOMRect | null>(null);

  const [appleResults, setAppleResults] = useState<PodcastChannel[]>([]);
  const [isAppleSearching, setIsAppleSearching] = useState(false);
  const [directRssChannel, setDirectRssChannel] = useState<PodcastChannel | null>(null);
  const [isRssLoading, setIsRssLoading] = useState(false);
  const [rssSearchError, setRssSearchError] = useState('');
  const [previewingId, setPreviewingId] = useState<string | null>(null);
  const [showRssModal, setShowRssModal] = useState(false);
  const [showMutedModal, setShowMutedModal] = useState(false);
  const { mutedShows, lastMutedEvent } = useMutedShows();

  const persistCategoryPrefs = (mode: DiscoveryCategoryMode, keys: string[]) => {
    const cleanKeys = normalizeCategoryKeys(keys);
    setCategoryMode(mode);
    setSelectedCategoryKeys(cleanKeys);
    saveCategoryPrefs({ mode, selectedKeys: cleanKeys });
    if (user?.uid) {
      updateDiscoveryCategoryPrefsInFirestore(user.uid, mode, cleanKeys).catch(() => undefined);
    }
  };

  const syncCuratedCatalog = async (region: DiscoveryRegion, force = false) => {
    setRefreshing(true);
    try {
      const next = await fetchCuratedFeedsByRegion(region, force);
      setCatalog(next);
      if (force) {
        showToast(
          next.allChannels.length === 0
            ? `Nenhum podcast curado encontrado para ${getRegionLabel(region)}.`
            : next.source === 'firestore'
              ? `Catálogo atualizado (${next.allChannels.length} podcasts · ${getRegionLabel(region)}).`
              : next.source === 'sheet'
                ? `Planilha sincronizada (${next.allChannels.length} podcasts · ${getRegionLabel(region)}).`
                : 'Catálogo local atualizado.'
        );
      }
    } finally {
      setRefreshing(false);
    }
  };

  useEffect(() => {
    const cached = readCachedRegionCatalog(selectedRegion);
    if (cached) setCatalog(cached);
    setSelectedCat('Todos');
    syncCuratedCatalog(selectedRegion, false);
  }, [selectedRegion]);

  useEffect(() => {
    if (!user?.uid) return;
    let cancelled = false;
    loadUserBackup(user.uid)
      .then((remote) => {
        if (cancelled || !remote) return;
        if (remote.discoveryRegion) {
          const remoteRegion = normalizeDiscoveryRegion(remote.discoveryRegion);
          if (remoteRegion !== selectedRegion) {
            saveDiscoveryRegion(remoteRegion);
            setSelectedRegion(remoteRegion);
          }
        }
        if (remote.discoveryCategoryMode || Array.isArray(remote.discoveryCategoryKeys)) {
          const nextMode = normalizeCategoryMode(remote.discoveryCategoryMode);
          const nextKeys = normalizeCategoryKeys(remote.discoveryCategoryKeys);
          saveCategoryPrefs({ mode: nextMode, selectedKeys: nextKeys });
          setCategoryMode(nextMode);
          setSelectedCategoryKeys(nextKeys);
        }
      })
      .catch(() => undefined);
    return () => {
      cancelled = true;
    };
  }, [user?.uid]);

  const handleSelectRegion = (nextRegion: DiscoveryRegion) => {
    saveDiscoveryRegion(nextRegion);
    setSelectedRegion(nextRegion);
    if (user?.uid) {
      updateDiscoveryRegionInFirestore(user.uid, nextRegion).catch(() => undefined);
    }
  };

  const isSub = (ch: PodcastChannel) => isChannelSubscribed(state.subscribedChannels, ch);

  useEffect(() => {
    const trimmed = query.trim();
    if (!trimmed) {
      setAppleResults([]);
      setIsAppleSearching(false);
      setDirectRssChannel(null);
      setRssSearchError('');
      setIsRssLoading(false);
      return;
    }
    if (isSafeHttpUrl(trimmed)) {
      setIsRssLoading(true);
      setRssSearchError('');
      const timer = window.setTimeout(async () => {
        try {
          const parsed = await fetchAndParseRss(trimmed, { forceRefresh: true });
          mergeEpisodes(parsed.episodes);
          setDirectRssChannel(parsed.channel);
        } catch (err) {
          setDirectRssChannel(null);
          setRssSearchError(err instanceof Error ? err.message : 'Feed RSS inválido.');
        } finally {
          setIsRssLoading(false);
        }
      }, 360);
      return () => window.clearTimeout(timer);
    }
    setDirectRssChannel(null);
    setRssSearchError('');
    if (trimmed.length < 2) {
      setAppleResults([]);
      setIsAppleSearching(false);
      return;
    }
    const timer = window.setTimeout(async () => {
      setIsAppleSearching(true);
      try {
        setAppleResults(await searchApplePodcasts(trimmed, country, 24));
      } catch {
        setAppleResults([]);
      } finally {
        setIsAppleSearching(false);
      }
    }, 420);
    return () => window.clearTimeout(timer);
  }, [country, mergeEpisodes, query]);

  const categoryOptions = useMemo(() => buildCategoryOptions(catalog), [catalog]);
  const feedKeyMap = useMemo(() => buildFeedCategoryKeyMap(catalog), [catalog]);

  const localMatches = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (q.length < 2 || isSafeHttpUrl(q)) return [];
    return catalog.allChannels.filter(
      (ch) =>
        !isShowMuted(ch.feedUrl, ch.title, mutedShows) &&
        (ch.title.toLowerCase().includes(q) ||
          ch.author.toLowerCase().includes(q) ||
          ch.category.toLowerCase().includes(q))
    );
  }, [catalog.allChannels, mutedShows, query]);

  const handlePasteRssClick = async () => {
    try {
      const clip = (await navigator.clipboard.readText()).trim();
      if (isSafeHttpUrl(clip)) {
        setIsSearchExpanded(true);
        setQuery(clip);
        return;
      }
    } catch {
      // Clipboard blocked; fallback to RSS input modal
    }
    setShowRssModal(true);
  };

  const handleToggleSub = async (ch: PodcastChannel) => {
    toggleSubscribeChannel(ch);
    try {
      await importRssFeed(ch.feedUrl, ch.country, ch.category);
    } catch {
      // Keep local subscription even if CORS blocks metadata enrichment
    }
  };

  const handleInstantPreview = async (ch: PodcastChannel) => {
    const cachedEp = state.episodes.find((ep) => ep.channelId === ch.id || ep.feedUrl === ch.feedUrl);
    if (cachedEp) {
      playEpisode(cachedEp, state.episodeProgress[cachedEp.id] ?? 0).catch(() =>
        showToast('Áudio indisponível neste browser.')
      );
      return;
    }
    setPreviewingId(ch.id);
    try {
      const parsed = await fetchAndParseRss(ch.feedUrl, {
        country: ch.country,
        category: ch.category,
        channelTitle: ch.title,
        author: ch.author,
        channelId: ch.id,
      });
      if (parsed.channel.imageUrl) cacheRecoveredArtwork(ch.feedUrl, ch.title, parsed.channel.imageUrl);
      if (parsed.episodes.length === 0) {
        showToast('Este feed não tem episódios reproduzíveis.');
        return;
      }
      mergeEpisodes(parsed.episodes);
      playEpisode(parsed.episodes[0], 0).catch(() => showToast('Áudio indisponível neste browser.'));
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Pré-escuta indisponível.');
    } finally {
      setPreviewingId(null);
    }
  };

  const applyCategoryFilter = (list: PodcastChannel[]): PodcastChannel[] => {
    const visible = mutedShows.length === 0 ? list : list.filter((c) => !isShowMuted(c.feedUrl, c.title, mutedShows));
    if (categoryMode === 'multi' && selectedCategoryKeys.length > 0) {
      return filterChannelsByCategoryKeys(visible, selectedCategoryKeys, feedKeyMap);
    }
    if (selectedCat !== 'Todos') {
      const targetKey = toCategoryKey(selectedCat);
      return visible.filter(
        (c) => toCategoryKey(c.category) === targetKey || c.category.toLowerCase().includes(selectedCat.toLowerCase())
      );
    }
    return categoryMode === 'mixed' ? interleaveByCategory(visible, feedKeyMap) : visible;
  };

  const handleSelectSingleCategory = (cat: string) => {
    setSelectedCat(cat);
    if (categoryMode === 'multi') {
      persistCategoryPrefs('mixed', []);
    }
  };

  const curadoriaSection = applyCategoryFilter(
    selectedCat !== 'Todos' && categoryMode !== 'multi' ? catalog.allChannels : catalog.curadoria
  );
  const destaquesLocaisSection = applyCategoryFilter(catalog.destaquesLocais);
  const trendingSection = applyCategoryFilter(catalog.topCharts).slice(0, 5);
  const recommendedSection = applyCategoryFilter(catalog.allChannels).filter((c) => !isSub(c)).slice(0, 10);
  const destaquesSection = applyCategoryFilter(catalog.destaques);
  const novosSection = applyCategoryFilter(catalog.novosNotaveis);
  const topChartsSection = applyCategoryFilter(catalog.topCharts);
  const expandedList = useMemo(
    () => interleaveByCategory(applyCategoryFilter(catalog.allChannels), feedKeyMap),
    [catalog.allChannels, categoryMode, feedKeyMap, mutedShows, selectedCat, selectedCategoryKeys]
  );
  const visibleAppleResults = useMemo(
    () => (mutedShows.length === 0 ? appleResults : appleResults.filter((c) => !isShowMuted(c.feedUrl, c.title, mutedShows))),
    [appleResults, mutedShows]
  );

  const isQueryActive = query.trim().length > 0;
  const activeMultiCount = categoryMode === 'multi' ? selectedCategoryKeys.length : 0;

  return (
    <div>
      <DiscoverTopBar
        isSearchExpanded={isSearchExpanded}
        query={query}
        country={country}
        selectedRegion={selectedRegion}
        viewMode={viewMode}
        refreshing={refreshing}
        onExpandSearch={() => setIsSearchExpanded(true)}
        onCloseSearch={() => {
          setIsSearchExpanded(false);
          setQuery('');
        }}
        onQueryChange={setQuery}
        onCountryChange={setCountry}
        onSelectRegion={handleSelectRegion}
        onToggleViewMode={() => setViewMode((m) => (m === 'grid' ? 'list' : 'grid'))}
        onRefresh={() => syncCuratedCatalog(selectedRegion, true)}
        onOpenRssModal={() => setShowRssModal(true)}
        onPasteRssClick={handlePasteRssClick}
        mutedCount={mutedShows.length}
        onOpenMutedShows={() => setShowMutedModal(true)}
      />

      {!isQueryActive && (
        <DiscoverCategoryStrip
          categories={catalog.categories}
          selectedCategory={selectedCat}
          categoryMode={categoryMode}
          multiSelectedCount={activeMultiCount}
          onSelect={handleSelectSingleCategory}
          onOpenTodosMenu={(el) => {
            setTodosAnchorRect(el ? el.getBoundingClientRect() : null);
            setTodosMenuOpen(true);
          }}
        />
      )}

      <DiscoverSectionsBody
        isQueryActive={isQueryActive}
        query={query}
        viewMode={viewMode}
        selectedRegion={selectedRegion}
        selectedCat={selectedCat}
        categoryMode={categoryMode}
        activeMultiCount={activeMultiCount}
        refreshing={refreshing}
        catalogCount={catalog.allChannels.length}
        isRssLoading={isRssLoading}
        rssSearchError={rssSearchError}
        directRssChannel={directRssChannel}
        localMatches={localMatches}
        isAppleSearching={isAppleSearching}
        appleResults={visibleAppleResults}
        curadoriaSection={curadoriaSection}
        destaquesLocaisSection={destaquesLocaisSection}
        trendingSection={trendingSection}
        recommendedSection={recommendedSection}
        destaquesSection={destaquesSection}
        novosSection={novosSection}
        topChartsSection={topChartsSection}
        expandedList={expandedList}
        previewingId={previewingId}
        isSubscribed={isSub}
        onOpenChannel={onOpenChannel}
        onPreview={handleInstantPreview}
        onToggleSubscribe={handleToggleSub}
        onCollapseExpanded={() => persistCategoryPrefs('mixed', selectedCategoryKeys)}
      />

      <DiscoverTodosMenu
        open={todosMenuOpen}
        anchorRect={todosAnchorRect}
        activeMode={categoryMode}
        selectedCategory={selectedCat}
        selectedCategoryKeys={selectedCategoryKeys}
        categoryOptions={categoryOptions}
        onClose={() => setTodosMenuOpen(false)}
        onSelectMixed={() => {
          setSelectedCat('Todos');
          persistCategoryPrefs('mixed', []);
        }}
        onSelectExpanded={() => {
          setSelectedCat('Todos');
          persistCategoryPrefs('expanded', selectedCategoryKeys);
        }}
        onApplyMulti={(keys) => {
          setSelectedCat('Todos');
          persistCategoryPrefs(keys.length > 0 ? 'multi' : 'mixed', keys);
        }}
      />

      {showRssModal && (
        <ManualRssModal
          onClose={() => setShowRssModal(false)}
          onPlayPreview={(parsed) => {
            mergeEpisodes(parsed.episodes);
            if (parsed.episodes[0]) playEpisode(parsed.episodes[0], 0);
          }}
          onSubscribe={(parsed) => {
            mergeEpisodes(parsed.episodes);
            toggleSubscribeChannel(parsed.channel);
            setShowRssModal(false);
          }}
        />
      )}

      <MutedShowUndoBar
        entry={lastMutedEvent}
        onUndo={(entry) => unmuteShow(entry.key)}
        onDismiss={dismissMutedUndo}
        aboveBottomNav
      />

      {showMutedModal && (
        <MutedShowsModal
          mutedShows={mutedShows}
          onUnmute={(entry) => unmuteShow(entry.key)}
          onUnmuteAll={unmuteAllShows}
          onClose={() => setShowMutedModal(false)}
        />
      )}
    </div>
  );
}
