import { useEffect, useState } from 'react';
import { ExternalLink, Sparkles, X } from 'lucide-react';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import { generateEpisodeSummary } from '../services/byokAiClient';
import { hasAnyByokKey } from '../services/byokVault';
import { getCachedSummary, saveCachedSummary } from '../services/offlineStore';
import { fetchExternalChaptersJson, formatDurationMs } from '../services/rssAndProxy';
import {
  formatTranscriptForContext,
  resolveCreatorTranscript,
} from '../services/transcriptEngine';
import type {
  EpisodeChapter,
  EpisodeSmartSummary,
  EpisodeTranscript,
  PodcastEpisode,
} from '../types/models';

export type ForYouDrawerMode = 'chapters' | 'transcript' | 'summary';

interface ForYouCardInlineDrawerProps {
  episode: PodcastEpisode;
  initialMode: ForYouDrawerMode;
  onClose: () => void;
  onOpenEpisode: (ep: PodcastEpisode) => void;
  onOpenSettings: () => void;
}

export function ForYouCardInlineDrawer({
  episode,
  initialMode,
  onClose,
  onOpenEpisode,
  onOpenSettings,
}: ForYouCardInlineDrawerProps) {
  const { showToast } = useAppState();
  const { currentItem, playEpisode, seekToMs } = useAudioEngine();

  const [mode, setMode] = useState<ForYouDrawerMode>(initialMode);
  const [chapters, setChapters] = useState<EpisodeChapter[]>(episode.chapters ?? []);
  const [transcript, setTranscript] = useState<EpisodeTranscript | null>(null);
  const [summary, setSummary] = useState<EpisodeSmartSummary | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    setMode(initialMode);
  }, [initialMode]);

  useEffect(() => {
    let active = true;
    setChapters(episode.chapters ?? []);
    resolveCreatorTranscript(episode).then((tr) => {
      if (active && tr) setTranscript(tr);
    });
    if (episode.chaptersUrl) {
      fetchExternalChaptersJson(episode.chaptersUrl).then((ext) => {
        if (active && ext.length > 0) setChapters(ext);
      });
    }
    getCachedSummary(episode.id).then((cached) => {
      if (active && cached) setSummary(cached);
    });
    return () => {
      active = false;
    };
  }, [episode]);

  const seekTo = (ms: number) => {
    if (currentItem?.kind === 'episode' && currentItem.episode.id === episode.id) seekToMs(ms);
    else playEpisode(episode, ms).catch(() => showToast('Áudio indisponível neste browser.'));
  };

  const handleGenerateSummary = async () => {
    if (!hasAnyByokKey()) {
      onOpenSettings();
      return;
    }
    setBusy(true);
    try {
      const ctx = formatTranscriptForContext(transcript, episode.description);
      const res = await generateEpisodeSummary(episode, ctx);
      setSummary(res);
      await saveCachedSummary(episode.id, res);
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Falha ao gerar resumo IA.');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div
      style={{
        borderTop: '0.75px solid var(--outline-hairline)',
        padding: '10px 14px 14px',
        background: 'color-mix(in srgb, var(--bg) 82%, transparent)',
        display: 'grid',
        gap: 8,
      }}
      onClick={(e) => e.stopPropagation()}
    >
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 6 }}>
        <div className="chip-row" style={{ margin: 0 }}>
          <button
            type="button"
            className={`chip${mode === 'chapters' ? ' selected' : ''}`}
            style={{ minHeight: 34, padding: '0 10px', fontSize: 11.5 }}
            onClick={() => setMode('chapters')}
          >
            Capítulos ({chapters.length})
          </button>
          <button
            type="button"
            className={`chip${mode === 'transcript' ? ' selected' : ''}`}
            style={{ minHeight: 34, padding: '0 10px', fontSize: 11.5 }}
            onClick={() => setMode('transcript')}
          >
            Transcrição
          </button>
          <button
            type="button"
            className={`chip${mode === 'summary' ? ' selected' : ''}`}
            style={{ minHeight: 34, padding: '0 10px', fontSize: 11.5 }}
            onClick={() => setMode('summary')}
          >
            Resumo IA
          </button>
        </div>
        <button type="button" className="touch-target" onClick={onClose} aria-label="Fechar pré-visualização">
          <X size={16} />
        </button>
      </div>

      {mode === 'chapters' && (
        <div style={{ display: 'grid', gap: 4, maxHeight: 160, overflowY: 'auto' }}>
          {chapters.length === 0 ? (
            <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
              Este episódio não inclui capítulos no feed RSS.
            </div>
          ) : (
            chapters.map((ch, idx) => (
              <button
                key={`${ch.startTimeMs}_${idx}`}
                type="button"
                onClick={() => seekTo(ch.startTimeMs)}
                style={{
                  display: 'flex',
                  justifyContent: 'space-between',
                  padding: '6px 8px',
                  borderRadius: 8,
                  border: '0.75px solid var(--outline-hairline)',
                  fontSize: 12,
                  textAlign: 'left',
                }}
              >
                <span className="truncate-1">{ch.title}</span>
                <span className="tabular" style={{ color: 'var(--primary)', marginLeft: 8 }}>
                  {formatDurationMs(ch.startTimeMs)}
                </span>
              </button>
            ))
          )}
        </div>
      )}

      {mode === 'transcript' && (
        <div style={{ display: 'grid', gap: 6, maxHeight: 160, overflowY: 'auto' }}>
          {!transcript || transcript.cues.length === 0 ? (
            <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
              Nenhuma transcrição nativa disponível no RSS. Abra o episódio para transcrever com a sua chave IA.
            </div>
          ) : (
            transcript.cues.slice(0, 20).map((cue) => (
              <button
                key={cue.index}
                type="button"
                onClick={() => seekTo(cue.startMs)}
                style={{
                  textAlign: 'left',
                  fontSize: 12,
                  lineHeight: 1.4,
                  color: 'var(--text-secondary)',
                  padding: '3px 0',
                }}
              >
                <strong className="tabular" style={{ color: 'var(--primary)', marginRight: 6 }}>
                  {formatDurationMs(cue.startMs)}
                </strong>
                {cue.text}
              </button>
            ))
          )}
        </div>
      )}

      {mode === 'summary' && (
        <div style={{ display: 'grid', gap: 8 }}>
          {summary ? (
            <div style={{ fontSize: 12.5, lineHeight: 1.45 }}>
              <p style={{ margin: '0 0 6px' }}>{summary.executiveSummary}</p>
              {summary.keyTakeaways.slice(0, 3).map((pt, i) => (
                <div key={i} style={{ color: 'var(--text-secondary)' }}>
                  • {pt}
                </div>
              ))}
            </div>
          ) : (
            <button type="button" className="btn-secondary" disabled={busy} onClick={handleGenerateSummary}>
              <Sparkles size={15} /> {busy ? 'A gerar resumo...' : 'Gerar Resumo IA'}
            </button>
          )}
        </div>
      )}

      <button
        type="button"
        className="chip"
        style={{ justifySelf: 'start', minHeight: 34, fontSize: 11.5 }}
        onClick={() => onOpenEpisode(episode)}
      >
        <ExternalLink size={13} /> Abrir episódio completo
      </button>
    </div>
  );
}
