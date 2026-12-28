import type { ReactNode } from 'react';
import { ArrowRight, ListMusic, Plus, Sparkles } from 'lucide-react';
import { EmptyLibraryState } from './FiltersEpisodeRow';
import { DownloadsStorageSummaryBanner } from './FiltersLibrarySections';
import { PodcastArtwork } from './PodcastArtwork';
import type { CustomPlaylist, MagicMixPlaylist, PodcastChannel } from '../types/models';

export interface FiltersPodcastsListSectionProps {
  channels: PodcastChannel[];
  onOpenChannel?: (channel: PodcastChannel) => void;
}

export function FiltersPodcastsListSection({
  channels,
  onOpenChannel,
}: FiltersPodcastsListSectionProps) {
  return (
    <section style={{ display: 'grid', gap: 10, marginBottom: 16 }}>
      <h2 className="section-title">Seus Podcasts ({channels.length})</h2>
      {channels.length === 0 ? (
        <EmptyLibraryState message="Nenhum podcast subscrito encontrado." />
      ) : (
        channels.map((ch) => (
          <button
            key={ch.id}
            type="button"
            className="filters-playlist-row"
            onClick={() => onOpenChannel?.(ch)}
          >
            <div style={{ display: 'flex', alignItems: 'center', gap: 12, minWidth: 0, flex: 1 }}>
              <PodcastArtwork
                src={ch.imageUrl}
                alt={ch.title}
                title={ch.title}
                author={ch.author}
                feedUrl={ch.feedUrl}
                style={{ width: 54, height: 54, borderRadius: 12, objectFit: 'cover', flexShrink: 0 }}
              />
              <div style={{ minWidth: 0 }}>
                <div style={{ fontSize: 14.5, fontWeight: 700 }} className="truncate-1">
                  {ch.title}
                </div>
                <div style={{ fontSize: 12, color: 'var(--text-secondary)' }} className="truncate-1">
                  {ch.category}
                </div>
              </div>
            </div>
            <ArrowRight size={17} color="var(--text-secondary)" />
          </button>
        ))
      )}
    </section>
  );
}

export interface FiltersUserPlaylistsSectionProps {
  playlists: CustomPlaylist[];
  magicMixes: MagicMixPlaylist[];
  onOpenAllPlaylists: () => void;
  onCreatePlaylist: () => void;
  onSelectMix: (mixId: string) => void;
  onSelectPlaylist: (playlistId: string) => void;
}

export function FiltersUserPlaylistsSection({
  playlists,
  magicMixes,
  onOpenAllPlaylists,
  onCreatePlaylist,
  onSelectMix,
  onSelectPlaylist,
}: FiltersUserPlaylistsSectionProps) {
  const hasAny = playlists.length > 0 || magicMixes.length > 0;
  return (
    <section style={{ display: 'grid', gap: 10, marginBottom: 16 }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
        <h2 className="section-title">Suas Playlists</h2>
        <div style={{ display: 'flex', gap: 6 }}>
          {hasAny && (
            <button type="button" className="quick-chip" onClick={onOpenAllPlaylists}>
              Ver Tudo
            </button>
          )}
          <button
            type="button"
            className="quick-chip"
            onClick={onCreatePlaylist}
            data-testid="filters_new_playlist_btn"
          >
            <Plus size={14} /> Nova
          </button>
        </div>
      </div>
      {!hasAny ? (
        <button
          type="button"
          className="card"
          style={{
            display: 'grid',
            placeItems: 'center',
            gap: 6,
            padding: 22,
            color: 'var(--primary)',
            fontWeight: 700,
            cursor: 'pointer',
          }}
          onClick={onCreatePlaylist}
        >
          <Plus size={24} />
          <span>Criar Nova Playlist</span>
        </button>
      ) : (
        <div style={{ display: 'grid', gap: 8 }}>
          {magicMixes.map((mix) => (
            <button
              key={mix.id}
              type="button"
              className="filters-playlist-row"
              onClick={() => onSelectMix(mix.id)}
            >
              <div style={{ display: 'flex', alignItems: 'center', gap: 10, minWidth: 0 }}>
                <Sparkles size={18} color="var(--ai)" />
                <div style={{ minWidth: 0 }}>
                  <div style={{ fontSize: 14, fontWeight: 700 }} className="truncate-1">
                    {mix.title}
                  </div>
                  <div style={{ fontSize: 11.5, color: 'var(--text-secondary)' }}>
                    Magic Mix · {mix.episodeIds.length} itens
                  </div>
                </div>
              </div>
              <ArrowRight size={16} color="var(--text-secondary)" />
            </button>
          ))}
          {playlists.map((pl) => (
            <button
              key={pl.id}
              type="button"
              className="filters-playlist-row"
              onClick={() => onSelectPlaylist(pl.id)}
            >
              <div style={{ display: 'flex', alignItems: 'center', gap: 10, minWidth: 0 }}>
                <ListMusic size={18} color="var(--playlist)" />
                <div style={{ minWidth: 0 }}>
                  <div style={{ fontSize: 14, fontWeight: 700 }} className="truncate-1">
                    {pl.name}
                  </div>
                  <div style={{ fontSize: 11.5, color: 'var(--text-secondary)' }}>
                    Playlist · {pl.episodeIds.length} itens
                  </div>
                </div>
              </div>
              <ArrowRight size={16} color="var(--text-secondary)" />
            </button>
          ))}
        </div>
      )}
    </section>
  );
}

export interface FiltersDownloadsSectionProps {
  totalBytes: number;
  downloadedCount: number;
  filteredCount: number;
  maxPerChannel: number;
  autoDeleteCompleted: boolean;
  onManageStorage: () => void;
  onClearAll: () => void;
  children: ReactNode;
}

export function FiltersDownloadsSection({
  totalBytes,
  downloadedCount,
  filteredCount,
  maxPerChannel,
  autoDeleteCompleted,
  onManageStorage,
  onClearAll,
  children,
}: FiltersDownloadsSectionProps) {
  return (
    <section style={{ display: 'grid', gap: 10, marginBottom: 16 }}>
      <DownloadsStorageSummaryBanner
        totalBytes={totalBytes}
        episodeCount={downloadedCount}
        maxPerChannel={maxPerChannel}
        autoDeleteCompleted={autoDeleteCompleted}
        onManageClick={onManageStorage}
      />
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
        <h2 className="section-title">Episódios Baixados ({filteredCount})</h2>
        {downloadedCount > 0 && (
          <button
            type="button"
            className="btn-secondary"
            style={{ color: 'var(--live-red)' }}
            onClick={onClearAll}
          >
            Limpar tudo
          </button>
        )}
      </div>
      {children}
    </section>
  );
}

