import { ChevronUp } from 'lucide-react';
import type { DiscoveryCategoryMode, DiscoveryRegion, PodcastChannel } from '../types/models';
import { getRegionLabel } from '../services/curatedRegionService';
import { CuratedPodcastCard, DiscoverListRow } from './DiscoverCatalogSections';

interface DiscoverSectionsBodyProps {
  isQueryActive: boolean;
  query: string;
  viewMode: 'grid' | 'list';
  selectedRegion: DiscoveryRegion;
  selectedCat: string;
  categoryMode: DiscoveryCategoryMode;
  activeMultiCount: number;
  refreshing: boolean;
  catalogCount: number;
  isRssLoading: boolean;
  rssSearchError: string;
  directRssChannel: PodcastChannel | null;
  localMatches: PodcastChannel[];
  isAppleSearching: boolean;
  appleResults: PodcastChannel[];
  curadoriaSection: PodcastChannel[];
  destaquesLocaisSection: PodcastChannel[];
  trendingSection: PodcastChannel[];
  recommendedSection: PodcastChannel[];
  destaquesSection: PodcastChannel[];
  novosSection: PodcastChannel[];
  topChartsSection: PodcastChannel[];
  expandedList: PodcastChannel[];
  previewingId: string | null;
  isSubscribed: (ch: PodcastChannel) => boolean;
  onOpenChannel: (ch: PodcastChannel) => void;
  onPreview: (ch: PodcastChannel) => void;
  onToggleSubscribe: (ch: PodcastChannel) => void;
  onCollapseExpanded: () => void;
}

export function DiscoverSectionsBody({
  isQueryActive,
  query,
  viewMode,
  selectedRegion,
  selectedCat,
  categoryMode,
  activeMultiCount,
  refreshing,
  catalogCount,
  isRssLoading,
  rssSearchError,
  directRssChannel,
  localMatches,
  isAppleSearching,
  appleResults,
  curadoriaSection,
  destaquesLocaisSection,
  trendingSection,
  recommendedSection,
  destaquesSection,
  novosSection,
  topChartsSection,
  expandedList,
  previewingId,
  isSubscribed,
  onOpenChannel,
  onPreview,
  onToggleSubscribe,
  onCollapseExpanded,
}: DiscoverSectionsBodyProps) {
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
              isSubscribed={isSubscribed(ch)}
              onOpen={onOpenChannel}
              onToggleSubscribe={onToggleSubscribe}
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
                isSubscribed={isSubscribed(ch)}
                fillWidth
                onOpen={onOpenChannel}
                onToggleSubscribe={onToggleSubscribe}
              />
            ))}
          </div>
        ) : (
          <div className="radio-list">
            {list.map((ch) => (
              <DiscoverListRow
                key={`${title}_${ch.feedUrl}`}
                channel={ch}
                isSubscribed={isSubscribed(ch)}
                previewing={previewingId === ch.id}
                onOpen={onOpenChannel}
                onPreview={onPreview}
                onToggleSubscribe={onToggleSubscribe}
              />
            ))}
          </div>
        )}
      </section>
    );
  };

  if (isQueryActive) {
    return (
      <div style={{ display: 'grid', gap: 12 }}>
        {isRssLoading && <div className="card">A validar feed RSS direto...</div>}
        {rssSearchError && <div className="card" style={{ color: 'var(--live-red)' }}>{rssSearchError}</div>}
        {directRssChannel && (
          <div>
            <h2 className="discover-section-title">Feed RSS Direto</h2>
            <DiscoverListRow
              channel={directRssChannel}
              isSubscribed={isSubscribed(directRssChannel)}
              previewing={previewingId === directRssChannel.id}
              onOpen={onOpenChannel}
              onPreview={onPreview}
              onToggleSubscribe={onToggleSubscribe}
            />
          </div>
        )}
        {localMatches.length > 0 && renderGridOrListSection(`No catálogo (${localMatches.length})`, localMatches)}
        {isAppleSearching && <div className="card">A pesquisar no diretório Apple Podcasts...</div>}
        {appleResults.length > 0 && renderGridOrListSection(`Apple Podcasts (${appleResults.length})`, appleResults)}
        {!isRssLoading &&
          !isAppleSearching &&
          !directRssChannel &&
          localMatches.length === 0 &&
          appleResults.length === 0 &&
          !rssSearchError && (
            <div className="card" style={{ textAlign: 'center', padding: 24, color: 'var(--text-secondary)', fontSize: 13 }}>
              {query.trim().length < 2
                ? 'Digite pelo menos 2 caracteres para pesquisar no diretório Apple.'
                : `Nenhum podcast encontrado para "${query.trim()}".`}
            </div>
          )}
      </div>
    );
  }

  return (
    <>
      {catalogCount === 0 && !refreshing && (
        <div className="card" style={{ textAlign: 'center', padding: 24, color: 'var(--text-secondary)', fontSize: 13 }}>
          Nenhum podcast curado encontrado para {getRegionLabel(selectedRegion)}.
        </div>
      )}

      {categoryMode === 'expanded' ? (
        <section data-testid="discover_expanded_section">
          <div className="discover-expanded-header">
            <h2 className="discover-section-title" style={{ margin: 0 }}>
              Todas as categorias ({expandedList.length})
            </h2>
            <button
              type="button"
              className="discover-collapse-btn"
              onClick={onCollapseExpanded}
              data-testid="discover_collapse_expanded_btn"
            >
              <ChevronUp size={16} /> Recolher
            </button>
          </div>
          <div className="discover-grid-cards">
            {expandedList.map((ch) => (
              <CuratedPodcastCard
                key={`exp_${ch.feedUrl}`}
                channel={ch}
                isSubscribed={isSubscribed(ch)}
                fillWidth
                onOpen={onOpenChannel}
                onToggleSubscribe={onToggleSubscribe}
              />
            ))}
          </div>
        </section>
      ) : (
        <>
          {renderHorizontalSection(
            activeMultiCount > 0
              ? `Curadoria (${activeMultiCount} categorias)`
              : selectedCat === 'Todos'
                ? 'Curadoria em Destaque'
                : `Curadoria para ${selectedCat}`,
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
                    isSubscribed={isSubscribed(ch)}
                    previewing={previewingId === ch.id}
                    onOpen={onOpenChannel}
                    onPreview={onPreview}
                    onToggleSubscribe={onToggleSubscribe}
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
    </>
  );
}
