import { lazy, Suspense, useCallback, useEffect, useMemo, useState } from 'react';
import { MiniPlayer } from './components/MiniPlayer';
import { NavShell } from './components/NavShell';
import { UpNextQueueSheet } from './components/PlayerSheets';
import { PlayerSurface } from './components/PlayerSurface';
import { AppStateProvider, useAppState } from './services/appState';
import { AudioEngineProvider, useAudioEngine } from './services/audioEngine';
import { getChannelProfileKey } from './services/ratingService';
import { formatDurationMs } from './services/rssAndProxy';
import { isEpisodeFromSubscribedChannel } from './services/subscriptionMatch';
import type { AppScreen, PodcastEpisode } from './types/models';

const FullPlayerModal = lazy(() =>
  import('./components/FullPlayerModal').then((m) => ({ default: m.FullPlayerModal }))
);
const AiInsightsView = lazy(() =>
  import('./views/AiInsightsView').then((m) => ({ default: m.AiInsightsView }))
);
const ChannelDetailView = lazy(() =>
  import('./views/ChannelDetailView').then((m) => ({ default: m.ChannelDetailView }))
);
const DiscoverView = lazy(() =>
  import('./views/DiscoverView').then((m) => ({ default: m.DiscoverView }))
);
const EpisodeDetailView = lazy(() =>
  import('./views/EpisodeDetailView').then((m) => ({ default: m.EpisodeDetailView }))
);
const ForYouTab = lazy(() =>
  import('./tabs/ForYouTab').then((m) => ({ default: m.ForYouTab }))
);
const InboxView = lazy(() =>
  import('./views/InboxView').then((m) => ({ default: m.InboxView }))
);
const LiveRoomView = lazy(() =>
  import('./views/LiveRoomsView').then((m) => ({ default: m.LiveRoomView }))
);
const LiveRoomsHubView = lazy(() =>
  import('./views/LiveRoomsView').then((m) => ({ default: m.LiveRoomsHubView }))
);
const FiltersView = lazy(() =>
  import('./views/FiltersView').then((m) => ({ default: m.FiltersView }))
);
const HistoryView = lazy(() =>
  import('./views/PlaylistsFiltersViews').then((m) => ({ default: m.HistoryView }))
);
const PlaylistsView = lazy(() =>
  import('./views/PlaylistsFiltersViews').then((m) => ({ default: m.PlaylistsView }))
);
const PodcastsView = lazy(() =>
  import('./views/PodcastsView').then((m) => ({ default: m.PodcastsView }))
);
const ProfileView = lazy(() =>
  import('./views/ProfileView').then((m) => ({ default: m.ProfileView }))
);
const RadioDetailView = lazy(() =>
  import('./views/RadioDetailView').then((m) => ({ default: m.RadioDetailView }))
);
const RadiosView = lazy(() =>
  import('./views/RadiosView').then((m) => ({ default: m.RadiosView }))
);
const SettingsView = lazy(() =>
  import('./views/SettingsView').then((m) => ({ default: m.SettingsView }))
);
const SmartFolderDetailView = lazy(() =>
  import('./views/SmartFoldersView').then((m) => ({ default: m.SmartFolderDetailView }))
);
const SmartFoldersView = lazy(() =>
  import('./views/SmartFoldersView').then((m) => ({ default: m.SmartFoldersView }))
);

