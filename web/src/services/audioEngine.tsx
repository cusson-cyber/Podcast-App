import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useRef,
  useState,
  type ReactNode,
} from 'react';
import type { PlayableItem, PodcastEpisode, RadioStation } from '../types/models';
import { getAudioBlob } from './offlineStore';
import { buildProxyUrl, isSafeHttpUrl } from './rssAndProxy';

interface AudioContextValue {
  currentItem: PlayableItem | null;
  isPlaying: boolean;
  isBuffering: boolean;
  positionMs: number;
  durationMs: number;
  playbackSpeed: number;
  isMuted: boolean;
  errorText: string | null;
  playEpisode: (episode: PodcastEpisode, startMs?: number) => Promise<void>;
  playRadio: (station: RadioStation) => void;
  togglePlayPause: () => void;
  seekToMs: (ms: number) => void;
  seekByMs: (deltaMs: number) => void;
  setPlaybackSpeed: (speed: number) => void;
  toggleMute: () => void;
  stopAndClear: () => void;
}

const AudioEngineContext = createContext<AudioContextValue | null>(null);

interface AudioEngineProviderProps {
  children: ReactNode;
  initialSpeed: number;
  onProgress?: (episodeId: string, positionMs: number, durationMs: number) => void;
  onEpisodeEnded?: (episodeId: string) => void;
  onSpeedChanged?: (speed: number) => void;
}

