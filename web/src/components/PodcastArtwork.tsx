import { useEffect, useState, type CSSProperties } from 'react';
import {
  buildImageProxyFallbackUrl,
  getCachedRecoveredArtwork,
  isPlaceholderArtwork,
  normalizeArtworkUrl,
  recoverPodcastArtwork,
} from '../services/artworkRecoveryService';

interface PodcastArtworkProps {
  src?: string | null;
  alt: string;
  title?: string;
  author?: string;
  feedUrl?: string;
  className?: string;
  style?: CSSProperties;
  loading?: 'lazy' | 'eager';
  ariaHidden?: boolean;
}

const FALLBACK_ICON = '/lydracast-icon.jpg';

export function PodcastArtwork({
  src,
  alt,
  title,
  author,
  feedUrl,
  className,
  style,
  loading = 'lazy',
  ariaHidden = false,
}: PodcastArtworkProps) {
  const cached = getCachedRecoveredArtwork(feedUrl, title);
  const initialNormalized = cached || normalizeArtworkUrl(src);
  const [currentSrc, setCurrentSrc] = useState<string>(initialNormalized);
  const [stage, setStage] = useState<'primary' | 'proxy' | 'apple' | 'fallback'>(
    isPlaceholderArtwork(initialNormalized) ? 'apple' : 'primary'
  );

  useEffect(() => {
    const nextCached = getCachedRecoveredArtwork(feedUrl, title);
    const nextNorm = nextCached || normalizeArtworkUrl(src);
    setCurrentSrc(nextNorm);
    setStage(isPlaceholderArtwork(nextNorm) ? 'apple' : 'primary');
  }, [feedUrl, src, title]);

  // If artwork was blank/placeholder initially, proactively recover via Apple Directory
  useEffect(() => {
    if (stage !== 'apple' || (!title && !feedUrl)) return;
    let active = true;
    recoverPodcastArtwork({ title, author, feedUrl }).then((recovered) => {
      if (!active) return;
      if (recovered) {
        setCurrentSrc(recovered);
        setStage('apple');
      } else {
        setCurrentSrc(FALLBACK_ICON);
        setStage('fallback');
      }
    });
    return () => {
      active = false;
    };
  }, [author, feedUrl, stage, title]);

  const handleError = () => {
    if (stage === 'primary' && src && !isPlaceholderArtwork(src)) {
      const proxied = buildImageProxyFallbackUrl(src);
      if (proxied) {
        setStage('proxy');
        setCurrentSrc(proxied);
        return;
      }
    }
    if (stage === 'primary' || stage === 'proxy') {
      setStage('apple');
      return;
    }
    setStage('fallback');
    setCurrentSrc(FALLBACK_ICON);
  };

  return (
    <img
      src={currentSrc}
      alt={alt}
      className={className}
      style={style}
      loading={loading}
      referrerPolicy="no-referrer"
      aria-hidden={ariaHidden || undefined}
      onError={handleError}
    />
  );
}
