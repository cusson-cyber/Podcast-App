import { useEffect, useRef, useState, type FormEvent } from 'react';
import {
  ArrowDown,
  ArrowLeft,
  ArrowRight,
  ArrowUp,
  GripVertical,
  Plus,
  RotateCcw,
  Send,
  Sparkles,
  Trash2,
  X,
} from 'lucide-react';
import { PlayerBookmarksPanel } from './PlayerBookmarksPanel';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import {
  askEpisodeQuestion,
  generateEpisodeChapters,
  generateEpisodeSummary,
} from '../services/byokAiClient';
import { DEFAULT_TOOLBAR_ACTIONS } from '../services/appStateHelpers';
import { getCachedSummary, saveCachedSummary } from '../services/offlineStore';
import { formatDurationMs } from '../services/rssAndProxy';
import {
  formatTranscriptForContext,
  resolveCreatorTranscript,
  runProgressiveByokTranscription,
} from '../services/transcriptEngine';
import type {
  EpisodeChapter,
  EpisodeSmartSummary,
  EpisodeTranscript,
  PlayerToolbarAction,
  PodcastEpisode,
} from '../types/models';

export type InlinePlayerPanel =
  | 'none'
  | 'chapters'
  | 'transcript'
  | 'summary'
  | 'qa'
  | 'playlist'
  | 'bookmarks'
  | 'queue'
  | 'reorder';

interface PlayerInlineToolsProps {
  panel: InlinePlayerPanel;
  episode: PodcastEpisode | null;
  onClose: () => void;
  onOpenSettings: () => void;
}

const ACTION_LABELS: Record<PlayerToolbarAction, string> = {
  youtube: 'YouTube',
  chapters: 'Capítulos',
  transcript: 'Transcrição',
  summary: 'Resumo IA',
  qa: 'Perguntar IA',
  effects: 'EQ / Áudio',
  sleep: 'Sono',
  speed: 'Velocidade',
  playlist: 'Playlist',
  bookmark: 'Marcador',
  share: 'Partilhar',
  car_mode: 'Modo Carro',
};

