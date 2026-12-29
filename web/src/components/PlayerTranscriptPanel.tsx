import { useEffect, useMemo, useRef, useState } from 'react';
import { Sparkles } from 'lucide-react';
import { hasAnyByokKey } from '../services/byokVault';
import { formatDurationMs } from '../services/rssAndProxy';
import {
  resolveCreatorTranscript,
  runProgressiveByokTranscription,
} from '../services/transcriptEngine';
import type { EpisodeTranscript, PodcastEpisode } from '../types/models';

export const TRANSCRIPT_EMPTY_RSS_MSG = 'Este episódio não inclui transcrição no feed RSS.';
export const TRANSCRIPT_GENERATE_BYOK_LABEL = 'Gerar transcrição (usa a tua chave de IA)';

export function getTranscriptSourceBadge(transcript: EpisodeTranscript | null): 'RSS' | 'IA (BYOK)' | null {
  if (!transcript || transcript.cues.length === 0) return null;
  if (transcript.source === 'AUTHOR_RSS') return 'RSS';
  if (transcript.source === 'AI_GENERATED' || transcript.source === 'AI_STREAMING') return 'IA (BYOK)';
  return null;
}

function findActiveCueIndex(transcript: EpisodeTranscript | null, positionMs: number): number {
  if (!transcript || !transcript.hasExactTimestamps || positionMs < 0 || transcript.cues.length === 0) {
    return -1;
  }
  const cues = transcript.cues;
  let active = -1;
  for (let i = 0; i < cues.length; i += 1) {
    if (cues[i].startMs <= positionMs) active = i;
    else break;
  }
  return active;
}

interface PlayerTranscriptPanelProps {
  episode: PodcastEpisode;
  enabled?: boolean;
  positionMs: number;
  externalTranscript?: EpisodeTranscript | null;
  maxHeight?: number;
  onSeekToMs: (ms: number) => void;
  onOpenSettings: () => void;
  onTranscriptChange?: (transcript: EpisodeTranscript | null) => void;
  onToast?: (msg: string) => void;
}

