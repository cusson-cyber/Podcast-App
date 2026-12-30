import {
  Bell,
  ChevronDown,
  Filter,
  Globe,
  Pause,
  Play,
  RefreshCw,
  Settings,
  SlidersHorizontal,
  X,
} from 'lucide-react';
import { ForYouFiltersModal } from './ForYouFiltersModal';
import {
  ForYouCategoryPickerModal,
  ForYouDescriptionHookModal,
  ForYouQueueHistoryModal,
} from './ForYouModals';
import { QuoteCardModal } from './QuoteCardModal';
import type { ForYouAiHook, ForYouRecommendation } from '../services/forYouEngine';
import type { ForYouDurationFilter, PodcastEpisode } from '../types/models';

const DURATION_LABEL: Record<ForYouDurationFilter, string> = {
  all: 'Duração',
  short: 'Até 15m',
  medium: '15–45m',
  long: '45m+',
};

export function ForYouHeaderAndPills({
  totalCount,
  selectedCategory,
  country,
  language,
  duration,
  autoPlayNext,
  hasExternalActive,
  isSearchingExternal,
  externalError,
  externalCount,
  showNoticeBanner,
  onToggleNoticeBanner,
  onRefresh,
  onToggleAutoplay,
  onOpenSettings,
  onOpenCategoryPicker,
  onOpenFilters,
}: {
  totalCount: number;
  selectedCategory: string;
  country: string;
  language: string;
  duration: ForYouDurationFilter;
  autoPlayNext: boolean;
  hasExternalActive: boolean;
  isSearchingExternal: boolean;
  externalError: string | null;
  externalCount: number;
  showNoticeBanner: boolean;
  onToggleNoticeBanner: () => void;
  onRefresh: () => void;
  onToggleAutoplay: () => void;
  onOpenSettings: () => void;
  onOpenCategoryPicker: () => void;
  onOpenFilters: () => void;
}) {
  const hasCustomFilters =
    country !== 'Todos' || (language || 'Todas') !== 'Todas' || duration !== 'all';
  const hasCategoryFilter = selectedCategory !== 'Todos';

  return (
    <>
      <header className="page-header" style={{ marginBottom: 0, flexShrink: 0 }}>
        <div>
          <h1 className="page-title">Para Você</h1>
          <p className="page-subtitle" style={{ fontSize: 12 }}>
            {totalCount} recomendaç{totalCount === 1 ? 'ão' : 'ões'}
          </p>
        </div>
        <div className="foryou-header-actions">
          <button
            type="button"
            className="touch-target"
            style={{ position: 'relative', color: hasExternalActive ? 'var(--ai)' : 'var(--text-secondary)' }}
            onClick={onToggleNoticeBanner}
            aria-label="Notificações de catálogo"
            data-testid="foryou_notifications_btn"
          >
            <Bell size={19} />
            {hasExternalActive && !showNoticeBanner && <span className="foryou-bell-dot" />}
          </button>

          <button
            type="button"
            className="touch-target"
            onClick={onRefresh}
            aria-label="Atualizar recomendações"
            style={{ color: 'var(--primary)' }}
            data-testid="foryou_refresh_btn"
          >
            <RefreshCw size={19} className={isSearchingExternal ? 'spin' : undefined} />
          </button>

          <button
            type="button"
            className="foryou-autoplay-btn"
            onClick={onToggleAutoplay}
            aria-label={autoPlayNext ? 'Desativar autoplay' : 'Ativar autoplay'}
            title="Autoplay próximo episódio"
            data-testid="foryou_autoplay_switch"
          >
            <span className={`foryou-autoplay-track${autoPlayNext ? ' on' : ''}`}>
              <span className="foryou-autoplay-thumb">
                {autoPlayNext ? <Play size={10} /> : <Pause size={10} />}
              </span>
            </span>
          </button>

          <button
            type="button"
            className="icon-btn-uniform"
            onClick={onOpenSettings}
            aria-label="Definições"
          >
            <Settings size={19} />
          </button>
        </div>
      </header>

      <div className="foryou-pill-pair" style={{ flexShrink: 0 }}>
        <button
          type="button"
          className={`foryou-pill-btn${hasCategoryFilter ? ' active' : ''}`}
          onClick={onOpenCategoryPicker}
          data-testid="foryou_all_categories_btn"
        >
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: 6, minWidth: 0 }}>
            <Filter size={14} />
            <span className="truncate-1">{hasCategoryFilter ? selectedCategory : 'Todas categorias'}</span>
          </span>
          <ChevronDown size={15} />
        </button>
        <button
          type="button"
          className={`foryou-pill-btn${hasCustomFilters || externalCount > 0 ? ' active' : ''}`}
          onClick={onOpenFilters}
          data-testid="foryou_open_filters_btn"
        >
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: 6, minWidth: 0 }}>
            <SlidersHorizontal size={14} />
            <span className="truncate-1">
              {hasCustomFilters
                ? [
                    country !== 'Todos' ? country : null,
                    (language || 'Todas') !== 'Todas' ? language : null,
                    duration !== 'all' ? DURATION_LABEL[duration] : null,
                  ]
                    .filter(Boolean)
                    .join(' · ')
                : 'Filtros'}
            </span>
          </span>
          <ChevronDown size={15} />
        </button>
      </div>

      {showNoticeBanner && (
        <div className="foryou-notice-banner" data-testid="foryou_external_notice_banner">
          <Globe size={18} style={{ color: 'var(--ai)', flexShrink: 0 }} />
          <div style={{ flex: 1, minWidth: 0 }}>
            <div style={{ fontSize: 12, fontWeight: 800 }} className="truncate-1">
              {isSearchingExternal
                ? `A procurar "${selectedCategory}" fora do LydraCast...`
                : externalError
                  ? 'Pesquisa no catálogo externo'
                  : externalCount > 0
                    ? `Catálogo externo ativo (${externalCount} episódios)`
                    : 'Conteúdo do repositório LydraCast'}
            </div>
            <div style={{ fontSize: 11, color: 'var(--text-secondary)' }} className="truncate-1">
              {externalError || 'Combine Biblioteca, LydraCast e Apple Podcasts em tempo real.'}
            </div>
          </div>
          <button type="button" className="touch-target" onClick={onToggleNoticeBanner} aria-label="Ocultar aviso">
            <X size={16} />
          </button>
        </div>
      )}
    </>
  );
}