export function PlayerInlineTools({
  panel,
  episode,
  onClose,
  onOpenSettings,
}: PlayerInlineToolsProps) {
  const {
    state,
    moveQueueItemTo,
    moveQueueItem,
    toggleQueue,
    clearQueue,
    createPlaylist,
    toggleEpisodeInPlaylist,
    addBookmark,
    removeBookmark,
    setToolbarActions,
    showToast,
  } = useAppState();
  const { positionMs, seekToMs, playEpisode } = useAudioEngine();

  const [chapters, setChapters] = useState<EpisodeChapter[]>([]);
  const [summary, setSummary] = useState<EpisodeSmartSummary | null>(null);
  const [transcript, setTranscript] = useState<EpisodeTranscript | null>(null);
  const [qaInput, setQaInput] = useState('');
  const [qaAnswer, setQaAnswer] = useState('');
  const [busy, setBusy] = useState(false);
  const [newPlaylistName, setNewPlaylistName] = useState('');
  const [dragQueueIdx, setDragQueueIdx] = useState<number | null>(null);
  const [dragToolIdx, setDragToolIdx] = useState<number | null>(null);
  const abortRef = useRef<AbortController | null>(null);

  useEffect(() => {
    setChapters(episode?.chapters ?? []);
    setSummary(null);
    setTranscript(null);
    setQaAnswer('');
    abortRef.current?.abort();
    if (!episode) return;
    getCachedSummary(episode.id).then((cached) => {
      if (cached) setSummary(cached);
    });
    resolveCreatorTranscript(episode).then((tr) => {
      if (tr) setTranscript(tr);
    });
  }, [episode]);

  useEffect(() => () => abortRef.current?.abort(), []);

  if (panel === 'none') return null;

  const queueEpisodes = state.queue
    .map((id) => state.episodes.find((ep) => ep.id === id))
    .filter((ep): ep is PodcastEpisode => Boolean(ep));

  const moveToolbarItem = (idx: number, delta: number) => {
    const next = state.toolbarActions.slice();
    const target = idx + delta;
    if (target < 0 || target >= next.length) return;
    const [moved] = next.splice(idx, 1);
    next.splice(target, 0, moved);
    setToolbarActions(next);
  };

  const moveToolbarItemTo = (fromIdx: number, toIdx: number) => {
    if (fromIdx === toIdx) return;
    const next = state.toolbarActions.slice();
    if (fromIdx < 0 || fromIdx >= next.length || toIdx < 0 || toIdx >= next.length) return;
    const [moved] = next.splice(fromIdx, 1);
    next.splice(toIdx, 0, moved);
    setToolbarActions(next);
  };

  const handleGenerateSummary = async () => {
    if (!episode) return;
    setBusy(true);
    try {
      const ctx = formatTranscriptForContext(transcript, episode.description);
      const next = await generateEpisodeSummary(episode, ctx);
      setSummary(next);
      await saveCachedSummary(episode.id, next);
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Configure a chave de IA em Definições.');
    } finally {
      setBusy(false);
    }
  };

  const handleGenerateChapters = async () => {
    if (!episode) return;
    setBusy(true);
    try {
      const ctx = formatTranscriptForContext(transcript, episode.description);
      const list = await generateEpisodeChapters(episode, ctx);
      setChapters(list);
      showToast(`${list.length} capítulo(s) gerados.`);
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Configure a chave de IA em Definições.');
    } finally {
      setBusy(false);
    }
  };

  const handleTranscribe = async () => {
    if (!episode) return;
    abortRef.current?.abort();
    const ctrl = new AbortController();
    abortRef.current = ctrl;
    try {
      await runProgressiveByokTranscription(
        episode,
        (next) => {
          setTranscript(next);
          if (next.status === 'NO_KEY') {
            showToast('Adicione uma chave BYOK em Definições para transcrever.');
          }
        },
        ctrl.signal
      );
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Falha na transcrição.');
    }
  };

  const handleAsk = async (e: FormEvent) => {
    e.preventDefault();
    if (!episode || !qaInput.trim()) return;
    setBusy(true);
    try {
      const ctx = formatTranscriptForContext(transcript, episode.description);
      const ans = await askEpisodeQuestion(episode, ctx, qaInput.trim());
      setQaAnswer(ans);
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Erro ao consultar IA.');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div
      className="card"
      style={{
        display: 'grid',
        gap: 10,
        maxHeight: 290,
        overflowY: 'auto',
        background: 'color-mix(in srgb, var(--surface) 95%, transparent)',
      }}
      data-testid={`player_inline_${panel}`}
    >
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
        <strong style={{ fontSize: 13 }}>
          {panel === 'chapters' && `Capítulos (${chapters.length})`}
          {panel === 'transcript' && 'Transcrição'}
          {panel === 'summary' && 'Resumo Inteligente'}
          {panel === 'qa' && 'Perguntar sobre o episódio'}
          {panel === 'playlist' && 'Guardar em Playlist'}
          {panel === 'bookmarks' && `Marcadores (${episode ? state.bookmarks.filter((b) => b.episodeId === episode.id).length : 0})`}
          {panel === 'queue' && `Fila de Reprodução (${queueEpisodes.length})`}
          {panel === 'reorder' && 'Reordenar comandos'}
        </strong>
        <button type="button" className="touch-target" onClick={onClose} aria-label="Fechar painel">
          <X size={18} />
        </button>
      </div>

      {panel === 'chapters' && episode && (
        <>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <span style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
              Toque num capítulo para saltar
            </span>
            <button type="button" className="btn-secondary" style={{ minHeight: 38 }} disabled={busy} onClick={handleGenerateChapters}>
              <Sparkles size={14} color="var(--ai)" /> {busy ? '...' : 'Gerar IA'}
            </button>
          </div>
          {chapters.length === 0 ? (
            <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
              Sem capítulos neste feed. Use IA (BYOK) para gerar a partir das notas/transcrição.
            </div>
          ) : (
            chapters.map((ch, idx) => (
              <button
                key={`${ch.startTimeMs}-${idx}`}
                type="button"
                className="btn-secondary"
                style={{ minHeight: 40, justifyContent: 'flex-start', textAlign: 'left' }}
                onClick={() => seekToMs(ch.startTimeMs)}
              >
                <span className="tabular" style={{ color: 'var(--primary)', fontWeight: 800 }}>
                  {formatDurationMs(ch.startTimeMs)}
                </span>
                <span className="truncate-1">{ch.title}</span>
              </button>
            ))
          )}
        </>
      )}

      {panel === 'transcript' && episode && (
        <>
          <div style={{ display: 'flex', justifyContent: 'space-between', gap: 8 }}>
            <button type="button" className="btn-secondary" style={{ minHeight: 38 }} onClick={handleTranscribe}>
              <Sparkles size={14} color="var(--ai)" /> Transcrever (BYOK)
            </button>
            <button type="button" className="btn-secondary" style={{ minHeight: 38 }} onClick={onOpenSettings}>
              Chaves IA
            </button>
          </div>
          {transcript?.cues?.length ? (
            transcript.cues.slice(0, 80).map((cue) => (
              <button
                key={cue.index}
                type="button"
                className="btn-secondary"
                style={{ minHeight: 40, justifyContent: 'flex-start', textAlign: 'left', height: 'auto', padding: '8px 10px' }}
                onClick={() => seekToMs(cue.startMs)}
              >
                <span className="tabular" style={{ color: 'var(--primary)', fontSize: 11, fontWeight: 800 }}>
                  {formatDurationMs(cue.startMs)}
                </span>
                <span style={{ fontSize: 12, lineHeight: 1.4 }}>{cue.text}</span>
              </button>
            ))
          ) : (
            <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
              Sem transcrição carregada ainda. Inicie com a sua chave BYOK.
            </div>
          )}
        </>
      )}

      {panel === 'summary' && episode && (
        <>
          <button type="button" className="btn-secondary" style={{ minHeight: 38, justifySelf: 'start' }} disabled={busy} onClick={handleGenerateSummary}>
            <Sparkles size={14} color="var(--ai)" /> {busy ? 'A gerar...' : 'Gerar Resumo (BYOK)'}
          </button>
          {summary ? (
            <div style={{ fontSize: 13, lineHeight: 1.45, display: 'grid', gap: 6 }}>
              <p style={{ margin: 0 }}>{summary.executiveSummary}</p>
              {summary.keyTakeaways.map((k, i) => (
                <div key={i} style={{ color: 'var(--text-secondary)' }}>• {k}</div>
              ))}
            </div>
          ) : (
            <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
              Resumo gerado localmente usando a sua chave BYOK.
            </div>
          )}
        </>
      )}

      {panel === 'qa' && episode && (
        <>
          <form onSubmit={handleAsk} style={{ display: 'flex', gap: 6 }}>
            <input
              className="input-field"
              style={{ minHeight: 42 }}
              value={qaInput}
              onChange={(e) => setQaInput(e.target.value)}
              placeholder="Pergunte algo sobre este episódio..."
            />
            <button type="submit" className="btn-primary" style={{ minHeight: 42 }} disabled={busy}>
              <Send size={15} />
            </button>
          </form>
          {qaAnswer && <div style={{ fontSize: 13, lineHeight: 1.45 }}>{qaAnswer}</div>}
        </>
      )}

      {panel === 'playlist' && episode && (
        <>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              if (!newPlaylistName.trim()) return;
              createPlaylist(newPlaylistName);
              setNewPlaylistName('');
            }}
            style={{ display: 'flex', gap: 6 }}
          >
            <input
              className="input-field"
              style={{ minHeight: 42 }}
              value={newPlaylistName}
              onChange={(e) => setNewPlaylistName(e.target.value)}
              placeholder="Nova playlist..."
            />
            <button type="submit" className="btn-primary" style={{ minHeight: 42 }}>
              <Plus size={16} />
            </button>
          </form>
          {state.playlists.map((pl) => {
            const inside = pl.episodeIds.includes(episode.id);
            return (
              <button
                key={pl.id}
                type="button"
                className={`chip${inside ? ' selected' : ''}`}
                style={{ justifyContent: 'space-between' }}
                onClick={() => toggleEpisodeInPlaylist(pl.id, episode.id)}
              >
                <span>{pl.name}</span>
                <span>{inside ? '✓ Na lista' : '+ Adicionar'}</span>
              </button>
            );
          })}
        </>
      )}

      {panel === 'bookmarks' && episode && (
        <PlayerBookmarksPanel
          episode={episode}
          bookmarks={state.bookmarks.filter((b) => b.episodeId === episode.id)}
          positionMs={positionMs}
          onAddBookmark={addBookmark}
          onRemoveBookmark={removeBookmark}
          onSeekMs={seekToMs}
        />
      )}

      {panel === 'queue' && (
        <>
          {queueEpisodes.length > 0 && (
            <button type="button" className="btn-secondary" style={{ minHeight: 36, justifySelf: 'start' }} onClick={clearQueue}>
              Limpar fila
            </button>
          )}
          {queueEpisodes.length === 0 ? (
            <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>A fila está vazia.</div>
          ) : (
            queueEpisodes.map((ep, idx) => (
              <div
                key={ep.id}
                draggable
                onDragStart={() => setDragQueueIdx(idx)}
                onDragOver={(e) => e.preventDefault()}
                onDrop={() => {
                  if (dragQueueIdx !== null) moveQueueItemTo(dragQueueIdx, idx);
                  setDragQueueIdx(null);
                }}
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  gap: 6,
                  padding: '6px 8px',
                  borderRadius: 10,
                  border: '0.75px solid var(--outline-hairline)',
                  background: 'var(--bg)',
                }}
              >
                <GripVertical size={16} color="var(--text-secondary)" />
                <button
                  type="button"
                  style={{ flex: 1, minWidth: 0, textAlign: 'left' }}
                  onClick={() => playEpisode(ep, state.episodeProgress[ep.id] ?? 0)}
                >
                  <div style={{ fontSize: 12.5, fontWeight: 700 }} className="truncate-1">{ep.title}</div>
                  <div style={{ fontSize: 11, color: 'var(--text-secondary)' }} className="truncate-1">{ep.creatorName}</div>
                </button>
                <button type="button" className="touch-target" disabled={idx === 0} onClick={() => moveQueueItem(idx, -1)} aria-label="Subir">
                  <ArrowUp size={15} />
                </button>
                <button type="button" className="touch-target" disabled={idx === queueEpisodes.length - 1} onClick={() => moveQueueItem(idx, 1)} aria-label="Descer">
                  <ArrowDown size={15} />
                </button>
                <button type="button" className="touch-target" onClick={() => toggleQueue(ep.id)} aria-label="Remover">
                  <Trash2 size={15} />
                </button>
              </div>
            ))
          )}
        </>
      )}

      {panel === 'reorder' && (
        <div style={{ display: 'grid', gap: 6 }}>
          <button
            type="button"
            className="btn-secondary"
            style={{ minHeight: 36, justifySelf: 'start' }}
            onClick={() => setToolbarActions(DEFAULT_TOOLBAR_ACTIONS)}
            data-testid="player_toolbar_reset_order_button"
          >
            <RotateCcw size={14} /> Padrão
          </button>
          {state.toolbarActions.map((act, idx) => (
            <div
              key={act}
              draggable
              onDragStart={() => setDragToolIdx(idx)}
              onDragOver={(e) => e.preventDefault()}
              onDrop={() => {
                if (dragToolIdx !== null) moveToolbarItemTo(dragToolIdx, idx);
                setDragToolIdx(null);
              }}
              onDragEnd={() => setDragToolIdx(null)}
              style={{
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'space-between',
                padding: '4px 8px',
                borderRadius: 10,
                border: `0.75px solid ${dragToolIdx === idx ? 'var(--primary)' : 'var(--outline-hairline)'}`,
                opacity: dragToolIdx === idx ? 0.6 : 1,
                cursor: 'grab',
              }}
            >
              <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                <GripVertical size={15} color="var(--text-secondary)" />
                <span style={{ fontSize: 12.5, fontWeight: 700 }}>{ACTION_LABELS[act]}</span>
              </div>
              <div style={{ display: 'flex' }}>
                <button type="button" className="touch-target" disabled={idx === 0} onClick={() => moveToolbarItem(idx, -1)} aria-label="Mover para a esquerda">
                  <ArrowLeft size={15} />
                </button>
                <button type="button" className="touch-target" disabled={idx === state.toolbarActions.length - 1} onClick={() => moveToolbarItem(idx, 1)} aria-label="Mover para a direita">
                  <ArrowRight size={15} />
                </button>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