export function PlayerTranscriptPanel({
  episode,
  enabled = true,
  positionMs,
  externalTranscript,
  maxHeight = 260,
  onSeekToMs,
  onOpenSettings,
  onTranscriptChange,
  onToast,
}: PlayerTranscriptPanelProps) {
  const [transcript, setTranscript] = useState<EpisodeTranscript | null>(externalTranscript ?? null);
  const [loadState, setLoadState] = useState<'idle' | 'loading' | 'ready' | 'empty'>('idle');
  const [aiError, setAiError] = useState('');
  const [autoFollow, setAutoFollow] = useState(true);
  const checkedEpisodeIdRef = useRef<string | null>(null);
  const abortRef = useRef<AbortController | null>(null);
  const listRef = useRef<HTMLDivElement | null>(null);
  const activeCueRef = useRef<HTMLButtonElement | null>(null);
  const lastScrolledIdxRef = useRef<number>(-1);

  useEffect(() => {
    if (externalTranscript !== undefined && externalTranscript !== transcript) {
      setTranscript(externalTranscript);
      if (externalTranscript && externalTranscript.cues.length > 0) {
        setLoadState('ready');
      }
    }
  }, [externalTranscript]);

  useEffect(() => {
    if (checkedEpisodeIdRef.current !== episode.id) {
      checkedEpisodeIdRef.current = null;
      abortRef.current?.abort();
      setTranscript(externalTranscript ?? null);
      setAiError('');
      setLoadState(externalTranscript?.cues?.length ? 'ready' : 'idle');
      setAutoFollow(true);
      lastScrolledIdxRef.current = -1;
    }
  }, [episode.id]);

  // Priority 1: Lazy-load native RSS <podcast:transcript> ONLY when panel is opened/enabled
  useEffect(() => {
    if (!enabled) return;
    if (checkedEpisodeIdRef.current === episode.id) return;
    if (transcript && transcript.cues.length > 0) {
      checkedEpisodeIdRef.current = episode.id;
      setLoadState('ready');
      return;
    }

    checkedEpisodeIdRef.current = episode.id;
    const ctrl = new AbortController();
    abortRef.current?.abort();
    abortRef.current = ctrl;
    setLoadState('loading');

    resolveCreatorTranscript(episode, ctrl.signal)
      .then((found) => {
        if (ctrl.signal.aborted) return;
        if (found && found.cues.length > 0) {
          setTranscript(found);
          setLoadState('ready');
          onTranscriptChange?.(found);
        } else {
          setLoadState('empty');
        }
      })
      .catch(() => {
        if (!ctrl.signal.aborted) setLoadState('empty');
      });

    return () => ctrl.abort();
  }, [enabled, episode.id]);

  useEffect(() => () => abortRef.current?.abort(), []);

  const badge = getTranscriptSourceBadge(transcript);
  const activeIdx = useMemo(() => findActiveCueIndex(transcript, positionMs), [transcript, positionMs]);

  useEffect(() => {
    if (!autoFollow || activeIdx < 0 || activeIdx === lastScrolledIdxRef.current) return;
    lastScrolledIdxRef.current = activeIdx;
    const btn = activeCueRef.current;
    const container = listRef.current;
    if (!btn || !container) return;
    const targetTop = btn.offsetTop - container.clientHeight * 0.35;
    container.scrollTo({ top: Math.max(0, targetTop), behavior: 'smooth' });
  }, [activeIdx, autoFollow]);

  // Priority 2: BYOK fallback — redirect straight to BYOK config if no key exists
  const handleGenerateByok = async () => {
    if (!hasAnyByokKey()) {
      onOpenSettings();
      return;
    }
    abortRef.current?.abort();
    const ctrl = new AbortController();
    abortRef.current = ctrl;
    setAiError('');
    setLoadState('loading');
    try {
      await runProgressiveByokTranscription(
        episode,
        (next) => {
          if (ctrl.signal.aborted) return;
          if (next.status === 'NO_KEY') {
            setLoadState('empty');
            onOpenSettings();
            return;
          }
          setTranscript(next);
          onTranscriptChange?.(next);
          if (next.cues.length > 0) setLoadState('ready');
        },
        ctrl.signal
      );
      if (!ctrl.signal.aborted) {
        setLoadState((prev) => (prev === 'loading' ? 'empty' : prev));
      }
    } catch (err) {
      if (ctrl.signal.aborted) return;
      const msg = err instanceof Error ? err.message : 'Não foi possível gerar a transcrição.';
      setAiError(msg);
      onToast?.(msg);
      setLoadState((prev) => (prev === 'ready' ? 'ready' : 'empty'));
    }
  };

  const isLoading = loadState === 'loading' || transcript?.status === 'LOADING';
  const hasCues = Boolean(transcript && transcript.cues.length > 0);
  const isStreaming = transcript?.status === 'PARTIAL';

  return (
    <div style={{ display: 'grid', gap: 8 }} data-testid="player_transcript_panel">
      {(badge || (hasCues && transcript?.hasExactTimestamps)) && (
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 8 }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
            {badge && (
              <span
                className="badge"
                data-testid="transcript_source_badge"
                style={{
                  fontSize: 10,
                  fontWeight: 800,
                  letterSpacing: 0.4,
                  padding: '2px 8px',
                  borderRadius: 6,
                  border: '0.75px solid var(--outline)',
                  color: badge === 'RSS' ? 'var(--primary)' : 'var(--ai)',
                  background: 'var(--bg)',
                }}
              >
                {badge}
              </span>
            )}
            {transcript?.language && (
              <span style={{ fontSize: 10.5, fontWeight: 700, color: 'var(--text-secondary)' }}>
                {transcript.language.toUpperCase()}
              </span>
            )}
            {isStreaming && (
              <span style={{ fontSize: 11, fontWeight: 700, color: 'var(--ai)' }}>
                A transcrever...
              </span>
            )}
          </div>
          {hasCues && transcript?.hasExactTimestamps && !autoFollow && (
            <button
              type="button"
              className="chip"
              style={{ minHeight: 32, padding: '0 10px', fontSize: 11 }}
              onClick={() => {
                setAutoFollow(true);
                lastScrolledIdxRef.current = -1;
              }}
            >
              Seguir áudio
            </button>
          )}
        </div>
      )}

      {isLoading && !hasCues && (
        <div style={{ display: 'grid', gap: 6, padding: '8px 0' }}>
          <div className="signal-bar">
            <div className="signal-bar-fill indeterminate" style={{ background: 'var(--primary)' }} />
          </div>
          <span style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
            {episode.transcriptUrl
              ? 'A carregar transcrição do feed RSS...'
              : 'A preparar transcrição com a tua chave de IA...'}
          </span>
        </div>
      )}

      {hasCues && transcript && (
        <>
          {!transcript.hasExactTimestamps && (
            <div style={{ fontSize: 11, color: 'var(--text-secondary)' }}>
              Texto sem marcação temporal exata (tempos aproximados).
            </div>
          )}
          <div
            ref={listRef}
            onScroll={() => {
              // User scrolled manually: let them read freely until they tap "Seguir áudio".
            }}
            onWheel={() => {
              if (autoFollow) setAutoFollow(false);
            }}
            onTouchMove={() => {
              if (autoFollow) setAutoFollow(false);
            }}
            style={{
              display: 'grid',
              gap: 6,
              maxHeight,
              overflowY: 'auto',
              paddingRight: 2,
              paddingBottom: 'env(safe-area-inset-bottom, 0px)',
            }}
          >
            {transcript.cues.map((cue, idx) => {
              const isActive = idx === activeIdx;
              return (
                <button
                  key={`${cue.index}-${cue.startMs}`}
                  ref={isActive ? activeCueRef : null}
                  type="button"
                  onClick={() => {
                    setAutoFollow(true);
                    onSeekToMs(cue.startMs);
                  }}
                  style={{
                    minHeight: 48,
                    display: 'flex',
                    alignItems: 'flex-start',
                    gap: 10,
                    textAlign: 'left',
                    padding: '8px 10px',
                    borderRadius: 10,
                    border: `1px solid ${isActive ? 'var(--primary)' : 'var(--outline-hairline)'}`,
                    background: isActive
                      ? 'color-mix(in srgb, var(--primary) 12%, var(--surface))'
                      : 'var(--bg)',
                    color: isActive ? 'var(--text-primary)' : 'var(--text-secondary)',
                    fontWeight: isActive ? 600 : 400,
                    transition: 'background 150ms ease, border-color 150ms ease',
                  }}
                >
                  <span
                    className="tabular"
                    style={{
                      fontSize: 11,
                      fontWeight: 800,
                      color: isActive ? 'var(--primary)' : 'var(--text-secondary)',
                      minWidth: 42,
                      paddingTop: 1,
                    }}
                  >
                    {formatDurationMs(cue.startMs)}
                  </span>
                  <span style={{ fontSize: 12.5, lineHeight: 1.45 }}>
                    {cue.speaker ? <strong style={{ color: 'var(--text-primary)' }}>{cue.speaker}: </strong> : null}
                    {cue.text}
                  </span>
                </button>
              );
            })}
          </div>
        </>
      )}

      {!isLoading && !hasCues && (
        <div
          style={{
            display: 'grid',
            gap: 10,
            padding: '6px 0',
            paddingBottom: 'env(safe-area-inset-bottom, 0px)',
          }}
        >
          <p
            style={{ margin: 0, fontSize: 12.5, color: 'var(--text-secondary)', lineHeight: 1.45 }}
            data-testid="transcript_empty_rss_msg"
          >
            {TRANSCRIPT_EMPTY_RSS_MSG}
          </p>
          {aiError && (
            <p style={{ margin: 0, fontSize: 12, color: 'var(--live-red)' }}>
              {aiError}
            </p>
          )}
          <button
            type="button"
            className="btn-secondary"
            style={{ minHeight: 48, justifyContent: 'center', gap: 8 }}
            onClick={handleGenerateByok}
            data-testid="transcript_generate_byok_btn"
          >
            <Sparkles size={15} color="var(--ai)" />
            <span>{TRANSCRIPT_GENERATE_BYOK_LABEL}</span>
          </button>
        </div>
      )}
    </div>
  );
}