export function ForYouModalsHost({
  showCategoryPicker,
  showFilters,
  showQueueModal,
  hookModalRec,
  quoteRec,
  categories,
  selectedCategory,
  country,
  language,
  duration,
  isUsingExternal,
  items,
  activeEpId,
  historyEpisodes,
  aiHooks,
  loadingHookId,
  isPlaying,
  positionMs,
  episodeProgress,
  onSelectCategory,
  onReorderCategories,
  onApplyFilters,
  onForceExternalSearch,
  onSelectRecommendation,
  onPlayHistoryEpisode,
  onJumpToKeyMoment,
  onMoreLikeThis,
  onTogglePlay,
  onOpenFullEpisode,
  onCloseAll,
  mutedCount = 0,
  onOpenMutedShows,
}: {
  showCategoryPicker: boolean;
  showFilters: boolean;
  showQueueModal: boolean;
  hookModalRec: ForYouRecommendation | null;
  quoteRec: ForYouRecommendation | null;
  categories: string[];
  selectedCategory: string;
  country: string;
  language: string;
  duration: ForYouDurationFilter;
  isUsingExternal: boolean;
  items: ForYouRecommendation[];
  activeEpId: string | null;
  historyEpisodes: PodcastEpisode[];
  aiHooks: Record<string, ForYouAiHook>;
  loadingHookId: string | null;
  isPlaying: boolean;
  positionMs: number;
  episodeProgress: Record<string, number>;
  onSelectCategory: (cat: string) => void;
  onReorderCategories: (ordered: string[]) => void;
  onApplyFilters: (c: string, cat: string, lang: string, dur: ForYouDurationFilter) => void;
  onForceExternalSearch: () => void;
  onSelectRecommendation: (idx: number, rec: ForYouRecommendation) => void;
  onPlayHistoryEpisode: (ep: PodcastEpisode) => void;
  onJumpToKeyMoment: (rec: ForYouRecommendation, ms: number) => void;
  onMoreLikeThis: (rec: ForYouRecommendation) => void;
  onTogglePlay: (rec: ForYouRecommendation) => void;
  onOpenFullEpisode: (ep: PodcastEpisode) => void;
  onCloseAll: (which: 'cat' | 'filters' | 'queue' | 'hook' | 'quote') => void;
  mutedCount?: number;
  onOpenMutedShows?: () => void;
}) {
  return (
    <>
      {showCategoryPicker && (
        <ForYouCategoryPickerModal
          categories={categories}
          selectedCategory={selectedCategory}
          onSelectCategory={onSelectCategory}
          onReorderCategories={onReorderCategories}
          onClose={() => onCloseAll('cat')}
        />
      )}
      {showFilters && (
        <ForYouFiltersModal
          country={country}
          category={selectedCategory}
          language={language}
          duration={duration}
          isUsingExternal={isUsingExternal}
          onApply={onApplyFilters}
          onForceExternalSearch={onForceExternalSearch}
          mutedCount={mutedCount}
          onOpenMutedShows={onOpenMutedShows}
          onClose={() => onCloseAll('filters')}
        />
      )}
      {showQueueModal && (
        <ForYouQueueHistoryModal
          recommendations={items}
          activeEpisodeId={activeEpId}
          historyEpisodes={historyEpisodes}
          onSelectRecommendation={onSelectRecommendation}
          onPlayHistoryEpisode={onPlayHistoryEpisode}
          onClose={() => onCloseAll('queue')}
        />
      )}
      {hookModalRec && (
        <ForYouDescriptionHookModal
          rec={hookModalRec}
          hook={aiHooks[hookModalRec.episode.id]}
          isLoadingHook={loadingHookId === hookModalRec.episode.id}
          isPlaying={activeEpId === hookModalRec.episode.id && isPlaying}
          onJumpToKeyMoment={onJumpToKeyMoment}
          onMoreLikeThis={onMoreLikeThis}
          onTogglePlay={onTogglePlay}
          onOpenFullEpisode={onOpenFullEpisode}
          onClose={() => onCloseAll('hook')}
        />
      )}
      {quoteRec && (
        <QuoteCardModal
          episode={quoteRec.episode}
          timestampMs={
            activeEpId === quoteRec.episode.id
              ? positionMs
              : episodeProgress[quoteRec.episode.id] ?? quoteRec.keyMomentMs
          }
          onClose={() => onCloseAll('quote')}
        />
      )}
    </>
  );
}
