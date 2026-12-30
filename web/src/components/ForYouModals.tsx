import { useState } from 'react';
import {
  ArrowDown,
  ArrowUp,
  Check,
  ExternalLink,
  GripVertical,
  History,
  ListMusic,
  Pause,
  Play,
  Sparkles,
  ThumbsUp,
  X,
} from 'lucide-react';
import { PodcastArtwork } from './PodcastArtwork';
import { MAX_HISTORY_ITEMS } from '../services/appStateHelpers';
import type { ForYouAiHook, ForYouRecommendation } from '../services/forYouEngine';
import { formatDurationMs } from '../services/rssAndProxy';
import type { PodcastEpisode } from '../types/models';

export function ForYouCategoryPickerModal({
  categories,
  selectedCategory,
  onSelectCategory,
  onReorderCategories,
  onClose,
}: {
  categories: string[];
  selectedCategory: string;
  onSelectCategory: (cat: string) => void;
  onReorderCategories: (ordered: string[]) => void;
  onClose: () => void;
}) {
  const [ordered, setOrdered] = useState<string[]>(categories);
  const [dragIdx, setDragIdx] = useState<number | null>(null);

  const moveItem = (from: number, to: number) => {
    if (from < 1 || to < 1 || from === to || to >= ordered.length) return;
    const next = [...ordered];
    const [moved] = next.splice(from, 1);
    next.splice(to, 0, moved);
    setOrdered(next);
    onReorderCategories(next);
  };

  return (
    <div
      className="modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-label="Selecionar e reordenar categorias"
      onClick={onClose}
    >
      <div
        className="modal-sheet"
        onClick={(e) => e.stopPropagation()}
        style={{ maxHeight: '85dvh', display: 'flex', flexDirection: 'column', gap: 10 }}
        data-testid="foryou_category_picker_modal"
      >
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
          <div>
            <h2 style={{ margin: 0, fontSize: 18, fontWeight: 900 }}>Categorias</h2>
            <p style={{ margin: '2px 0 0', fontSize: 12, color: 'var(--text-secondary)' }}>
              Toque para filtrar ou arraste / use as setas para reordenar.
            </p>
          </div>
          <button type="button" className="icon-btn-uniform" onClick={onClose} aria-label="Fechar categorias">
            <X size={20} />
          </button>
        </div>

        <div style={{ overflowY: 'auto', display: 'grid', gap: 8, paddingRight: 2 }}>
          {ordered.map((cat, idx) => {
            const isAll = cat.toLowerCase() === 'todos';
            const isSelected = cat.toLowerCase() === selectedCategory.toLowerCase();
            return (
              <div
                key={cat}
                draggable={!isAll}
                onDragStart={() => !isAll && setDragIdx(idx)}
                onDragOver={(e) => {
                  if (!isAll && dragIdx !== null && dragIdx !== idx) e.preventDefault();
                }}
                onDrop={() => {
                  if (!isAll && dragIdx !== null) moveItem(dragIdx, idx);
                  setDragIdx(null);
                }}
                onDragEnd={() => setDragIdx(null)}
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  gap: 6,
                  padding: '6px 10px',
                  borderRadius: 16,
                  border: `1px solid ${
                    dragIdx === idx
                      ? 'var(--primary)'
                      : isSelected
                        ? 'var(--primary)'
                        : 'var(--outline-hairline)'
                  }`,
                  background: isSelected
                    ? 'color-mix(in srgb, var(--primary) 14%, transparent)'
                    : 'var(--surface)',
                }}
              >
                <button
                  type="button"
                  style={{
                    flex: 1,
                    minHeight: 44,
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'space-between',
                    textAlign: 'left',
                    fontSize: 14,
                    fontWeight: isSelected ? 800 : 600,
                    color: isSelected ? 'var(--primary)' : 'var(--text-primary)',
                  }}
                  onClick={() => {
                    onSelectCategory(cat);
                    onClose();
                  }}
                  data-testid={`foryou_cat_opt_${cat}`}
                >
                  <span className="truncate-1">{isAll ? 'Todas as categorias' : cat}</span>
                  {isSelected && <Check size={17} />}
                </button>
                {!isAll && (
                  <div style={{ display: 'flex', alignItems: 'center', gap: 2 }}>
                    <button
                      type="button"
                      className="touch-target"
                      onClick={() => moveItem(idx, idx - 1)}
                      disabled={idx <= 1}
                      aria-label={`Mover ${cat} para cima`}
                      style={{ opacity: idx <= 1 ? 0.35 : 0.85 }}
                    >
                      <ArrowUp size={15} />
                    </button>
                    <button
                      type="button"
                      className="touch-target"
                      onClick={() => moveItem(idx, idx + 1)}
                      disabled={idx >= ordered.length - 1}
                      aria-label={`Mover ${cat} para baixo`}
                      style={{ opacity: idx >= ordered.length - 1 ? 0.35 : 0.85 }}
                    >
                      <ArrowDown size={15} />
                    </button>
                    <span aria-hidden="true" style={{ color: 'var(--text-secondary)', padding: '0 4px', cursor: 'grab' }}>
                      <GripVertical size={16} />
                    </span>
                  </div>
                )}
              </div>
            );
          })}
        </div>
      </div>
    </div>
  );
}