function LydraShell({
  updateAvailable,
  onApplyUpdate,
}: {
  updateAvailable: boolean;
  onApplyUpdate: () => void;
}) {
  const { state, toast, handoffCandidate, dismissHandoff, mergeEpisodes, recordProgress, flushSync } =
    useAppState();
  const { currentItem, playEpisode } = useAudioEngine();
  const [screen, setScreen] = useState<AppScreen>({ name: 'tab', tab: 'podcasts' });
  const [showFullPlayer, setShowFullPlayer] = useState(false);
  const [showQueueSheet, setShowQueueSheet] = useState(false);

  const inboxCount = useMemo(() => {
    const archived = new Set(state.archivedEpisodeIds);
    const completed = new Set(state.completedEpisodeIds);
    return state.episodes.filter(
      (ep) =>
        isEpisodeFromSubscribedChannel(state.subscribedChannels, ep) &&
        !archived.has(ep.id) &&
        !completed.has(ep.id)
    ).length;
  }, [state.archivedEpisodeIds, state.completedEpisodeIds, state.episodes, state.subscribedChannels]);

  const openEpisode = (episode: PodcastEpisode) => setScreen({ name: 'episode_detail', episode });
  const goBackToPodcasts = () => setScreen({ name: 'tab', tab: 'podcasts' });

  const handoffEpisode = handoffCandidate
    ? state.episodes.find((e) => e.id === handoffCandidate.episodeId) ??
      handoffCandidate.snapshotEpisode
    : undefined;

  const detailMode =
    screen.name === 'episode_detail' ||
    screen.name === 'channel_detail' ||
    screen.name === 'radio_detail' ||
    screen.name === 'live_room' ||
    screen.name === 'smart_folder_detail';
  const isForYouImmersive = screen.name === 'tab' && screen.tab === 'foryou';

  return (
    <>
      <NavShell
        screen={screen}
        onNavigate={(next) => {
          setShowFullPlayer(false);
          setScreen(next);
        }}
        updateAvailable={updateAvailable}
        onApplyUpdate={onApplyUpdate}
        hasPlayer={Boolean(currentItem)}
        detailMode={detailMode}
        immersive={isForYouImmersive}
        inboxCount={inboxCount}
        rightPane={
          <PlayerSurface
            variant="docked"
            onOpenEpisodeDetail={openEpisode}
            onOpenChannel={(channel) => setScreen({ name: 'channel_detail', channel })}
            onOpenHistory={() => setScreen({ name: 'history' })}
            onExplorePodcasts={() => setScreen({ name: 'tab', tab: 'discover' })}
            onOpenSettings={() => setScreen({ name: 'settings' })}
          />
        }
      >
        {handoffCandidate && handoffEpisode && (
          <div
            className="card"
            style={{
              borderColor: 'var(--primary)',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              gap: 10,
              marginBottom: 14,
              flexWrap: 'wrap',
            }}
          >
            <div style={{ minWidth: 0, flex: 1 }}>
              <div style={{ fontSize: 11, fontWeight: 800, color: 'var(--primary)' }}>
                CONTINUAR DE {handoffCandidate.deviceName.toUpperCase()}
              </div>
              <div style={{ fontSize: 13, fontWeight: 700 }} className="truncate-1">
                {handoffEpisode.title} ({formatDurationMs(handoffCandidate.positionMs)})
              </div>
            </div>
            <div style={{ display: 'flex', gap: 6 }}>
              <button
                type="button"
                className="btn-primary"
                onClick={() => {
                  mergeEpisodes([handoffEpisode]);
                  recordProgress(handoffEpisode.id, handoffCandidate.positionMs, handoffEpisode);
                  playEpisode(handoffEpisode, handoffCandidate.positionMs);
                  dismissHandoff();
                  flushSync(handoffEpisode, handoffCandidate.positionMs);
                }}
              >
                Retomar
              </button>
              <button type="button" className="btn-secondary" onClick={dismissHandoff}>
                Fechar
              </button>
            </div>
          </div>
        )}

        <Suspense fallback={<div className="card" style={{ textAlign: 'center', padding: 24, fontSize: 13, color: 'var(--text-secondary)' }}>A carregar...</div>}>
        {screen.name === 'settings' ? (
          <SettingsView onBack={() => setScreen({ name: 'tab', tab: 'profile' })} />
        ) : screen.name === 'ai_insights' ? (
          <AiInsightsView
            onOpenEpisode={openEpisode}
            onOpenSettings={() => setScreen({ name: 'settings' })}
          />
        ) : screen.name === 'radios' ? (
          <RadiosView
            onBack={goBackToPodcasts}
            onOpenRadioDetail={(radioId) => setScreen({ name: 'radio_detail', radioId })}
          />
        ) : screen.name === 'inbox' ? (
          <InboxView onBack={goBackToPodcasts} onOpenEpisode={openEpisode} />
        ) : screen.name === 'filters' ? (
          <FiltersView
            onOpenEpisode={openEpisode}
            onOpenChannel={(channel) => setScreen({ name: 'channel_detail', channel })}
            onNavigate={setScreen}
          />
        ) : screen.name === 'smart_folders' ? (
          <SmartFoldersView
            onBack={goBackToPodcasts}
            onOpenFolder={(folderId) => setScreen({ name: 'smart_folder_detail', folderId })}
          />
        ) : screen.name === 'smart_folder_detail' ? (
          <SmartFolderDetailView
            folderId={screen.folderId}
            onBack={() => setScreen({ name: 'smart_folders' })}
            onOpenEpisode={openEpisode}
          />
        ) : screen.name === 'playlists' ? (
          <PlaylistsView onBack={goBackToPodcasts} onOpenEpisode={openEpisode} />
        ) : screen.name === 'history' ? (
          <HistoryView onBack={goBackToPodcasts} onOpenEpisode={openEpisode} />
        ) : screen.name === 'live_streams' ? (
          <LiveRoomsHubView onOpenRoom={(roomId) => setScreen({ name: 'live_room', roomId })} />
        ) : screen.name === 'live_room' ? (
          <LiveRoomView
            roomId={screen.roomId}
            onBack={() => setScreen({ name: 'live_streams' })}
          />
        ) : screen.name === 'radio_detail' ? (
          <RadioDetailView
            radioId={screen.radioId}
            onBack={() => setScreen({ name: 'radios' })}
          />
        ) : screen.name === 'channel_detail' ? (
          <ChannelDetailView
            channel={screen.channel}
            onBack={goBackToPodcasts}
            onOpenEpisode={openEpisode}
          />
        ) : screen.name === 'episode_detail' ? (
          <EpisodeDetailView
            episode={screen.episode}
            onBack={goBackToPodcasts}
            onSelectEpisode={openEpisode}
            onOpenSettings={() => setScreen({ name: 'settings' })}
          />
        ) : screen.tab === 'podcasts' ? (
          <PodcastsView
            onNavigate={setScreen}
            onOpenChannel={(channel) => setScreen({ name: 'channel_detail', channel })}
            onOpenEpisode={openEpisode}
            inboxCount={inboxCount}
          />
        ) : screen.tab === 'discover' ? (
          <DiscoverView
            onOpenChannel={(channel) => setScreen({ name: 'channel_detail', channel })}
          />
        ) : screen.tab === 'filters' ? (
          <FiltersView
            onOpenEpisode={openEpisode}
            onOpenChannel={(channel) => setScreen({ name: 'channel_detail', channel })}
            onNavigate={setScreen}
          />
        ) : screen.tab === 'foryou' ? (
          <ForYouTab
            onOpenEpisode={openEpisode}
            onOpenChannel={(channel) => setScreen({ name: 'channel_detail', channel })}
            onOpenSettings={() => setScreen({ name: 'settings' })}
          />
        ) : (
          <ProfileView onNavigate={setScreen} />
        )}
        </Suspense>
      </NavShell>

      {!isForYouImmersive && (
        <MiniPlayer
          onOpenEpisode={openEpisode}
          onOpenRadios={() => setScreen({ name: 'radios' })}
          onOpenFullPlayer={() => setShowFullPlayer(true)}
          onOpenQueue={() => setShowQueueSheet(true)}
        />
      )}

      <Suspense fallback={null}>
        {showFullPlayer && (
          <FullPlayerModal
            onClose={() => setShowFullPlayer(false)}
            onOpenEpisodeDetail={openEpisode}
            onOpenChannel={(channel) => {
              setShowFullPlayer(false);
              setScreen({ name: 'channel_detail', channel });
            }}
            onOpenHistory={() => {
              setShowFullPlayer(false);
              setScreen({ name: 'history' });
            }}
            onOpenSettings={() => {
              setShowFullPlayer(false);
              setScreen({ name: 'settings' });
            }}
          />
        )}
      </Suspense>

      {showQueueSheet && <UpNextQueueSheet onClose={() => setShowQueueSheet(false)} />}

      {toast && (
        <div className="toast-bar" role="status" aria-live="polite">
          {toast}
        </div>
      )}
    </>
  );
}

