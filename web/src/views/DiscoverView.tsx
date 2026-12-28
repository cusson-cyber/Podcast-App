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
  buildFallbackCatalog,
  fetchLydraSheetCatalog,
  normalizeFeedUrlKey,
  readCachedSheetCatalog,
  type SheetCatalog,
} from '../services/lydraSheetService';
import { cacheRecoveredArtwork } from '../services/artworkRecoveryService';
import { fetchAndParseRss, isSafeHttpUrl } from '../services/rssAndProxy';
import type { PodcastChannel } from '../types/models';

interface DiscoverViewProps {
  onOpenChannel: (channel: PodcastChannel) => void;
}

export function DiscoverView({ onOpenChannel }: DiscoverViewProps) {
  const { state, toggleSubscribeChannel, importRssFeed, mergeEpisodes, showToast } = useAppState();
  const { playEpisode } = useAudioEngine();

  const [catalog, setCatalog] = useState<SheetCatalog>(
    () => readCachedSheetCatalog() ?? buildFallbackCatalog()
  );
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

  const syncSpreadsheet = async (force = false) => {
    setRefreshing(true);
    try {
      const next = await fetchLydraSheetCatalog(force);
      setCatalog(next);
      if (force) {
        showToast(
          next.fromFallback
            ? 'Catálogo local atualizado.'
            : `Planilha sincronizada (${next.allChannels.length} podcasts).`
        );
      }
    } finally {
      setRefreshing(false);
    }
  };

  useEffect(() => {
    syncSpreadsheet(false);
  }, []);

  const subscribedKeys = useMemo(() => {
    const keys = new Set<string>();
    state.subscribedChannels.forEach((c) => {
      keys.add(c.id);
      const norm = normalizeFeedUrlKey(c.feedUrl);
      if (norm) keys.add(norm);
    });
    return keys;
  }, [state.subscribedChannels]);

  const isSub = (ch: PodcastChannel) =>
    subscribedKeys.has(ch.id) || subscribedKeys.has(normalizeFeedUrlKey(ch.feedUrl));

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
        viewMode={viewMode}
        refreshing={refreshing}
        onExpandSearch={() => setIsSearchExpanded(true)}
        onCloseSearch={() => {
          setIsSearchExpanded(false);
          setQuery('');
        }}
        onQueryChange={setQuery}
        onCountryChange={setCountry}
        onToggleViewMode={() => setViewMode((m) => (m === 'grid' ? 'list' : 'grid'))}
        onRefresh={() => syncSpreadsheet(true)}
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
