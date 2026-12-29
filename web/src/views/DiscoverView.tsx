import { useEffect, useMemo, useState } from 'react';
import {
  AllCategoriesSheet,
  CuratedPodcastCard,
  DiscoverCategoryStrip,
  DiscoverListRow,
  ManualRssModal,
} from '../components/DiscoverCatalogSections';
import { DiscoverTopBar } from '../components/DiscoverTopBar';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import { searchApplePodcasts } from '../services/itunesSearchService';
import {
  buildCatalogFromSheetItems,
  buildFallbackCatalog,
  type SheetCatalog,
} from '../services/lydraSheetService';
import {
  fetchCuratedFeedsByRegion,
  getRegionLabel,
  getSavedDiscoveryRegion,
  normalizeDiscoveryRegion,
  readCachedRegionCatalog,
  saveDiscoveryRegion,
} from '../services/curatedRegionService';
import { loadUserBackup, updateDiscoveryRegionInFirestore } from '../services/syncService';
import { cacheRecoveredArtwork } from '../services/artworkRecoveryService';
import { fetchAndParseRss, isSafeHttpUrl } from '../services/rssAndProxy';
import { isChannelSubscribed } from '../services/subscriptionMatch';
import type { DiscoveryRegion, PodcastChannel } from '../types/models';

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
  const [showAllCats, setShowAllCats] = useState(false);

  const [appleResults, setAppleResults] = useState<PodcastChannel[]>([]);
  const [isAppleSearching, setIsAppleSearching] = useState(false);
  const [directRssChannel, setDirectRssChannel] = useState<PodcastChannel | null>(null);
  const [isRssLoading, setIsRssLoading] = useState(false);
  const [rssSearchError, setRssSearchError] = useState('');
  const [previewingId, setPreviewingId] = useState<string | null>(null);

  const [showRssModal, setShowRssModal] = useState(false);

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
        if (cancelled || !remote?.discoveryRegion) return;
        const remoteRegion = normalizeDiscoveryRegion(remote.discoveryRegion);
        if (remoteRegion !== selectedRegion) {
          saveDiscoveryRegion(remoteRegion);
          setSelectedRegion(remoteRegion);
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
        const list = await searchApplePodcasts(trimmed, country, 24);
        setAppleResults(list);
      } catch {
        setAppleResults([]);
      } finally {
        setIsAppleSearching(false);
      }
    }, 420);
    return () => window.clearTimeout(timer);
  }, [country, mergeEpisodes, query]);

  const localMatches = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (q.length < 2 || isSafeHttpUrl(q)) return [];
    return catalog.allChannels.filter(
      (ch) =>
        ch.title.toLowerCase().includes(q) ||
        ch.author.toLowerCase().includes(q) ||
        ch.category.toLowerCase().includes(q)
    );
  }, [catalog.allChannels, query]);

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
      if (parsed.channel.imageUrl) {
        cacheRecoveredArtwork(ch.feedUrl, ch.title, parsed.channel.imageUrl);
      }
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

  const filterCat = (list: PodcastChannel[]) => {
    if (selectedCat === 'Todos') return list;
    const cat = selectedCat.toLowerCase();
    return list.filter(
      (c) => c.category.toLowerCase().includes(cat) || cat.includes(c.category.toLowerCase())
    );
  };

  const curadoriaSection =
    selectedCat === 'Todos'
      ? catalog.curadoria
      : catalog.allChannels.filter((c) => c.category.toLowerCase() === selectedCat.toLowerCase());
  const destaquesLocaisSection = filterCat(catalog.destaquesLocais);
  const trendingSection = filterCat(catalog.topCharts).slice(0, 5);
  const recommendedSection = filterCat(catalog.allChannels).filter((c) => !isSub(c)).slice(0, 10);
  const destaquesSection = filterCat(catalog.destaques);
  const novosSection = filterCat(catalog.novosNotaveis);
  const topChartsSection = filterCat(catalog.topCharts);

  const renderHorizontalSection = (title: string, list: PodcastChannel[]) => {
    if (list.length === 0) return null;
    return (
      <section>
        <h2 className="discover-section-title">{title}</h2>
        <div className="discover-h-row">
          {list.map((ch) => (
            <CuratedPodcastCard
              key={`${title}_${ch.feedUrl}`}
              channel={ch}
              isSubscribed={isSub(ch)}
              onOpen={onOpenChannel}
              onToggleSubscribe={handleToggleSub}
            />
          ))}
        </div>
      </section>
    );
  };

  const renderGridOrListSection = (title: string, list: PodcastChannel[]) => {
    if (list.length === 0) return null;
    return (
      <section>
        <h2 className="discover-section-title">{title}</h2>
        {viewMode === 'grid' ? (
          <div className="discover-grid-cards">
            {list.map((ch) => (
              <CuratedPodcastCard
                key={`${title}_${ch.feedUrl}`}
                channel={ch}
                isSubscribed={isSub(ch)}
                fillWidth
                onOpen={onOpenChannel}
                onToggleSubscribe={handleToggleSub}
              />
            ))}
          </div>
        ) : (
          <div className="radio-list">
            {list.map((ch) => (
              <DiscoverListRow
                key={`${title}_${ch.feedUrl}`}
                channel={ch}
                isSubscribed={isSub(ch)}
                previewing={previewingId === ch.id}
                onOpen={onOpenChannel}
                onPreview={handleInstantPreview}
                onToggleSubscribe={handleToggleSub}
              />
            ))}
          </div>
        )}
      </section>
    );
  };

  const isQueryActive = query.trim().length > 0;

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
      />

      {isQueryActive ? (
        <div style={{ display: 'grid', gap: 12 }}>
          {isRssLoading && <div className="card">A validar feed RSS direto...</div>}
          {rssSearchError && <div className="card" style={{ color: 'var(--live-red)' }}>{rssSearchError}</div>}
          {directRssChannel && (
            <div>
              <h2 className="discover-section-title">Feed RSS Direto</h2>
              <DiscoverListRow
                channel={directRssChannel}
                isSubscribed={isSub(directRssChannel)}
                previewing={previewingId === directRssChannel.id}
                onOpen={onOpenChannel}
                onPreview={handleInstantPreview}
                onToggleSubscribe={handleToggleSub}
              />
            </div>
          )}
          {localMatches.length > 0 && renderGridOrListSection(`No catálogo (${localMatches.length})`, localMatches)}
          {isAppleSearching && <div className="card">A pesquisar no diretório Apple Podcasts...</div>}
          {appleResults.length > 0 && renderGridOrListSection(`Apple Podcasts (${appleResults.length})`, appleResults)}
          {!isRssLoading && !isAppleSearching && !directRssChannel && localMatches.length === 0 && appleResults.length === 0 && !rssSearchError && (
            <div className="card" style={{ textAlign: 'center', padding: 24, color: 'var(--text-secondary)', fontSize: 13 }}>
              {query.trim().length < 2
                ? 'Digite pelo menos 2 caracteres para pesquisar no diretório Apple.'
                : `Nenhum podcast encontrado para "${query.trim()}".`}
            </div>
          )}
        </div>
      ) : (
        <>
          <DiscoverCategoryStrip
            categories={catalog.categories}
            selectedCategory={selectedCat}
            onSelect={setSelectedCat}
            onShowAll={() => setShowAllCats(true)}
          />

          {catalog.allChannels.length === 0 && !refreshing && (
            <div className="card" style={{ textAlign: 'center', padding: 24, color: 'var(--text-secondary)', fontSize: 13 }}>
              Nenhum podcast curado encontrado para {getRegionLabel(selectedRegion)}.
            </div>
          )}

          {renderHorizontalSection(
            selectedCat === 'Todos' ? 'Curadoria em Destaque' : `Curadoria para ${selectedCat}`,
            curadoriaSection
          )}
          {renderHorizontalSection('Destaques Locais', destaquesLocaisSection)}

          {trendingSection.length > 0 && (
            <section>
              <h2 className="discover-section-title">Trending agora</h2>
              {trendingSection.map((ch, idx) => (
                <div key={`trend_${ch.feedUrl}`} className="discover-trending-row">
                  <span className="discover-rank-num tabular">#{idx + 1}</span>
                  <DiscoverListRow
                    channel={ch}
                    isSubscribed={isSub(ch)}
                    previewing={previewingId === ch.id}
                    onOpen={onOpenChannel}
                    onPreview={handleInstantPreview}
                    onToggleSubscribe={handleToggleSub}
                  />
                </div>
              ))}
            </section>
          )}

          {renderHorizontalSection('Poderá Gostar', recommendedSection)}
          {renderGridOrListSection('Destaques', destaquesSection)}
          {renderGridOrListSection('Novos e Notáveis', novosSection)}
          {renderGridOrListSection('Top Charts', topChartsSection)}
        </>
      )}

      {showAllCats && (
        <AllCategoriesSheet
          categories={catalog.categories}
          selectedCategory={selectedCat}
          onSelect={setSelectedCat}
          onClose={() => setShowAllCats(false)}
        />
      )}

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
    </div>
  );
}