function AudioBridge({
  updateAvailable,
  onApplyUpdate,
}: {
  updateAvailable: boolean;
  onApplyUpdate: () => void;
}) {
  const { state, recordProgress, markCompleted, setPlaybackPrefs, addListeningTime, flushSync } =
    useAppState();
  const [pendingNextEp, setPendingNextEp] = useState<PodcastEpisode | null>(null);

  const resolveChannelProfile = useCallback(
    (ep: PodcastEpisode) => {
      const key = getChannelProfileKey({
        id: ep.channelId,
        feedUrl: ep.feedUrl,
        title: ep.creatorName,
      });
      return state.channelPlaybackProfiles[key];
    },
    [state.channelPlaybackProfiles]
  );

  const handleProgress = useCallback(
    (episodeId: string, pos: number) => {
      if (pos % 3000 < 500) recordProgress(episodeId, pos);
    },
    [recordProgress]
  );

  const handlePlaybackEvent = useCallback(
    (_event: 'play' | 'pause' | 'seek', episode: PodcastEpisode, posMs: number) => {
      recordProgress(episode.id, posMs, episode);
      flushSync(episode, posMs);
    },
    [flushSync, recordProgress]
  );

  const handleEnded = useCallback(
    (episodeId: string) => {
      markCompleted(episodeId);
      if (state.autoPlayNext) {
        const nextId = state.queue.find((id) => id !== episodeId);
        const nextEp = nextId ? state.episodes.find((e) => e.id === nextId) : undefined;
        if (nextEp) setPendingNextEp(nextEp);
      }
    },
    [markCompleted, state.autoPlayNext, state.episodes, state.queue]
  );

  return (
    <AudioEngineProvider
      initialSpeed={state.playbackSpeed}
      skipIntroMs={state.skipIntroMs}
      skipOutroMs={state.skipOutroMs}
      resolveChannelProfile={resolveChannelProfile}
      onProgress={handleProgress}
      onPlaybackEvent={handlePlaybackEvent}
      onEpisodeEnded={handleEnded}
      onListeningTick={addListeningTime}
      onSpeedChanged={(speed) => setPlaybackPrefs({ playbackSpeed: speed })}
    >
      <VisibilitySyncFlush />
      <AutoPlayTrigger
        episode={pendingNextEp}
        onConsumed={() => setPendingNextEp(null)}
      />
      <LydraShell updateAvailable={updateAvailable} onApplyUpdate={onApplyUpdate} />
    </AudioEngineProvider>
  );
}

