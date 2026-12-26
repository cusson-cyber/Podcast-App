import { useState, type FormEvent } from 'react';
import { Bookmark, Download, Play, Plus, Rss, Trash2 } from 'lucide-react';
import { LYDRA_CATEGORIES } from '../data/curatedData';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import { formatBytes } from '../services/offlineStore';
import { formatDurationMs } from '../services/rssAndProxy';
import type { PodcastEpisode } from '../types/models';

type LibrarySection = 'queue' | 'downloads' | 'likes' | 'bookmarks' | 'channels';

interface LibraryViewProps {
  onOpenEpisode: (episode: PodcastEpisode) => void;
}

export function LibraryView({ onOpenEpisode }: LibraryViewProps) {
  const {
    state,
    downloadedMap,
    removeDownload,
    toggleQueue,
    removeBookmark,
    importRssFeed,
    setCategoryOverride,
    getEffectiveCategory,
    showToast,
  } = useAppState();
  const { playEpisode } = useAudioEngine();

  const [section, setSection] = useState<LibrarySection>('queue');
  const [rssUrl, setRssUrl] = useState('');
  const [importing, setImporting] = useState(false);

  const byIds = (ids: string[]) =>
    ids
      .map((id) => state.episodes.find((ep) => ep.id === id))
      .filter((ep): ep is PodcastEpisode => Boolean(ep));

  const downloadedIds = Object.keys(downloadedMap);
  const totalBytes = Object.values(downloadedMap).reduce((sum, m) => sum + (m.sizeBytes || 0), 0);

  const handleImportRss = async (e: FormEvent) => {
    e.preventDefault();
    if (!rssUrl.trim()) return;
    setImporting(true);
    try {
      await importRssFeed(rssUrl.trim());
      setRssUrl('');
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Falha ao importar feed RSS.');
    } finally {
      setImporting(false);
    }
  };

  const renderEpisodeList = (list: PodcastEpisode[], emptyText: string, mode: 'queue' | 'download' | 'plain') =>
    list.length === 0 ? (
      <div className="card" style={{ textAlign: 'center', padding: 26, color: 'var(--text-secondary)', fontSize: 13 }}>
        {emptyText}
      </div>
    ) : (
      <div style={{ display: 'grid', gap: 10 }}>
        {list.map((ep) => (
          <article
            key={ep.id}
            className="card"
            style={{ display: 'flex', gap: 12, alignItems: 'center', cursor: 'pointer' }}
            onClick={() => onOpenEpisode(ep)}
          >
            <img
              src={ep.creatorAvatar || '/icon.svg'}
              alt={ep.title}
              style={{ width: 52, height: 52, borderRadius: 10, objectFit: 'cover', flexShrink: 0 }}
              onError={(e) => {
                e.currentTarget.src = '/icon.svg';
              }}
            />
            <div style={{ flex: 1, minWidth: 0 }}>
              <div style={{ fontSize: 14, fontWeight: 700 }} className="truncate-1">
                {ep.title}
              </div>
              <div style={{ fontSize: 12, color: 'var(--text-secondary)' }} className="truncate-1">
                {ep.creatorName}
                {mode === 'download' && downloadedMap[ep.id]
                  ? ` · ${formatBytes(downloadedMap[ep.id].sizeBytes)}`
                  : ` · ${ep.fullDuration}`}
              </div>
            </div>
            <button
              type="button"
              className="touch-target"
              aria-label="Reproduzir"
              style={{ color: 'var(--primary)' }}
              onClick={(e) => {
                e.stopPropagation();
                playEpisode(ep, state.episodeProgress[ep.id] ?? 0);
              }}
            >
              <Play size={18} />
            </button>
            {mode === 'queue' && (
              <button
                type="button"
                className="touch-target"
                aria-label="Remover da fila"
                onClick={(e) => {
                  e.stopPropagation();
                  toggleQueue(ep.id);
                }}
              >
                <Trash2 size={18} />
              </button>
            )}
            {mode === 'download' && (
              <button
                type="button"
                className="touch-target"
                aria-label="Remover download offline"
                onClick={(e) => {
                  e.stopPropagation();
                  removeDownload(ep.id);
                }}
              >
                <Trash2 size={18} />
              </button>
            )}
          </article>
        ))}
      </div>
    );

  return (
    <div>
      <header className="page-header">
        <div>
          <h1 className="page-title">Biblioteca</h1>
          <p className="page-subtitle">
            <Download size={14} /> Offline: {formatBytes(totalBytes)} ({downloadedIds.length})
          </p>
        </div>
      </header>

      <div className="chip-row" style={{ marginBottom: 16 }}>
        {(
          [
            ['queue', `Fila (${state.queue.length})`],
            ['downloads', `Downloads (${downloadedIds.length})`],
            ['likes', `Gostos (${state.likedEpisodeIds.length})`],
            ['bookmarks', `Marcadores (${state.bookmarks.length})`],
            ['channels', `Canais (${state.subscribedChannels.length})`],
          ] as Array<[LibrarySection, string]>
        ).map(([id, label]) => (
          <button
            key={id}
            type="button"
            className={`chip${section === id ? ' selected' : ''}`}
            onClick={() => setSection(id)}
            data-testid={`library_tab_${id}`}
          >
            {label}
          </button>
        ))}
      </div>

      {section === 'queue' &&
        renderEpisodeList(byIds(state.queue), 'A sua fila de reprodução está vazia.', 'queue')}

      {section === 'downloads' &&
        renderEpisodeList(
          byIds(downloadedIds),
          'Nenhum episódio descarregado no navegador (IndexedDB).',
          'download'
        )}

      {section === 'likes' &&
        renderEpisodeList(byIds(state.likedEpisodeIds), 'Ainda não marcou episódios com Gosto.', 'plain')}

      {section === 'bookmarks' &&
        (state.bookmarks.length === 0 ? (
          <div className="card" style={{ textAlign: 'center', padding: 26, color: 'var(--text-secondary)', fontSize: 13 }}>
            Guarde marcadores com notas durante a reprodução no ecrã de detalhes.
          </div>
        ) : (
          <div style={{ display: 'grid', gap: 10 }}>
            {state.bookmarks.map((bm) => (
              <div key={bm.id} className="card" style={{ display: 'flex', gap: 10, alignItems: 'center' }}>
                <Bookmark size={18} color="var(--primary)" />
                <div style={{ flex: 1, minWidth: 0 }}>
                  <div style={{ fontSize: 13, fontWeight: 700 }} className="truncate-1">
                    {bm.episodeTitle}
                  </div>
                  <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
                    <span className="tabular" style={{ color: 'var(--primary)', fontWeight: 700 }}>
                      {formatDurationMs(bm.timestampMs)}
                    </span>{' '}
                    · {bm.note}
                  </div>
                </div>
                <button
                  type="button"
                  className="touch-target"
                  aria-label="Apagar marcador"
                  onClick={() => removeBookmark(bm.id)}
                >
                  <Trash2 size={18} />
                </button>
              </div>
            ))}
          </div>
        ))}

      {section === 'channels' && (
        <div style={{ display: 'grid', gap: 12 }}>
          <form onSubmit={handleImportRss} className="card" style={{ display: 'grid', gap: 10 }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: 8, fontSize: 13, fontWeight: 700 }}>
              <Rss size={16} color="var(--primary)" />
              Importar feed RSS
            </div>
            <div style={{ display: 'flex', gap: 8 }}>
              <input
                className="input-field"
                type="url"
                value={rssUrl}
                onChange={(e) => setRssUrl(e.target.value)}
                placeholder="https://exemplo.com/feed.xml"
                data-testid="library_rss_input"
              />
              <button
                type="submit"
                className="btn-primary"
                disabled={importing}
                data-testid="library_rss_import_btn"
              >
                <Plus size={18} /> {importing ? '...' : 'Adicionar'}
              </button>
            </div>
          </form>

          {state.subscribedChannels.map((ch) => (
            <article key={ch.id} className="card" style={{ display: 'grid', gap: 10 }}>
              <div style={{ display: 'flex', gap: 12, alignItems: 'center' }}>
                <img
                  src={ch.imageUrl || '/icon.svg'}
                  alt={ch.title}
                  style={{ width: 52, height: 52, borderRadius: 10, objectFit: 'cover', flexShrink: 0 }}
                  onError={(e) => {
                    e.currentTarget.src = '/icon.svg';
                  }}
                />
                <div style={{ flex: 1, minWidth: 0 }}>
                  <div style={{ fontSize: 14, fontWeight: 700 }} className="truncate-1">
                    {ch.title}
                  </div>
                  <div style={{ fontSize: 12, color: 'var(--text-secondary)' }} className="truncate-1">
                    {ch.author} · {ch.country}
                  </div>
                </div>
              </div>
              <label style={{ display: 'grid', gap: 4, fontSize: 11, fontWeight: 700, color: 'var(--text-secondary)' }}>
                Categoria personalizada (Para Você)
                <select
                  className="select-field"
                  value={getEffectiveCategory(ch.id, ch.category)}
                  onChange={(e) => setCategoryOverride(ch.id, e.target.value)}
                >
                  {LYDRA_CATEGORIES.filter((c) => c !== 'Todos').map((cat) => (
                    <option key={cat} value={cat}>
                      {cat}
                    </option>
                  ))}
                </select>
              </label>
            </article>
          ))}
        </div>
      )}
    </div>
  );
}
