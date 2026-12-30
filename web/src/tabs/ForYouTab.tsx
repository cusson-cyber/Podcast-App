import { useState } from 'react';
import { Globe } from 'lucide-react';
import { ForYouArtworkCarousel } from '../components/ForYouArtworkCarousel';
import {
  ForYouCardInlineDrawer,
  type ForYouDrawerMode,
} from '../components/ForYouCardInlineDrawer';
import { ForYouFixedControls } from '../components/ForYouFixedControls';
import {
  ForYouHeaderAndPills,
  ForYouModalsHost,
} from '../components/ForYouHeaderAndModals';
import { MutedShowUndoBar, MutedShowsModal } from '../components/MutedShowsModal';
import { PodcastArtwork } from '../components/PodcastArtwork';
import type { ForYouRecommendation } from '../services/forYouEngine';
import { dismissMutedUndo, unmuteAllShows, unmuteShow } from '../services/mutedShowsStore';
import { isEpisodeFromSubscribedChannel } from '../services/subscriptionMatch';
import { useForYouController } from '../services/useForYouController';
import type { PodcastChannel, PodcastEpisode } from '../types/models';

interface ForYouTabProps {
  onOpenEpisode: (episode: PodcastEpisode) => void;
  onOpenChannel: (channel: PodcastChannel) => void;
  onOpenSettings: () => void;
}