function VisibilitySyncFlush() {
  const { flushSync, recordProgress } = useAppState();
  const { currentItem, positionMs } = useAudioEngine();
  useEffect(() => {
    const flushNow = () => {
      if (currentItem?.kind === 'episode') {
        recordProgress(currentItem.episode.id, positionMs);
        flushSync(currentItem.episode, positionMs);
      } else {
        flushSync();
      }
    };
    const onVisibility = () => {
      if (document.visibilityState === 'hidden') flushNow();
    };
    document.addEventListener('visibilitychange', onVisibility);
    window.addEventListener('pagehide', flushNow);
    return () => {
      document.removeEventListener('visibilitychange', onVisibility);
      window.removeEventListener('pagehide', flushNow);
    };
  }, [currentItem, flushSync, positionMs, recordProgress]);
  return null;
}

function AutoPlayTrigger({
  episode,
  onConsumed,
}: {
  episode: PodcastEpisode | null;
  onConsumed: () => void;
}) {
  const { playEpisode } = useAudioEngine();
  useEffect(() => {
    if (!episode) return;
    playEpisode(episode, 0).catch(() => undefined);
    onConsumed();
  }, [episode, onConsumed, playEpisode]);
  return null;
}

export function App() {
  const [updateAvailable, setUpdateAvailable] = useState(false);
  const [waitingWorker, setWaitingWorker] = useState<ServiceWorker | null>(null);

  useEffect(() => {
    const onSwUpdate = (event: Event) => {
      const custom = event as CustomEvent<ServiceWorker>;
      if (custom.detail) {
        setWaitingWorker(custom.detail);
        setUpdateAvailable(true);
      }
    };
    window.addEventListener('lydra-sw-update', onSwUpdate);
    return () => window.removeEventListener('lydra-sw-update', onSwUpdate);
  }, []);

  const handleApplyUpdate = () => {
    if (waitingWorker) waitingWorker.postMessage({ type: 'SKIP_WAITING' });
    else window.location.reload();
  };

  return (
    <AppStateProvider>
      <AudioBridge updateAvailable={updateAvailable} onApplyUpdate={handleApplyUpdate} />
    </AppStateProvider>
  );
}

export default App;
