import type { PodcastChannel, PodcastEpisode } from '../types/models';
import { PlayerSurface } from './PlayerSurface';

interface FullPlayerModalProps {
  onClose: () => void;
  onOpenEpisodeDetail: (episode: PodcastEpisode) => void;
  onOpenChannel?: (channel: PodcastChannel) => void;
  onOpenHistory?: () => void;
  onOpenSettings: () => void;
}

export function FullPlayerModal({
  onClose,
  onOpenEpisodeDetail,
  onOpenChannel,
  onOpenHistory,
  onOpenSettings,
}: FullPlayerModalProps) {
  return (
    <div
      className="modal-backdrop"
      style={{ padding: 0, alignItems: 'stretch', background: 'var(--bg)' }}
      role="dialog"
      aria-modal="true"
      aria-label="Leitor completo"
    >
      <div
        style={{
          width: '100%',
          maxWidth: 680,
          margin: '0 auto',
          minHeight: '100dvh',
          overflowY: 'auto',
          paddingTop: 'var(--safe-top)',
          paddingBottom: 'var(--safe-bottom)',
        }}
      >
        <PlayerSurface
          variant="modal"
          onClose={onClose}
          onOpenEpisodeDetail={onOpenEpisodeDetail}
          onOpenChannel={onOpenChannel}
          onOpenHistory={onOpenHistory}
          onOpenSettings={onOpenSettings}
        />
      </div>
    </div>
  );
}
