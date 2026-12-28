import { useEffect, type MutableRefObject } from 'react';
import type { PlayableItem } from '../types/models';

interface MediaSessionBindingsOptions {
  audioRef: MutableRefObject<HTMLAudioElement | null>;
  currentItemRef: MutableRefObject<PlayableItem | null>;
  seekByMs: (deltaMs: number) => void;
  seekToMs: (ms: number) => void;
  toggleMute: () => void;
  togglePlayPause: () => void;
}

export function useMediaSessionBindings({
  audioRef,
  currentItemRef,
  seekByMs,
  seekToMs,
  toggleMute,
  togglePlayPause,
}: MediaSessionBindingsOptions) {
  useEffect(() => {
    if ('mediaSession' in navigator) {
      navigator.mediaSession.setActionHandler('play', () =>
        audioRef.current?.play().catch(() => undefined)
      );
      navigator.mediaSession.setActionHandler('pause', () => audioRef.current?.pause());
      navigator.mediaSession.setActionHandler('seekbackward', () => seekByMs(-15000));
      navigator.mediaSession.setActionHandler('seekforward', () => seekByMs(30000));
      try {
        navigator.mediaSession.setActionHandler('seekto', (details) => {
          if (typeof details.seekTime === 'number') seekToMs(details.seekTime * 1000);
        });
      } catch {
        // Older Safari versions may not support seekto.
      }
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
  }, [audioRef, currentItemRef, seekByMs, seekToMs, toggleMute, togglePlayPause]);
}
