import { useCallback, useEffect, useRef, useState, type PointerEvent } from 'react';
import { ChevronLeft, ChevronRight } from 'lucide-react';
import { PodcastArtwork } from './PodcastArtwork';
import { isPlaceholderArtwork, normalizeArtworkUrl } from '../services/artworkRecoveryService';
import type { ForYouRecommendation } from '../services/forYouEngine';

interface ForYouArtworkCarouselProps {
  items: ForYouRecommendation[];
  activeIndex: number;
  disableKeyboard?: boolean;
  onActiveIndexChange: (nextIndex: number) => void;
  onCenterArtworkTap: (rec: ForYouRecommendation) => void;
}

export function ForYouArtworkCarousel({
  items,
  activeIndex,
  disableKeyboard = false,
  onActiveIndexChange,
  onCenterArtworkTap,
}: ForYouArtworkCarouselProps) {
  const trackRef = useRef<HTMLDivElement | null>(null);
  const slideRefs = useRef<Array<HTMLDivElement | null>>([]);
  const settleTimerRef = useRef<number | null>(null);
  const suppressSyncUntilRef = useRef<number>(0);
  const dragRef = useRef<{
    active: boolean;
    pointerId: number;
    startX: number;
    startScrollLeft: number;
    moved: boolean;
  }>({
    active: false,
    pointerId: -1,
    startX: 0,
    startScrollLeft: 0,
    moved: false,
  });
  const lastDragEndAtRef = useRef<number>(0);
  const [isDragging, setIsDragging] = useState(false);

  const findClosestIndex = useCallback(() => {
    const track = trackRef.current;
    if (!track || items.length === 0) return 0;
    const viewportCenter = track.scrollLeft + track.clientWidth / 2;
    let bestIdx = 0;
    let bestDist = Number.POSITIVE_INFINITY;
    for (let i = 0; i < items.length; i += 1) {
      const el = slideRefs.current[i];
      if (!el) continue;
      const slideCenter = el.offsetLeft + el.offsetWidth / 2;
      const dist = Math.abs(slideCenter - viewportCenter);
      if (dist < bestDist) {
        bestDist = dist;
        bestIdx = i;
      }
    }
    return bestIdx;
  }, [items.length]);

  const scrollToSlide = useCallback(
    (idx: number, behavior: ScrollBehavior = 'smooth') => {
      const track = trackRef.current;
      const el = slideRefs.current[idx];
      if (!track || !el) return;
      const targetLeft = Math.max(0, el.offsetLeft + el.offsetWidth / 2 - track.clientWidth / 2);
      if (Math.abs(track.scrollLeft - targetLeft) < 2) return;
      suppressSyncUntilRef.current = Date.now() + (behavior === 'smooth' ? 420 : 120);
      track.scrollTo({ left: targetLeft, behavior });
    },
    []
  );

  // Sync horizontal scroll position whenever activeIndex changes externally
  useEffect(() => {
    if (items.length === 0) return;
    const clamped = Math.max(0, Math.min(items.length - 1, activeIndex));
    const currentVisual = findClosestIndex();
    if (currentVisual !== clamped) {
      scrollToSlide(clamped, 'smooth');
    }
  }, [activeIndex, findClosestIndex, items.length, scrollToSlide]);

  // Re-center active cover smoothly when viewport resizes
  useEffect(() => {
    const track = trackRef.current;
    if (!track || typeof ResizeObserver === 'undefined') return undefined;
    const ro = new ResizeObserver(() => {
      scrollToSlide(activeIndex, 'auto');
    });
    ro.observe(track);
    return () => ro.disconnect();
  }, [activeIndex, scrollToSlide]);

  // Preload previous and next cover artworks for fluid Safari/iOS transitions
  useEffect(() => {
    [activeIndex - 1, activeIndex + 1].forEach((idx) => {
      const rec = items[idx];
      if (!rec) return;
      const url = normalizeArtworkUrl(rec.episode.creatorAvatar);
      if (!isPlaceholderArtwork(url)) {
        const img = new Image();
        img.decoding = 'async';
        img.src = url;
      }
    });
  }, [activeIndex, items]);

  // Keyboard navigation (ArrowLeft / ArrowRight) on desktop
  useEffect(() => {
    if (disableKeyboard) return undefined;
    const onKeyDown = (e: KeyboardEvent) => {
      const target = e.target as HTMLElement | null;
      if (
        target &&
        (target.tagName === 'INPUT' ||
          target.tagName === 'TEXTAREA' ||
          target.tagName === 'SELECT' ||
          target.getAttribute('role') === 'slider')
      ) {
        return;
      }
      if (e.key === 'ArrowRight' && activeIndex < items.length - 1) {
        e.preventDefault();
        onActiveIndexChange(activeIndex + 1);
      } else if (e.key === 'ArrowLeft' && activeIndex > 0) {
        e.preventDefault();
        onActiveIndexChange(activeIndex - 1);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [activeIndex, disableKeyboard, items.length, onActiveIndexChange]);

  useEffect(
    () => () => {
      if (settleTimerRef.current) window.clearTimeout(settleTimerRef.current);
    },
    []
  );

  const commitSettledSlide = useCallback(() => {
    if (dragRef.current.active || Date.now() < suppressSyncUntilRef.current) return;
    const idx = findClosestIndex();
    if (idx !== activeIndex) {
      onActiveIndexChange(idx);
    }
  }, [activeIndex, findClosestIndex, onActiveIndexChange]);

  const handleScroll = () => {
    if (dragRef.current.active) return;
    if (settleTimerRef.current) window.clearTimeout(settleTimerRef.current);
    settleTimerRef.current = window.setTimeout(commitSettledSlide, 105);
  };

  const handlePointerDown = (e: PointerEvent<HTMLDivElement>) => {
    if (e.pointerType !== 'mouse' || e.button !== 0) return;
    const track = trackRef.current;
    if (!track) return;
    dragRef.current = {
      active: true,
      pointerId: e.pointerId,
      startX: e.clientX,
      startScrollLeft: track.scrollLeft,
      moved: false,
    };
    setIsDragging(true);
  };

  const handlePointerMove = (e: PointerEvent<HTMLDivElement>) => {
    const drag = dragRef.current;
    const track = trackRef.current;
    if (!drag.active || drag.pointerId !== e.pointerId || !track) return;
    const dx = e.clientX - drag.startX;
    if (Math.abs(dx) > 6) {
      drag.moved = true;
    }
    if (drag.moved) {
      track.scrollLeft = drag.startScrollLeft - dx;
    }
  };

  const handlePointerEnd = (e: PointerEvent<HTMLDivElement>) => {
    const drag = dragRef.current;
    if (!drag.active || drag.pointerId !== e.pointerId) return;
    const hadMoved = drag.moved;
    dragRef.current.active = false;
    setIsDragging(false);
    if (!hadMoved) return;
    lastDragEndAtRef.current = Date.now();
    const targetIdx = findClosestIndex();
    scrollToSlide(targetIdx, 'smooth');
    if (targetIdx !== activeIndex) {
      onActiveIndexChange(targetIdx);
    }
  };

  return (
    <div className="foryou-carousel-stage">
      {activeIndex > 0 && (
        <button
          type="button"
          className="touch-target foryou-carousel-arrow left"
          onClick={() => onActiveIndexChange(activeIndex - 1)}
          aria-label="Episódio anterior"
          data-testid="foryou_prev_slide_btn"
        >
          <ChevronLeft size={22} />
        </button>
      )}

      <div
        ref={trackRef}
        className={`foryou-carousel-track${isDragging ? ' dragging' : ''}`}
        onScroll={handleScroll}
        onPointerDown={handlePointerDown}
        onPointerMove={handlePointerMove}
        onPointerUp={handlePointerEnd}
        onPointerCancel={handlePointerEnd}
        role="region"
        aria-roledescription="carrossel"
        aria-label="Capas dos episódios recomendados"
        data-testid="foryou_artwork_carousel"
      >
        {items.map((rec, idx) => {
          const ep = rec.episode;
          const isCenter = idx === activeIndex;
          const isAdjacent = Math.abs(idx - activeIndex) <= 1;
          return (
            <div
              key={ep.id}
              ref={(el) => {
                slideRefs.current[idx] = el;
              }}
              className={`foryou-artwork-slide${isCenter ? ' active' : ''}`}
              data-episode-id={ep.id}
              data-testid={`foryou_slide_${ep.id}`}
            >
              <button
                type="button"
                className="foryou-artwork-card-btn"
                onClick={() => {
                  if (Date.now() - lastDragEndAtRef.current < 180) return;
                  if (isCenter) {
                    onCenterArtworkTap(rec);
                  } else {
                    onActiveIndexChange(idx);
                  }
                }}
                aria-label={
                  isCenter
                    ? `Reproduzir ou pausar ${ep.title}`
                    : `Selecionar episódio ${ep.title}`
                }
              >
                <div className="foryou-artwork-frame" draggable={false}>
                  <PodcastArtwork
                    src={ep.creatorAvatar}
                    alt={ep.title}
                    title={ep.creatorName}
                    author={ep.creatorName}
                    feedUrl={ep.feedUrl}
                    loading={isAdjacent ? 'eager' : 'lazy'}
                    className="foryou-artwork-img"
                  />
                </div>
              </button>
            </div>
          );
        })}
      </div>

      {activeIndex < items.length - 1 && (
        <button
          type="button"
          className="touch-target foryou-carousel-arrow right"
          onClick={() => onActiveIndexChange(activeIndex + 1)}
          aria-label="Próximo episódio"
          data-testid="foryou_next_slide_btn"
        >
          <ChevronRight size={22} />
        </button>
      )}
    </div>
  );
}