export function AudioEngineProvider({
  children,
  initialSpeed,
  onProgress,
  onEpisodeEnded,
  onSpeedChanged,
}: AudioEngineProviderProps) {
  const audioRef = useRef<HTMLAudioElement | null>(null);
  const blobUrlRef = useRef<string | null>(null);
  const retryRadioCountRef = useRef(0);
  const currentItemRef = useRef<PlayableItem | null>(null);

  const [currentItem, setCurrentItem] = useState<PlayableItem | null>(null);
  const [isPlaying, setIsPlaying] = useState(false);
  const [isBuffering, setIsBuffering] = useState(false);
  const [positionMs, setPositionMs] = useState(0);
  const [durationMs, setDurationMs] = useState(0);
  const [playbackSpeed, setPlaybackSpeedState] = useState(initialSpeed || 1);
  const [isMuted, setIsMuted] = useState(false);
  const [errorText, setErrorText] = useState<string | null>(null);

  useEffect(() => {
    setPlaybackSpeedState(initialSpeed || 1);
    if (audioRef.current) audioRef.current.playbackRate = initialSpeed || 1;
  }, [initialSpeed]);

  const revokeBlobUrl = useCallback(() => {
    if (blobUrlRef.current) {
      URL.revokeObjectURL(blobUrlRef.current);
      blobUrlRef.current = null;
    }
  }, []);

  const updateMediaSession = useCallback((item: PlayableItem) => {
    if (!('mediaSession' in navigator)) return;
    const title = item.kind === 'episode' ? item.episode.title : item.station.name;
    const artist =
      item.kind === 'episode' ? item.episode.creatorName : `Em direto · ${item.station.region}`;
    const artwork = item.kind === 'episode' ? item.episode.creatorAvatar : item.station.imageUrl;
    navigator.mediaSession.metadata = new MediaMetadata({
      title,
      artist,
      album: 'Lydra',
      artwork: artwork ? [{ src: artwork, sizes: '512x512', type: 'image/jpeg' }] : [],
    });
  }, []);

  const playEpisode = useCallback(
    async (episode: PodcastEpisode, startMs = 0) => {
      const audio = audioRef.current;
      if (!audio) return;
      setErrorText(null);
      setIsBuffering(true);
      revokeBlobUrl();
      retryRadioCountRef.current = 0;

      const item: PlayableItem = { kind: 'episode', episode };
      currentItemRef.current = item;
      setCurrentItem(item);
      setDurationMs(episode.fullDurationMs || 0);
      setPositionMs(startMs);
      updateMediaSession(item);

      try {
        const offlineBlob = await getAudioBlob(episode.id);
        if (offlineBlob) {
          const url = URL.createObjectURL(offlineBlob);
          blobUrlRef.current = url;
          audio.src = url;
        } else if (isSafeHttpUrl(episode.audioUrl)) {
          audio.src = episode.audioUrl;
        } else {
          throw new Error('Ligação de áudio inválida.');
        }

        audio.playbackRate = playbackSpeed;
        audio.currentTime = Math.max(0, startMs / 1000);
        await audio.play();
      } catch (err) {
        setIsBuffering(false);
        setIsPlaying(false);
        setErrorText(
          err instanceof Error ? err.message : 'Não foi possível reproduzir este episódio.'
        );
      }
    },
    [playbackSpeed, revokeBlobUrl, updateMediaSession]
  );

  const playRadio = useCallback(
    (station: RadioStation) => {
      const audio = audioRef.current;
      if (!audio) return;
      if (!isSafeHttpUrl(station.streamUrl)) {
        setErrorText('Endereço de transmissão inválido.');
        return;
      }
      setErrorText(null);
      setIsBuffering(true);
      revokeBlobUrl();
      retryRadioCountRef.current = 0;

      const item: PlayableItem = { kind: 'radio', station };
      currentItemRef.current = item;
      setCurrentItem(item);
      setDurationMs(0);
      setPositionMs(0);
      updateMediaSession(item);

      audio.playbackRate = 1;
      audio.src = station.streamUrl;
      audio.play().catch(() => {
        audio.src = buildProxyUrl(station.streamUrl);
        audio.play().catch(() => {
          setIsBuffering(false);
          setIsPlaying(false);
          setErrorText('Stream de rádio indisponível no momento.');
        });
      });
    },
    [revokeBlobUrl, updateMediaSession]
  );

  const togglePlayPause = useCallback(() => {
    const audio = audioRef.current;
    if (!audio || !currentItemRef.current) return;
    if (audio.paused) {
      audio.play().catch(() => {
        setErrorText('Interaja com o leitor para retomar a reprodução.');
      });
    } else {
      audio.pause();
    }
  }, []);

  const seekToMs = useCallback((ms: number) => {
    const audio = audioRef.current;
    if (!audio || currentItemRef.current?.kind !== 'episode') return;
    const clamped = Math.max(0, ms);
    audio.currentTime = clamped / 1000;
    setPositionMs(clamped);
  }, []);

  const seekByMs = useCallback(
    (deltaMs: number) => {
      const audio = audioRef.current;
      if (!audio || currentItemRef.current?.kind !== 'episode') return;
      const next = Math.max(
        0,
        Math.min((audio.duration || durationMs / 1000) * 1000, audio.currentTime * 1000 + deltaMs)
      );
      audio.currentTime = next / 1000;
      setPositionMs(next);
    },
    [durationMs]
  );

  const setPlaybackSpeed = useCallback(
    (speed: number) => {
      setPlaybackSpeedState(speed);
      onSpeedChanged?.(speed);
      if (audioRef.current && currentItemRef.current?.kind === 'episode') {
        audioRef.current.playbackRate = speed;
      }
    },
    [onSpeedChanged]
  );

  const toggleMute = useCallback(() => {
    const audio = audioRef.current;
    if (!audio) return;
    audio.muted = !audio.muted;
    setIsMuted(audio.muted);
  }, []);

  const stopAndClear = useCallback(() => {
    const audio = audioRef.current;
    if (audio) {
      audio.pause();
      audio.removeAttribute('src');
      audio.load();
    }
    revokeBlobUrl();
    currentItemRef.current = null;
    setCurrentItem(null);
    setIsPlaying(false);
    setIsBuffering(false);
    setPositionMs(0);
    setDurationMs(0);
    setErrorText(null);
  }, [revokeBlobUrl]);

  // Attach persistent MediaSession handlers and desktop keyboard shortcuts.
  useEffect(() => {
    if ('mediaSession' in navigator) {
      navigator.mediaSession.setActionHandler('play', () => audioRef.current?.play().catch(() => undefined));
      navigator.mediaSession.setActionHandler('pause', () => audioRef.current?.pause());
      navigator.mediaSession.setActionHandler('seekbackward', () => seekByMs(-15000));
      navigator.mediaSession.setActionHandler('seekforward', () => seekByMs(30000));
    }

    const onKeyDown = (e: KeyboardEvent) => {
      const target = e.target as HTMLElement | null;
      if (
        target &&
        (target.tagName === 'INPUT' ||
          target.tagName === 'TEXTAREA' ||
          target.tagName === 'SELECT' ||
          target.isContentEditable)
      ) {
        return;
      }
      if (!currentItemRef.current) return;
      if (e.code === 'Space') {
        e.preventDefault();
        togglePlayPause();
      } else if (e.code === 'ArrowRight' && currentItemRef.current.kind === 'episode') {
        e.preventDefault();
        seekByMs(30000);
      } else if (e.code === 'ArrowLeft' && currentItemRef.current.kind === 'episode') {
        e.preventDefault();
        seekByMs(-15000);
      } else if (e.key === 'm' || e.key === 'M') {
        toggleMute();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [seekByMs, toggleMute, togglePlayPause]);

  useEffect(() => {
    return () => revokeBlobUrl();
  }, [revokeBlobUrl]);

  return (
    <AudioEngineContext.Provider
      value={{
        currentItem,
        isPlaying,
        isBuffering,
        positionMs,
        durationMs,
        playbackSpeed,
        isMuted,
        errorText,
        playEpisode,
        playRadio,
        togglePlayPause,
        seekToMs,
        seekByMs,
        setPlaybackSpeed,
        toggleMute,
        stopAndClear,
      }}
    >
      {children}
      <audio
        ref={audioRef}
        preload="metadata"
        onPlay={() => {
          setIsPlaying(true);
          setIsBuffering(false);
          setErrorText(null);
        }}
        onPause={() => setIsPlaying(false)}
        onWaiting={() => setIsBuffering(true)}
        onCanPlay={() => setIsBuffering(false)}
        onLoadedMetadata={(e) => {
          const el = e.currentTarget;
          if (currentItemRef.current?.kind === 'episode' && Number.isFinite(el.duration)) {
            setDurationMs(Math.round(el.duration * 1000));
          }
        }}
        onTimeUpdate={(e) => {
          const el = e.currentTarget;
          const item = currentItemRef.current;
          if (item?.kind !== 'episode') return;
          const pos = Math.round(el.currentTime * 1000);
          const dur = Number.isFinite(el.duration) ? Math.round(el.duration * 1000) : durationMs;
          setPositionMs(pos);
          onProgress?.(item.episode.id, pos, dur);
        }}
        onEnded={() => {
          const item = currentItemRef.current;
          setIsPlaying(false);
          if (item?.kind === 'episode') {
            onEpisodeEnded?.(item.episode.id);
          }
        }}
        onError={() => {
          const item = currentItemRef.current;
          if (item?.kind === 'radio' && retryRadioCountRef.current < 1) {
            retryRadioCountRef.current += 1;
            const el = audioRef.current;
            if (el) {
              el.src = buildProxyUrl(item.station.streamUrl);
              el.play().catch(() => {
                setIsBuffering(false);
                setIsPlaying(false);
                setErrorText('Stream de rádio indisponível no browser.');
              });
              return;
            }
          }
          setIsBuffering(false);
          setIsPlaying(false);
          setErrorText('Falha ao carregar o áudio.');
        }}
      />
    </AudioEngineContext.Provider>
  );
}

export function useAudioEngine(): AudioContextValue {
  const ctx = useContext(AudioEngineContext);
  if (!ctx) throw new Error('useAudioEngine deve ser usado dentro de AudioEngineProvider.');
  return ctx;
}