export function ForYouQueueHistoryModal({
  recommendations,
  activeEpisodeId,
  historyEpisodes,
  onSelectRecommendation,
  onPlayHistoryEpisode,
  onClose,
}: {
  recommendations: ForYouRecommendation[];
  activeEpisodeId: string | null;
  historyEpisodes: PodcastEpisode[];
  onSelectRecommendation: (index: number, rec: ForYouRecommendation) => void;
  onPlayHistoryEpisode: (ep: PodcastEpisode) => void;
  onClose: () => void;
}) {
  const [tab, setTab] = useState<'up_next' | 'previous'>('up_next');
  const cappedHistory = Array.from(
    new Map(historyEpisodes.map((ep) => [ep.id, ep])).values()
  ).slice(0, MAX_HISTORY_ITEMS);

  return (
    <div
      className="queue-panel-backdrop"
      role="dialog"
      aria-modal="true"
      aria-label="Lista de Reprodução Para Você"
      onClick={onClose}
    >
      <div
        className="queue-panel-sheet"
        onClick={(e) => e.stopPropagation()}
        data-testid="foryou_queue_history_modal"
      >
        <div className="queue-panel-handle" aria-hidden="true" />
        <div className="queue-panel-header">
          <h2 style={{ margin: 0, fontSize: 18, fontWeight: 900, display: 'flex', alignItems: 'center', gap: 8 }}>
            <ListMusic size={20} color="var(--primary)" /> Lista de Reprodução
          </h2>
          <button type="button" className="icon-btn-uniform" onClick={onClose} aria-label="Fechar lista de reprodução">
            <X size={20} />
          </button>
        </div>

        <div className="queue-panel-tabs" role="tablist" aria-label="Secções da lista de reprodução">
          <button
            type="button"
            role="tab"
            aria-selected={tab === 'up_next'}
            className={`chip queue-panel-tab${tab === 'up_next' ? ' selected' : ''}`}
            data-testid="foryou_queue_tab_up_next"
            onClick={() => setTab('up_next')}
          >
            <ListMusic size={15} /> A Seguir ({recommendations.length})
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={tab === 'previous'}
            className={`chip queue-panel-tab${tab === 'previous' ? ' selected' : ''}`}
            data-testid="foryou_queue_tab_previous"
            onClick={() => setTab('previous')}
          >
            <History size={15} /> Anterior ({cappedHistory.length})
          </button>
        </div>

        <div className="queue-panel-body">
          {tab === 'up_next' ? (
            recommendations.length === 0 ? (
              <p style={{ margin: '24px 0', textAlign: 'center', color: 'var(--text-secondary)', fontSize: 13 }}>
                A lista está vazia.
              </p>
            ) : (
              recommendations.map((rec, idx) => {
                const isActive = rec.episode.id === activeEpisodeId;
                return (
                  <button
                    key={rec.episode.id}
                    type="button"
                    onClick={() => {
                      onSelectRecommendation(idx, rec);
                      onClose();
                    }}
                    style={{
                      display: 'flex',
                      alignItems: 'center',
                      gap: 10,
                      padding: 10,
                      borderRadius: 12,
                      border: `1px solid ${isActive ? 'var(--primary)' : 'var(--outline-hairline)'}`,
                      background: isActive
                        ? 'color-mix(in srgb, var(--primary) 12%, transparent)'
                        : 'var(--surface)',
                      textAlign: 'left',
                    }}
                  >
                    <PodcastArtwork
                      src={rec.episode.creatorAvatar}
                      alt={rec.episode.title}
                      title={rec.episode.creatorName}
                      author={rec.episode.creatorName}
                      feedUrl={rec.episode.feedUrl}
                      style={{ width: 46, height: 46, borderRadius: 10, objectFit: 'cover', flexShrink: 0 }}
                    />
                    <div style={{ minWidth: 0, flex: 1 }}>
                      <div style={{ fontSize: 13, fontWeight: 800 }} className="truncate-1">
                        {rec.episode.title}
                      </div>
                      <div style={{ fontSize: 11.5, color: 'var(--text-secondary)' }} className="truncate-1">
                        {rec.episode.creatorName} · {rec.recommendationReason}
                      </div>
                    </div>
                    {isActive && <Play size={16} style={{ color: 'var(--primary)', flexShrink: 0 }} />}
                  </button>
                );
              })
            )
          ) : cappedHistory.length === 0 ? (
            <p style={{ margin: '24px 0', textAlign: 'center', color: 'var(--text-secondary)', fontSize: 13 }}>
              Ainda não existem episódios anteriores.
            </p>
          ) : (
            cappedHistory.map((ep) => (
              <button
                key={ep.id}
                type="button"
                onClick={() => {
                  onPlayHistoryEpisode(ep);
                  onClose();
                }}
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  gap: 10,
                  padding: 10,
                  borderRadius: 12,
                  border: '1px solid var(--outline-hairline)',
                  background: 'var(--surface)',
                  textAlign: 'left',
                }}
              >
                <PodcastArtwork
                  src={ep.creatorAvatar}
                  alt={ep.title}
                  title={ep.creatorName}
                  author={ep.creatorName}
                  feedUrl={ep.feedUrl}
                  style={{ width: 44, height: 44, borderRadius: 10, objectFit: 'cover', flexShrink: 0 }}
                />
                <div style={{ minWidth: 0, flex: 1 }}>
                  <div style={{ fontSize: 13, fontWeight: 800 }} className="truncate-1">
                    {ep.title}
                  </div>
                  <div style={{ fontSize: 11.5, color: 'var(--text-secondary)' }} className="truncate-1">
                    {ep.creatorName}
                  </div>
                </div>
                <Play size={16} style={{ color: 'var(--primary)', flexShrink: 0 }} />
              </button>
            ))
          )}
        </div>
      </div>
    </div>
  );
}

