import { useEffect, useMemo, useRef, useState } from 'react';
import {
  ArrowLeft,
  Check,
  Download,
  FileText,
  Heart,
  Image,
  ListPlus,
  Pause,
  Play,
  Share2,
} from 'lucide-react';
import { EpisodeDetailSections } from '../components/EpisodeDetailSections';
import { ExportStudyModal } from '../components/ExportStudyModal';
import { PodcastArtwork } from '../components/PodcastArtwork';
import { QuoteCardModal } from '../components/QuoteCardModal';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import { generateEpisodeChapters, generateEpisodeSummary } from '../services/byokAiClient';
import { hasAnyByokKey } from '../services/byokVault';
import { fetchExternalChaptersJson } from '../services/rssAndProxy';
import {
  formatTranscriptForContext,
  resolveCreatorTranscript,
  runProgressiveByokTranscription,
} from '../services/transcriptEngine';
import type {
  EpisodeChapter,
  EpisodeSmartSummary,
  EpisodeTranscript,
  PodcastEpisode,
} from '../types/models';

interface EpisodeDetailViewProps {
  episode: PodcastEpisode;
  onBack: () => void;
  onSelectEpisode: (episode: PodcastEpisode) => void;
  onOpenSettings: () => void;
}

export function EpisodeDetailView({
  episode,
  onBack,
  onSelectEpisode,
  onOpenSettings,
}: EpisodeDetailViewProps) {
  const {
    state,
    downloadedMap,
    downloadingIds,
    toggleQueue,
    toggleLike,
    downloadEpisode,
    removeDownload,
    addBookmark,
    showToast,
  } = useAppState();
  const { currentItem, isPlaying, positionMs, playEpisode, togglePlayPause, seekToMs } =
    useAudioEngine();

  const [transcript, setTranscript] = useState<EpisodeTranscript | null>(null);
  const [summary, setSummary] = useState<EpisodeSmartSummary | null>(null);
  const [chapters, setChapters] = useState<EpisodeChapter[]>(episode.chapters ?? []);
  const [aiBusy, setAiBusy] = useState(false);
  const [showExport, setShowExport] = useState(false);
  const [showQuoteCard, setShowQuoteCard] = useState(false);
  const [detailError, setDetailError] = useState('');
  const abortRef = useRef<AbortController | null>(null);

  const isThisCurrent = currentItem?.kind === 'episode' && currentItem.episode.id === episode.id;
  const isThisPlaying = isThisCurrent && isPlaying;
  const inQueue = state.queue.includes(episode.id);
  const liked = state.likedEpisodeIds.includes(episode.id);
  const isDownloaded = Boolean(downloadedMap[episode.id]);
  const isDownloading = Boolean(downloadingIds[episode.id]);

  const epBookmarks = useMemo(
    () => state.bookmarks.filter((b) => b.episodeId === episode.id),
    [episode.id, state.bookmarks]
  );

  const moreFromPodcast = useMemo(
    () => state.episodes.filter((ep) => ep.id !== episode.id).slice(0, 8),
    [episode.id, state.episodes]
  );

  useEffect(() => {
    abortRef.current?.abort();
    const ctrl = new AbortController();
    abortRef.current = ctrl;
    setTranscript(null);
    setSummary(null);
    setChapters(episode.chapters ?? []);
    setDetailError('');

    resolveCreatorTranscript(episode, ctrl.signal).then((found) => {
      if (!ctrl.signal.aborted && found) setTranscript(found);
    });
    if (episode.chaptersUrl) {
      fetchExternalChaptersJson(episode.chaptersUrl).then((ext) => {
        if (!ctrl.signal.aborted && ext.length > 0) setChapters(ext);
      });
    }
    return () => ctrl.abort();
  }, [episode]);

  const handlePlayToggle = () => {
    if (isThisCurrent) togglePlayPause();
    else playEpisode(episode, state.episodeProgress[episode.id] ?? 0);
  };

  const handleDownloadToggle = () => {
    if (isDownloaded) removeDownload(episode.id);
    else downloadEpisode(episode);
  };

  const handleShare = async () => {
    if (navigator.share) {
      try {
        await navigator.share({
          title: episode.title,
          text: episode.creatorName,
          url: window.location.href,
        });
        return;
      } catch {
        // Fallback to clipboard copy.
      }
    }
    try {
      await navigator.clipboard.writeText(
        `${episode.title} — ${episode.creatorName}\n${episode.audioUrl}`
      );
      showToast('Ligação do episódio copiada.');
    } catch {
      showToast('Não foi possível partilhar.');
    }
  };

  const handleGenerateSummary = async () => {
    if (!hasAnyByokKey()) return onOpenSettings();
    setAiBusy(true);
    setDetailError('');
    try {
      const context = formatTranscriptForContext(transcript, episode.description);
      setSummary(await generateEpisodeSummary(episode, context));
    } catch (err) {
      setDetailError(err instanceof Error ? err.message : 'Erro ao gerar resumo.');
    } finally {
      setAiBusy(false);
    }
  };

  const handleGenerateChapters = async () => {
    if (!hasAnyByokKey()) return onOpenSettings();
    setAiBusy(true);
    setDetailError('');
    try {
      const context = formatTranscriptForContext(transcript, episode.description);
      const list = await generateEpisodeChapters(episode, context);
      if (list.length > 0) setChapters(list);
      else showToast('Nenhum capítulo gerado.');
    } catch (err) {
      setDetailError(err instanceof Error ? err.message : 'Erro ao gerar capítulos.');
    } finally {
      setAiBusy(false);
    }
  };

  const handleStartProgressiveTranscription = async () => {
    if (!hasAnyByokKey()) return onOpenSettings();
    abortRef.current?.abort();
    const ctrl = new AbortController();
    abortRef.current = ctrl;
    setDetailError('');
    try {
      await runProgressiveByokTranscription(
        episode,
        (partial) => {
          if (!ctrl.signal.aborted) setTranscript(partial);
        },
        ctrl.signal
      );
    } catch (err) {
      if (!ctrl.signal.aborted) {
        setDetailError(err instanceof Error ? err.message : 'Falha na transcrição progressiva.');
      }
    }
  };

  const handleTapSeek = (ms: number) => {
    if (isThisCurrent) seekToMs(ms);
    else playEpisode(episode, ms);
  };

  return (
    <div>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 12 }}>
        <button
          type="button"
          className="icon-btn-uniform"
          onClick={onBack}
          aria-label="Voltar"
          data-testid="detail_back_btn"
        >
          <ArrowLeft size={20} />
        </button>
        <div style={{ display: 'flex', gap: 8 }}>
          <button
            type="button"
            className="btn-secondary"
            onClick={() => setShowQuoteCard(true)}
            data-testid="detail_quote_btn"
          >
            <Image size={16} /> Cartão
          </button>
          <button
            type="button"
            className="btn-secondary"
            onClick={() => setShowExport(true)}
            data-testid="detail_export_btn"
          >
            <FileText size={16} /> Exportar
          </button>
        </div>
      </div>

      {/* Square Artwork & Metadata */}
      <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', textAlign: 'center', gap: 10 }}>
        <PodcastArtwork
          src={episode.creatorAvatar}
          alt={episode.title}
          title={episode.creatorName}
          author={episode.creatorName}
          feedUrl={episode.feedUrl}
          style={{
            width: 'min(220px, 60vw)',
            aspectRatio: '1',
            borderRadius: 18,
            objectFit: 'cover',
            border: '1px solid var(--outline)',
            background: 'var(--surface-elevated)',
          }}
        />
        <div style={{ fontSize: 12, fontWeight: 700, color: 'var(--primary)' }}>
          {episode.creatorName} · {episode.country}
        </div>
        <h1 style={{ margin: 0, fontSize: 22, fontWeight: 900, lineHeight: 1.22, maxWidth: 640 }}>
          {episode.title}
        </h1>
        <div style={{ fontSize: 12, color: 'var(--text-secondary)' }} className="tabular">
          {episode.topic} · {episode.fullDuration}
        </div>
      </div>

      {/* Pocket Casts-style Playback Control Rail */}
      <div className="pc-rail" data-testid="pc_playback_rail">
        <div className="pc-rail-divider" aria-hidden="true" />
        <div className="pc-rail-center-wrap">
          <button
            type="button"
            className="pc-rail-play"
            onClick={handlePlayToggle}
            aria-label={isThisPlaying ? 'Pausar episódio' : 'Reproduzir episódio'}
            data-testid="detail_play_btn"
          >
            {isThisPlaying ? <Pause size={30} /> : <Play size={30} />}
          </button>
        </div>
        <div className="pc-rail-actions">
          <button
            type="button"
            className={`pc-rail-action${inQueue ? ' active' : ''}`}
            onClick={() => toggleQueue(episode.id)}
            data-testid="detail_queue_btn"
          >
            <span className="pc-rail-icon-wrap">{inQueue ? <Check size={18} /> : <ListPlus size={18} />}</span>
            <span>+ Fila</span>
          </button>

          <button
            type="button"
            className={`pc-rail-action${isDownloaded ? ' active' : ''}`}
            onClick={handleDownloadToggle}
            disabled={isDownloading}
            data-testid="detail_download_btn"
          >
            <span className="pc-rail-icon-wrap">{isDownloaded ? <Check size={18} /> : <Download size={18} />}</span>
            <span>{isDownloading ? '...' : isDownloaded ? 'Offline' : 'Download'}</span>
          </button>

          <div aria-hidden="true" />

          <button
            type="button"
            className={`pc-rail-action${liked ? ' active' : ''}`}
            onClick={() => toggleLike(episode.id)}
            data-testid="detail_like_btn"
          >
            <span className="pc-rail-icon-wrap"><Heart size={18} fill={liked ? 'currentColor' : 'none'} /></span>
            <span>Gosto</span>
          </button>

          <button type="button" className="pc-rail-action" onClick={handleShare} data-testid="detail_share_btn">
            <span className="pc-rail-icon-wrap"><Share2 size={18} /></span>
            <span>Partilhar</span>
          </button>
        </div>
      </div>

      {detailError && (
        <div className="card" style={{ borderColor: 'var(--live-red)', color: 'var(--live-red)', fontSize: 13, marginBottom: 14 }}>
          {detailError}
        </div>
      )}

      {/* Episode Notes */}
      <section className="card" style={{ marginBottom: 14 }}>
        <h2 className="section-title" style={{ marginBottom: 8 }}>Notas do Episódio</h2>
        <p style={{ margin: 0, fontSize: 14, lineHeight: 1.55, color: 'var(--text-secondary)', whiteSpace: 'pre-wrap' }}>
          {episode.description || 'Sem descrição disponível.'}
        </p>
      </section>

      {/* More From This Podcast directly below Notes */}
      {moreFromPodcast.length > 0 && (
        <section style={{ marginBottom: 16 }}>
          <h2 className="section-title" style={{ marginBottom: 10 }}>Mais deste Podcast</h2>
          <div className="h-carousel">
            {moreFromPodcast.map((ep) => (
              <article
                key={ep.id}
                className="h-carousel-card card-interactive"
                style={{ cursor: 'pointer' }}
                onClick={() => onSelectEpisode(ep)}
              >
                <div style={{ fontSize: 11, fontWeight: 700, color: 'var(--primary)' }} className="truncate-1">
                  {ep.creatorName}
                </div>
                <div style={{ fontSize: 13, fontWeight: 700, lineHeight: 1.3 }} className="truncate-2">
                  {ep.title}
                </div>
                <div style={{ fontSize: 11, color: 'var(--text-secondary)' }}>{ep.fullDuration}</div>
              </article>
            ))}
          </div>
        </section>
      )}

      <EpisodeDetailSections
        summary={summary}
        chapters={chapters}
        bookmarks={epBookmarks}
        transcript={transcript}
        aiBusy={aiBusy}
        onGenerateSummary={handleGenerateSummary}
        onGenerateChapters={handleGenerateChapters}
        onStartTranscription={handleStartProgressiveTranscription}
        onAddBookmark={(note) => addBookmark(episode, isThisCurrent ? positionMs : 0, note)}
        onTapSeek={handleTapSeek}
      />

      {showExport && (
        <ExportStudyModal
          episode={episode}
          summary={summary}
          bookmarks={epBookmarks}
          transcript={transcript}
          defaultOptions={state.defaultExportOptions}
          onClose={() => setShowExport(false)}
          onToast={showToast}
        />
      )}

      {showQuoteCard && (
        <QuoteCardModal
          episode={episode}
          timestampMs={isThisCurrent ? positionMs : state.episodeProgress[episode.id] ?? 0}
          onClose={() => setShowQuoteCard(false)}
        />
      )}
    </div>
  );
}
