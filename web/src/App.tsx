import { useCallback, useEffect, useState } from 'react';
import { MiniPlayer } from './components/MiniPlayer';
import { NavShell } from './components/NavShell';
import { AppStateProvider, useAppState } from './services/appState';
import { AudioEngineProvider, useAudioEngine } from './services/audioEngine';
import type { PodcastEpisode, TabId } from './types/models';
import { AiInsightsView } from './views/AiInsightsView';
import { EpisodeDetailView } from './views/EpisodeDetailView';
import { ForYouView } from './views/ForYouView';
import { HomeView } from './views/HomeView';
import { LibraryView } from './views/LibraryView';
import { RadiosView } from './views/RadiosView';
import { SettingsView } from './views/SettingsView';

function LydraShell({
  updateAvailable,
  onApplyUpdate,
}: {
  updateAvailable: boolean;
  onApplyUpdate: () => void;
}) {
  const { toast } = useAppState();
  const { currentItem } = useAudioEngine();
  const [activeTab, setActiveTab] = useState<TabId>('home');
  const [selectedEpisode, setSelectedEpisode] = useState<PodcastEpisode | null>(null);
  const [inSettings, setInSettings] = useState(false);

  const handleSelectTab = (tab: TabId) => {
    setActiveTab(tab);
    setSelectedEpisode(null);
    setInSettings(false);
  };

  const handleOpenEpisode = (episode: PodcastEpisode) => {
    setInSettings(false);
    setSelectedEpisode(episode);
  };

  const handleOpenSettings = () => {
    setSelectedEpisode(null);
    setInSettings(true);
  };

  return (
    <>
      <NavShell
        activeTab={activeTab}
        onSelectTab={handleSelectTab}
        onOpenSettings={handleOpenSettings}
        inSettings={inSettings}
        updateAvailable={updateAvailable}
        onApplyUpdate={onApplyUpdate}
        hasPlayer={Boolean(currentItem)}
        detailMode={Boolean(selectedEpisode)}
      >
        {inSettings ? (
          <SettingsView onBack={() => setInSettings(false)} />
        ) : selectedEpisode ? (
          <EpisodeDetailView
            episode={selectedEpisode}
            onBack={() => setSelectedEpisode(null)}
            onSelectEpisode={handleOpenEpisode}
            onOpenSettings={handleOpenSettings}
          />
        ) : activeTab === 'home' ? (
          <HomeView
            onOpenEpisode={handleOpenEpisode}
            onNavigateTab={handleSelectTab}
            onOpenSettings={handleOpenSettings}
          />
        ) : activeTab === 'foryou' ? (
          <ForYouView onOpenEpisode={handleOpenEpisode} onOpenSettings={handleOpenSettings} />
        ) : activeTab === 'radios' ? (
          <RadiosView />
        ) : activeTab === 'library' ? (
          <LibraryView onOpenEpisode={handleOpenEpisode} />
        ) : (
          <AiInsightsView
            onOpenEpisode={handleOpenEpisode}
            onOpenSettings={handleOpenSettings}
          />
        )}
      </NavShell>

      <MiniPlayer
        onOpenEpisode={handleOpenEpisode}
        onOpenRadios={() => handleSelectTab('radios')}
      />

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
  const { state, recordProgress, markCompleted, setPlaybackPrefs } = useAppState();

  const handleProgress = useCallback(
    (episodeId: string, pos: number) => {
      if (pos % 3000 < 500) recordProgress(episodeId, pos);
    },
    [recordProgress]
  );

  const handleSpeedChanged = useCallback(
    (speed: number) => {
      setPlaybackPrefs({ playbackSpeed: speed });
    },
    [setPlaybackPrefs]
  );

  return (
    <AudioEngineProvider
      initialSpeed={state.playbackSpeed}
      onProgress={handleProgress}
      onEpisodeEnded={markCompleted}
      onSpeedChanged={handleSpeedChanged}
    >
      <LydraShell updateAvailable={updateAvailable} onApplyUpdate={onApplyUpdate} />
    </AudioEngineProvider>
  );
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
    if (waitingWorker) {
      waitingWorker.postMessage({ type: 'SKIP_WAITING' });
    } else {
      window.location.reload();
    }
  };

  return (
    <AppStateProvider>
      <AudioBridge updateAvailable={updateAvailable} onApplyUpdate={handleApplyUpdate} />
    </AppStateProvider>
  );
}

export default App;