export function ForYouDescriptionHookModal({
  rec,
  hook,
  isLoadingHook,
  isPlaying,
  onJumpToKeyMoment,
  onMoreLikeThis,
  onTogglePlay,
  onOpenFullEpisode,
  onClose,
}: {
  rec: ForYouRecommendation;
  hook?: ForYouAiHook;
  isLoadingHook: boolean;
  isPlaying: boolean;
  onJumpToKeyMoment: (rec: ForYouRecommendation, ms: number) => void;
  onMoreLikeThis: (rec: ForYouRecommendation) => void;
  onTogglePlay: (rec: ForYouRecommendation) => void;
  onOpenFullEpisode: (ep: PodcastEpisode) => void;
  onClose: () => void;
}) {
  return (
    <div
      className="modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-label="Detalhes e Gancho IA"
      onClick={onClose}
    >
      <div
        className="modal-sheet"
        onClick={(e) => e.stopPropagation()}
        style={{ maxHeight: '86dvh', overflowY: 'auto', display: 'grid', gap: 12 }}
        data-testid="foryou_description_hook_modal"
      >
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: 10 }}>
          <div style={{ minWidth: 0 }}>
            <span className="chip" style={{ minHeight: 26, fontSize: 11, marginBottom: 6 }}>
              {rec.isExternalSource ? 'Fora do LydraCast' : rec.recommendationReason}
            </span>
            <h2 style={{ margin: 0, fontSize: 17, fontWeight: 900, lineHeight: 1.25 }}>
              {rec.episode.title}
            </h2>
            <p style={{ margin: '3px 0 0', fontSize: 12.5, color: 'var(--primary)', fontWeight: 700 }}>
              {rec.episode.creatorName} · {rec.episode.fullDuration}
            </p>
          </div>
          <button type="button" className="icon-btn-uniform" onClick={onClose} aria-label="Fechar">
            <X size={20} />
          </button>
        </div>

        <div
          style={{
            padding: 12,
            borderRadius: 14,
            border: '1px solid color-mix(in srgb, var(--ai) 38%, transparent)',
            background: 'color-mix(in srgb, var(--ai) 10%, transparent)',
            display: 'grid',
            gap: 8,
          }}
        >
          <div style={{ display: 'flex', alignItems: 'center', gap: 6, fontSize: 12, fontWeight: 800, color: 'var(--ai)' }}>
            <Sparkles size={15} /> Por que ouvir? {hook?.fromCloudAi ? '(IA)' : ''}
          </div>
          {isLoadingHook && !hook ? (
            <div style={{ fontSize: 12.5, color: 'var(--text-secondary)' }}>A analisar episódio...</div>
          ) : (
            <>
              <p style={{ margin: 0, fontSize: 13.5, lineHeight: 1.45, fontWeight: 600 }}>
                {hook?.hookLine || rec.episode.description}
              </p>
              {hook && hook.keyPoints.length > 0 && (
                <ul style={{ margin: 0, paddingLeft: 18, fontSize: 12, color: 'var(--text-secondary)', display: 'grid', gap: 3 }}>
                  {hook.keyPoints.map((pt, i) => (
                    <li key={i}>{pt}</li>
                  ))}
                </ul>
              )}
              <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8, marginTop: 4 }}>
                <button
                  type="button"
                  className="btn-primary"
                  style={{ minHeight: 40, padding: '0 14px', fontSize: 12.5 }}
                  onClick={() => {
                    onJumpToKeyMoment(rec, hook?.suggestedStartMs ?? rec.keyMomentMs);
                    onClose();
                  }}
                >
                  <Play size={14} /> Saltar para Momento-Chave ({formatDurationMs(hook?.suggestedStartMs ?? rec.keyMomentMs)})
                </button>
                <button
                  type="button"
                  className="btn-secondary"
                  style={{ minHeight: 40, padding: '0 12px', fontSize: 12.5 }}
                  onClick={() => {
                    onMoreLikeThis(rec);
                    onClose();
                  }}
                >
                  <ThumbsUp size={14} /> Mais como este
                </button>
              </div>
            </>
          )}
        </div>

        <p style={{ margin: 0, fontSize: 13, lineHeight: 1.55, color: 'var(--text-secondary)' }}>
          {rec.episode.description || 'Sem notas adicionais disponíveis.'}
        </p>

        <div style={{ display: 'flex', gap: 8 }}>
          <button type="button" className="btn-secondary" style={{ flex: 1 }} onClick={() => onTogglePlay(rec)}>
            {isPlaying ? <Pause size={15} /> : <Play size={15} />}
            <span>{isPlaying ? 'Pausar' : 'Reproduzir'}</span>
          </button>
          <button
            type="button"
            className="btn-primary"
            style={{ flex: 1 }}
            onClick={() => {
              onOpenFullEpisode(rec.episode);
              onClose();
            }}
          >
            <ExternalLink size={15} /> Ver episódio
          </button>
        </div>
      </div>
    </div>
  );
}
