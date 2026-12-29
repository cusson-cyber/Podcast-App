import {
  Atom,
  Briefcase,
  Check,
  ChevronDown,
  Compass,
  Cpu,
  Globe,
  HeartPulse,
  Landmark,
  Layers,
  Leaf,
  Music,
  Newspaper,
  Palette,
  Play,
  Plus,
  Rss,
  Scale,
  X,
} from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { fetchAndParseRss, type ParsedFeedResult } from '../services/rssAndProxy';
import type { DiscoveryCategoryMode, PodcastChannel } from '../types/models';
import { PodcastArtwork } from './PodcastArtwork';

export function CategoryGlyph({ category }: { category: string }) {
  const c = category.toLowerCase();
  if (c === 'todos') return <Compass size={22} />;
  if (c.includes('tecnologia') || c.includes('inova')) return <Cpu size={22} />;
  if (c.includes('notícia') || c.includes('noticia')) return <Newspaper size={22} />;
  if (c.includes('negóc') || c.includes('econom')) return <Briefcase size={22} />;
  if (c.includes('saúd') || c.includes('saud') || c.includes('bem')) return <HeartPulse size={22} />;
  if (c.includes('ciênc') || c.includes('cienc')) return <Atom size={22} />;
  if (c.includes('geopol') || c.includes('mundo')) return <Globe size={22} />;
  if (c.includes('cultura') || c.includes('arte')) return <Palette size={22} />;
  if (c.includes('músic') || c.includes('music')) return <Music size={22} />;
  if (c.includes('direito') || c.includes('justi')) return <Scale size={22} />;
  if (c.includes('ambient') || c.includes('sustent')) return <Leaf size={22} />;
  if (c.includes('human') || c.includes('histór')) return <Landmark size={22} />;
  return <Layers size={22} />;
}

export function DiscoverCategoryStrip({
  categories,
  selectedCategory,
  categoryMode,
  multiSelectedCount,
  onSelect,
  onOpenTodosMenu,
}: {
  categories: string[];
  selectedCategory: string;
  categoryMode: DiscoveryCategoryMode;
  multiSelectedCount: number;
  onSelect: (category: string) => void;
  onOpenTodosMenu: (anchorEl: HTMLButtonElement | null) => void;
}) {
  const visible = (categories.length > 0 ? categories : ['Todos']).slice(0, 6);
  return (
    <div className="discover-cat-row" role="tablist" aria-label="Categorias">
      {visible.map((cat) => {
        const isTodos = cat.toLowerCase() === 'todos';
        const active = isTodos
          ? selectedCategory === 'Todos' || categoryMode === 'multi' || categoryMode === 'expanded'
          : selectedCategory === cat && categoryMode !== 'multi';
        const showMultiBadge = isTodos && categoryMode === 'multi' && multiSelectedCount > 0;
        return (
          <button
            key={cat}
            type="button"
            className={`discover-cat-item${active ? ' active' : ''}`}
            onClick={(e) => {
              if (isTodos) {
                onOpenTodosMenu(e.currentTarget);
              } else {
                onSelect(cat);
              }
            }}
            aria-haspopup={isTodos ? 'dialog' : undefined}
            data-testid={isTodos ? 'discover_cat_Todos' : `discover_cat_${cat}`}
          >
            <span className="discover-cat-circle-wrap">
              <span className="discover-cat-circle">
                <CategoryGlyph category={cat} />
              </span>
              {isTodos && (
                showMultiBadge ? (
                  <span className="discover-cat-badge">{multiSelectedCount}</span>
                ) : (
                  <span className="discover-cat-caret" aria-hidden="true">
                    <ChevronDown size={11} strokeWidth={2.5} />
                  </span>
                )
              )}
            </span>
            <span className="discover-cat-label truncate-2">
              {isTodos && showMultiBadge ? `Todos (${multiSelectedCount})` : cat}
            </span>
          </button>
        );
      })}
    </div>
  );
}

export function CuratedPodcastCard({
  channel,
  isSubscribed,
  fillWidth = false,
  onOpen,
  onToggleSubscribe,
}: {
  channel: PodcastChannel;
  isSubscribed: boolean;
  fillWidth?: boolean;
  onOpen: (channel: PodcastChannel) => void;
  onToggleSubscribe: (channel: PodcastChannel) => void;
}) {
  return (
    <article
      className="discover-h-card"
      style={fillWidth ? { width: '100%' } : undefined}
      onClick={() => onOpen(channel)}
      data-testid={`discover_card_${channel.id}`}
    >
      <div className="discover-art-box">
        <PodcastArtwork
          src={channel.imageUrl}
          alt={channel.title}
          title={channel.title}
          author={channel.author}
          feedUrl={channel.feedUrl}
          className="discover-art-img"
          loading="lazy"
        />
        <button
          type="button"
          className="discover-sub-hit"
          aria-label={isSubscribed ? `Remover subscrição de ${channel.title}` : `Subscrever ${channel.title}`}
          onClick={(e) => {
            e.stopPropagation();
            onToggleSubscribe(channel);
          }}
        >
          <span className={`discover-sub-circle${isSubscribed ? ' subscribed' : ''}`}>
            {isSubscribed ? <Check size={16} /> : <Plus size={16} />}
          </span>
        </button>
      </div>
      <div style={{ fontSize: 13, fontWeight: 700, lineHeight: 1.25 }} className="truncate-2">
        {channel.title}
      </div>
      <div style={{ fontSize: 11, color: 'var(--text-secondary)' }} className="truncate-1">
        {channel.category}
      </div>
    </article>
  );
}