export function ForYouTab({
  onOpenEpisode,
  onOpenChannel,
  onOpenSettings,
}: ForYouTabProps) {
  const ctrl = useForYouController();
  const { state, audio, activeRec, items, safeIndex } = ctrl;

  const [showFilters, setShowFilters] = useState(false);
  const [showCategoryPicker, setShowCategoryPicker] = useState(false);
  const [showQueueModal, setShowQueueModal] = useState(false);
  const [showMutedModal, setShowMutedModal] = useState(false);
  const [quoteRec, setQuoteRec] = useState<ForYouRecommendation | null>(null);
  const [drawerMode, setDrawerMode] = useState<ForYouDrawerMode | null>(null);

  const anyModalOpen = Boolean(
    showCategoryPicker || showFilters || showQueueModal || showMutedModal || ctrl.hookModalRec || quoteRec
  );

  const activeEpId = audio.currentItem?.kind === 'episode' ? audio.currentItem.episode.id : null;
  const ep = activeRec?.episode ?? null;
  const isCurrent = Boolean(ep && activeEpId === ep.id);
  const savedPos = ep ? state.episodeProgress[ep.id] ?? 0 : 0;
  const displayPos = isCurrent ? audio.positionMs : savedPos;
  const displayMax = (isCurrent ? audio.durationMs : 0) || ep?.fullDurationMs || 1;

  const openChannel = (rec: ForYouRecommendation) => {
    const e = rec.episode;
    onOpenChannel({
      id: e.channelId,
      title: e.creatorName,
      author: e.creatorName,
      feedUrl: e.feedUrl,
      imageUrl: e.creatorAvatar,
      category: rec.category,
      language: e.language,
      country: e.country,
    });
  };

  return (
    <div className="foryou-immersive-root" data-testid="foryou_immersive_tab">
      {ep && (
        <>
          <PodcastArtwork
            src={ep.creatorAvatar}
            alt=""
            title={ep.creatorName}
            author={ep.creatorName}
            feedUrl={ep.feedUrl}
            ariaHidden
            className="foryou-immersive-bg"
          />
          <div className="foryou-immersive-scrim" aria-hidden="true" />
        </>
      )}

      <div className="foryou-fixed-top">
        <ForYouHeaderAndPills
          totalCount={ctrl.recommendations.length}
          selectedCategory={state.forYouCategory}
          country={state.forYouCountry}
          language={state.forYouLanguage || 'Todas'}
          duration={state.forYouDuration}
          autoPlayNext={state.autoPlayNext}
          hasExternalActive={
            ctrl.externalEpisodes.length > 0 ||
            ctrl.isSearchingExternal ||
            Boolean(ctrl.externalError)
          }
          isSearchingExternal={ctrl.isSearchingExternal}
          externalError={ctrl.externalError}
          externalCount={ctrl.externalEpisodes.length}
          showNoticeBanner={ctrl.showNoticeBanner}
          onToggleNoticeBanner={() => ctrl.setShowNoticeBanner((v) => !v)}
          onRefresh={() => {
            ctrl.setRefreshSalt((s) => s + 1);
            ctrl.setVisibleCount(14);
            ctrl.setActiveIndex(0);
            ctrl.runExternalSearch(
              state.forYouCategory,
              state.forYouCountry,
              state.forYouLanguage || 'Todas',
              true
            );
            ctrl.showToast('Recomendações atualizadas.');
          }}
          onToggleAutoplay={() => {
            const next = !state.autoPlayNext;
            ctrl.setPlaybackPrefs({ autoPlayNext: next });
            ctrl.showToast(next ? 'Autoplay ativado.' : 'Autoplay desativado.');
          }}
          onOpenSettings={onOpenSettings}
          onOpenCategoryPicker={() => setShowCategoryPicker(true)}
          onOpenFilters={() => setShowFilters(true)}
        />
      </div>

      {!activeRec || !ep ? (
        <div className="foryou-empty-stage">
          <div className="card" style={{ textAlign: 'center', padding: 24, maxWidth: 400 }}>
            <p style={{ margin: '0 0 12px', color: 'var(--text-secondary)', fontSize: 14 }}>
              {ctrl.isSearchingExternal
                ? 'A procurar episódios personalizados nos diretórios externos...'
                : 'Nenhum episódio corresponde aos filtros ativos.'}
            </p>
            <div style={{ display: 'flex', justifyContent: 'center', gap: 8, flexWrap: 'wrap' }}>
              <button
                type="button"
                className="btn-primary"
                onClick={() =>
                  ctrl.runExternalSearch(
                    state.forYouCategory,
                    state.forYouCountry,
                    state.forYouLanguage || 'Todas',
                    true
                  )
                }
              >
                <Globe size={15} /> Buscar fora do LydraCast
              </button>
              <button
                type="button"
                className="btn-secondary"
                onClick={() => {
                  ctrl.setExternalEpisodes([]);
                  ctrl.setForYouFilter('Todos', 'Todos', 'Todas', 'all');
                  ctrl.setActiveIndex(0);
                }}
              >
                Limpar filtros
              </button>
            </div>
          </div>
        </div>
      ) : (
        <>
          <ForYouArtworkCarousel
            items={items}
            activeIndex={safeIndex}
            disableKeyboard={anyModalOpen}
            onActiveIndexChange={(idx) => {
              setDrawerMode(null);
              ctrl.handleSlideChange(idx);
            }}
            onCenterArtworkTap={ctrl.handleTogglePlay}
          />

          <ForYouFixedControls
            rec={activeRec}
            activeIndex={safeIndex}
            totalItems={items.length}
            isCurrent={isCurrent}
            isPlaying={audio.isPlaying}
            isBuffering={audio.isBuffering}
            positionMs={audio.positionMs}
            durationMs={audio.durationMs}
            savedPosMs={savedPos}
            playbackSpeed={audio.playbackSpeed}
            isLiked={ctrl.likedSet.has(ep.id)}
            isQueued={state.queue.includes(ep.id)}
            isBookmarked={state.bookmarks.some((b) => b.episodeId === ep.id)}
            isSubscribed={isEpisodeFromSubscribedChannel(state.subscribedChannels, ep)}
            drawerMode={drawerMode}
            getSignalLevel={audio.getSignalLevel}
            onTogglePlayPause={() => ctrl.handleTogglePlay(activeRec)}
            onSeekToMs={(ms) => (isCurrent ? audio.seekToMs(ms) : ctrl.activateEpisodeForRec(activeRec, ms))}
            onSeekByMs={(delta) =>
              isCurrent
                ? audio.seekByMs(delta)
                : ctrl.activateEpisodeForRec(
                    activeRec,
                    Math.max(0, Math.min(displayMax, savedPos + delta))
                  )
            }
            onCycleSpeed={ctrl.cycleSpeed}
            onDislike={() => {
              setDrawerMode(null);
              ctrl.dislikeActive(activeRec);
            }}
            onToggleLike={() => ctrl.likeActive(activeRec)}
            onOpenDescriptionHook={() => ctrl.handleOpenHookModal(activeRec)}
            onOpenChannel={() => openChannel(activeRec)}
            onOpenQueueModal={() => setShowQueueModal(true)}
            onToggleSubscribe={() => ctrl.subscribeActive(activeRec)}
            onToggleQueue={() => {
              ctrl.mergeEpisodes([ep]);
              ctrl.toggleQueue(ep.id);
            }}
            onBookmark={() => {
              ctrl.mergeEpisodes([ep]);
              ctrl.addBookmark(ep, displayPos, 'Guardado de Para Você');
            }}
            onToggleDrawer={(mode) => setDrawerMode((m) => (m === mode ? null : mode))}
            onShare={() => setQuoteRec(activeRec)}
          />

          {drawerMode && (
            <div className="foryou-drawer-overlay" onClick={() => setDrawerMode(null)}>
              <div className="foryou-drawer-sheet" onClick={(e) => e.stopPropagation()}>
                <ForYouCardInlineDrawer
                  episode={ep}
                  initialMode={drawerMode}
                  onClose={() => setDrawerMode(null)}
                  onOpenEpisode={(e) => {
                    ctrl.mergeEpisodes([e]);
                    onOpenEpisode(e);
                  }}
                  onOpenSettings={onOpenSettings}
                />
              </div>
            </div>
          )}
        </>
      )}

      <ForYouModalsHost
        showCategoryPicker={showCategoryPicker}
        showFilters={showFilters}
        showQueueModal={showQueueModal}
        hookModalRec={ctrl.hookModalRec}
        quoteRec={quoteRec}
        categories={ctrl.categories}
        selectedCategory={state.forYouCategory}
        country={state.forYouCountry}
        language={state.forYouLanguage || 'Todas'}
        duration={state.forYouDuration}
        isUsingExternal={ctrl.externalEpisodes.length > 0}
        items={items}
        activeEpId={activeEpId}
        historyEpisodes={ctrl.historyEpisodes}
        aiHooks={ctrl.aiHooks}
        loadingHookId={ctrl.loadingHookId}
        isPlaying={audio.isPlaying}
        positionMs={audio.positionMs}
        episodeProgress={state.episodeProgress}
        onSelectCategory={(cat) => {
          ctrl.setForYouFilter(state.forYouCountry, cat, state.forYouLanguage, state.forYouDuration);
          ctrl.setExternalEpisodes([]);
          ctrl.setVisibleCount(14);
          ctrl.setActiveIndex(0);
        }}
        onReorderCategories={ctrl.setCatOrder}
        onApplyFilters={(country, category, language, duration) => {
          ctrl.setForYouFilter(country, category, language, duration);
          ctrl.setExternalEpisodes([]);
          ctrl.setVisibleCount(14);
          ctrl.setActiveIndex(0);
        }}
        onForceExternalSearch={() =>
          ctrl.runExternalSearch(
            state.forYouCategory,
            state.forYouCountry,
            state.forYouLanguage || 'Todas',
            true
          )
        }
        onSelectRecommendation={(idx) => {
          setDrawerMode(null);
          ctrl.handleSlideChange(idx);
        }}
        onPlayHistoryEpisode={(hEp) =>
          audio.playEpisode(hEp, 0).catch(() => ctrl.showToast('Áudio indisponível.'))
        }
        onJumpToKeyMoment={ctrl.handleJumpToKeyMoment}
        onMoreLikeThis={ctrl.boostSimilar}
        onTogglePlay={ctrl.handleTogglePlay}
        onOpenFullEpisode={(fullEp) => {
          ctrl.mergeEpisodes([fullEp]);
          onOpenEpisode(fullEp);
        }}
        onCloseAll={(which) => {
          if (which === 'cat') setShowCategoryPicker(false);
          else if (which === 'filters') setShowFilters(false);
          else if (which === 'queue') setShowQueueModal(false);
          else if (which === 'hook') ctrl.setHookModalRec(null);
          else setQuoteRec(null);
        }}
        mutedCount={ctrl.mutedShows.length}
        onOpenMutedShows={() => setShowMutedModal(true)}
      />

      <MutedShowUndoBar
        entry={ctrl.lastMutedEvent}
        onUndo={(entry) => unmuteShow(entry.key)}
        onDismiss={dismissMutedUndo}
        aboveBottomNav
      />

      {showMutedModal && (
        <MutedShowsModal
          mutedShows={ctrl.mutedShows}
          onUnmute={(entry) => unmuteShow(entry.key)}
          onUnmuteAll={unmuteAllShows}
          onClose={() => setShowMutedModal(false)}
        />
      )}
    </div>
  );
}