export function DiscoverListRow({
  channel,
  isSubscribed,
  previewing,
  onOpen,
  onPreview,
  onToggleSubscribe,
}: {
  channel: PodcastChannel;
  isSubscribed: boolean;
  previewing: boolean;
  onOpen: (channel: PodcastChannel) => void;
  onPreview: (channel: PodcastChannel) => void;
  onToggleSubscribe: (channel: PodcastChannel) => void;
}) {
  return (
    <article
      className="radio-list-row"
      style={{ flex: 1, minWidth: 0, cursor: 'pointer' }}
      onClick={() => onOpen(channel)}
    >
      <PodcastArtwork
        src={channel.imageUrl}
        alt={channel.title}
        title={channel.title}
        author={channel.author}
        feedUrl={channel.feedUrl}
        className="radio-list-art"
        loading="lazy"
      />
      <div style={{ flex: 1, minWidth: 0 }}>
        <div style={{ fontSize: 14, fontWeight: 700 }} className="truncate-1">
          {channel.title}
        </div>
        <div style={{ fontSize: 12, color: 'var(--text-secondary)' }} className="truncate-1">
          {channel.category}
          {channel.author ? ` · ${channel.author}` : ''}
        </div>
      </div>
      <div style={{ display: 'flex', alignItems: 'center', gap: 4 }} onClick={(e) => e.stopPropagation()}>
        <button
          type="button"
          className="touch-target"
          disabled={previewing}
          onClick={() => onPreview(channel)}
          aria-label={`Pré-ouvir ${channel.title}`}
        >
          <Play size={16} />
        </button>
        <button
          type="button"
          className="touch-target"
          onClick={() => onToggleSubscribe(channel)}
          aria-label={isSubscribed ? `Remover subscrição de ${channel.title}` : `Subscrever ${channel.title}`}
        >
          <span className={`discover-sub-circle${isSubscribed ? ' subscribed' : ''}`}>
            {isSubscribed ? <Check size={16} /> : <Plus size={16} />}
          </span>
        </button>
      </div>
    </article>
  );
}

export function ManualRssModal({
  initialUrl = '',
  onSubscribe,
  onPlayPreview,
  onClose,
}: {
  initialUrl?: string;
  onSubscribe: (parsed: ParsedFeedResult) => void;
  onPlayPreview: (parsed: ParsedFeedResult) => void;
  onClose: () => void;
}) {
  const [rssInput, setRssInput] = useState(initialUrl);
  const [validating, setValidating] = useState(false);
  const [error, setError] = useState('');
  const [preview, setPreview] = useState<ParsedFeedResult | null>(null);

  const handleValidate = async (e: FormEvent) => {
    e.preventDefault();
    if (!rssInput.trim()) return;
    setValidating(true);
    setError('');
    setPreview(null);
    try {
      const parsed = await fetchAndParseRss(rssInput.trim(), { forceRefresh: true });
      setPreview(parsed);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Feed RSS inválido.');
    } finally {
      setValidating(false);
    }
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div
        className="modal-sheet"
        role="dialog"
        aria-modal="true"
        aria-label="Adicionar Feed RSS"
        onClick={(e) => e.stopPropagation()}
      >
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 12 }}>
          <h2 className="section-title" style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
            <Rss size={18} color="var(--primary)" /> Adicionar Feed RSS
          </h2>
          <button type="button" className="touch-target" onClick={onClose} aria-label="Fechar">
            <X size={20} />
          </button>
        </div>
        <form onSubmit={handleValidate} style={{ display: 'grid', gap: 10 }}>
          <input
            autoFocus
            className="input-field"
            type="url"
            value={rssInput}
            onChange={(e) => setRssInput(e.target.value)}
            placeholder="https://exemplo.com/feed.xml"
            required
          />
          <button type="submit" className="btn-primary" disabled={validating}>
            {validating ? 'A validar...' : 'Validar e pré-visualizar'}
          </button>
        </form>
        {error && <div style={{ marginTop: 10, fontSize: 12, color: 'var(--live-red)' }}>{error}</div>}
        {preview && (
          <div className="card" style={{ marginTop: 14, display: 'grid', gap: 10 }}>
            <div style={{ display: 'flex', gap: 10, alignItems: 'center' }}>
              <PodcastArtwork
                src={preview.channel.imageUrl}
                alt={preview.channel.title}
                title={preview.channel.title}
                author={preview.channel.author}
                feedUrl={preview.channel.feedUrl}
                style={{ width: 52, height: 52, borderRadius: 10, objectFit: 'cover' }}
              />
              <div style={{ flex: 1, minWidth: 0 }}>
                <div style={{ fontSize: 14, fontWeight: 800 }} className="truncate-1">
                  {preview.channel.title}
                </div>
                <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
                  {preview.episodes.length} episódio(s) encontrados
                </div>
              </div>
            </div>
            <div style={{ display: 'flex', gap: 8 }}>
              {preview.episodes[0] && (
                <button type="button" className="btn-secondary" onClick={() => onPlayPreview(preview)}>
                  <Play size={15} /> Pré-ouvir
                </button>
              )}
              <button
                type="button"
                className="btn-primary"
                style={{ flex: 1 }}
                onClick={() => onSubscribe(preview)}
              >
                <Plus size={16} /> Subscrever canal
              </button>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
