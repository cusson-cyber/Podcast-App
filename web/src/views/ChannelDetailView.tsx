import { useEffect, useMemo, useState } from 'react';
import { ArrowLeft, Check, CheckCircle2, ListPlus, Play, RefreshCw } from 'lucide-react';
import { LYDRA_CATEGORIES } from '../data/curatedData';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import { fetchAndParseRss, formatDurationMs } from '../services/rssAndProxy';
import type { PodcastChannel, PodcastEpisode } from '../types/models';

interface ChannelDetailViewProps {
  channel: PodcastChannel;
  onBack: () => void;
  onOpenEpisode: (ep: PodcastEpisode) => void;
}

export function ChannelDetailView({ channel, onBack, onOpenEpisode }: ChannelDetailViewProps) {
  const {
    state,
    toggleSubscribeChannel,
    toggleQueue,
    setCategoryOverride,
    getEffectiveCategory,
    toggleChannelInCollection,
    mergeEpisodes,
    showToast,
  } = useAppState();
  const { playEpisode } = useAudioEngine();

  const [query, setQuery] = useState('');
  const [sort, setSort] = useState<'newest' | 'oldest'>('newest');
  const [unplayedOnly, setUnplayedOnly] = useState(false);
  const [tab, setTab] = useState<'episodes' | 'about'>('episodes');
  const [refreshing, setRefreshing] = useState(false);
  const [feedError, setFeedError] = useState('');

  const isSubscribed = state.subscribedChannels.some(
    (c) => c.id === channel.id || c.feedUrl === channel.feedUrl
  );

  const channelEpisodes = useMemo(
    () =>
      state.episodes.filter(
        (ep) => ep.channelId === channel.id || ep.feedUrl === channel.feedUrl
      ),
    [channel.feedUrl, channel.id, state.episodes]
  );

  const episodes = useMemo(() => {
    let base = unplayedOnly
      ? channelEpisodes.filter((ep) => !state.completedEpisodeIds.includes(ep.id))
      : channelEpisodes;
    if (query.trim()) {
      const q = query.trim().toLowerCase();
      base = base.filter((ep) => ep.title.toLowerCase().includes(q));
    }
    return sort === 'newest' ? base : base.slice().reverse();
  }, [channelEpisodes, query, sort, state.completedEpisodeIds, unplayedOnly]);

  const loadFeed = async (forceRefresh = false) => {
    if (!channel.feedUrl) return;
    setRefreshing(true);
    setFeedError('');
    try {
      const parsed = await fetchAndParseRss(channel.feedUrl, {
        country: channel.country,
        category: channel.category,
        forceRefresh,
      });
      mergeEpisodes(parsed.episodes);
      if (forceRefresh) {
        showToast(`${parsed.episodes.length} episódio(s) sincronizado(s) do RSS.`);
      }
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Não foi possível atualizar o feed RSS.';
      setFeedError(msg);
      if (forceRefresh) showToast(msg);
    } finally {
      setRefreshing(false);
    }
  };

  // Auto-load cached/live RSS when opening a show with no episodes loaded yet.
  useEffect(() => {
    if (channelEpisodes.length === 0 && channel.feedUrl) {
      loadFeed(false).catch(() => undefined);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [channel.feedUrl]);

  return (
    <div>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 12 }}>
        <button type="button" className="android-icon-btn" onClick={onBack} aria-label="Voltar">
          <span className="android-icon-btn-box circular">
            <ArrowLeft size={19} />
          </span>
        </button>
        <button
          type="button"
          className="btn-secondary"
          disabled={refreshing}
          onClick={() => loadFeed(true)}
        >
          <RefreshCw size={16} /> {refreshing ? 'A carregar...' : 'Atualizar RSS'}
        </button>
      </div>

      <div className="card" style={{ display: 'flex', gap: 14, alignItems: 'center', marginBottom: 14, flexWrap: 'wrap' }}>
        <img
          src={channel.imageUrl || '/lydracast-icon.jpg'}
          alt={channel.title}
          style={{ width: 84, height: 84, borderRadius: 14, objectFit: 'cover', flexShrink: 0 }}
          onError={(e) => {
            e.currentTarget.src = '/lydracast-icon.jpg';
          }}
        />
        <div style={{ flex: 1, minWidth: 160 }}>
          <div style={{ fontSize: 11, fontWeight: 700, color: 'var(--primary)' }}>
            {getEffectiveCategory(channel.id, channel.category)} · {channel.country}
          </div>
          <h1 style={{ margin: '3px 0', fontSize: 20, fontWeight: 900 }}>{channel.title}</h1>
          <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>{channel.author}</div>
        </div>
        <button
          type="button"
          className={isSubscribed ? 'btn-secondary' : 'btn-primary'}
          onClick={() => toggleSubscribeChannel(channel)}
        >
          {isSubscribed ? <><Check size={16} /> Subscrito</> : 'Subscrever'}
        </button>
      </div>

      <div className="segmented">
        <button type="button" className={tab === 'episodes' ? 'active' : ''} onClick={() => setTab('episodes')}>
          Episódios ({episodes.length})
        </button>
        <button type="button" className={tab === 'about' ? 'active' : ''} onClick={() => setTab('about')}>
          Sobre &amp; Opções
        </button>
      </div>

      {tab === 'episodes' ? (
        <div style={{ display: 'grid', gap: 10 }}>
          <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
            <input
              className="input-field"
              style={{ flex: 1, minWidth: 170 }}
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Pesquisar episódios..."
            />
            <button
              type="button"
              className={`chip${unplayedOnly ? ' selected' : ''}`}
              onClick={() => setUnplayedOnly((v) => !v)}
            >
              Não ouvidos
            </button>
            <button
              type="button"
              className="btn-secondary"
              onClick={() => setSort((s) => (s === 'newest' ? 'oldest' : 'newest'))}
            >
              {sort === 'newest' ? 'Recentes' : 'Antigos'}
            </button>
          </div>

          {feedError && (
            <div className="card" style={{ borderColor: 'var(--live-red)', color: 'var(--live-red)', fontSize: 12 }}>
              {feedError}
            </div>
          )}

          {episodes.length === 0 ? (
            <div className="card" style={{ textAlign: 'center', padding: 24, color: 'var(--text-secondary)', fontSize: 13 }}>
              {refreshing
                ? 'A carregar episódios do feed RSS...'
                : 'Nenhum episódio disponível. Clique em Atualizar RSS para tentar novamente.'}
            </div>
          ) : (
            episodes.map((ep) => {
              const posMs = state.episodeProgress[ep.id] ?? 0;
              const completed = state.completedEpisodeIds.includes(ep.id);
              const inQueue = state.queue.includes(ep.id);
              const pct =
                ep.fullDurationMs > 0 ? Math.min(100, Math.round((posMs / ep.fullDurationMs) * 100)) : 0;

              return (
                <article
                  key={ep.id}
                  className="card card-interactive"
                  style={{ display: 'grid', gap: 8, cursor: 'pointer', opacity: completed ? 0.72 : 1 }}
                  onClick={() => onOpenEpisode(ep)}
                >
                  <div style={{ display: 'flex', gap: 10, alignItems: 'center' }}>
                    <div style={{ flex: 1, minWidth: 0 }}>
                      <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
                        {completed && <CheckCircle2 size={14} color="var(--success)" />}
                        <span style={{ fontSize: 14, fontWeight: 700 }} className="truncate-2">
                          {ep.title}
                        </span>
                      </div>
                      <div style={{ fontSize: 12, color: 'var(--text-secondary)', marginTop: 2 }} className="tabular">
                        {ep.publishedAt ? `${ep.publishedAt.slice(0, 16)} · ` : ''}
                        {posMs > 0 && !completed
                          ? `${formatDurationMs(posMs)} / ${ep.fullDuration}`
                          : ep.fullDuration}
                      </div>
                    </div>
                    <button
                      type="button"
                      className="touch-target"
                      aria-label={inQueue ? 'Remover da fila' : 'Adicionar à fila'}
                      style={{ color: inQueue ? 'var(--primary)' : 'var(--text-secondary)' }}
                      onClick={(e) => {
                        e.stopPropagation();
                        toggleQueue(ep.id);
                      }}
                    >
                      <ListPlus size={18} />
                    </button>
                    <button
                      type="button"
                      className="touch-target"
                      aria-label={`Ouvir ${ep.title}`}
                      style={{ color: 'var(--play)' }}
                      onClick={(e) => {
                        e.stopPropagation();
                        playEpisode(ep, posMs);
                      }}
                    >
                      <Play size={19} fill="currentColor" />
                    </button>
                  </div>
                  {pct > 0 && !completed && (
                    <div className="signal-bar" style={{ height: 3 }}>
                      <div
                        className="signal-bar-fill"
                        style={{ width: `${pct}%`, background: 'var(--play)' }}
                      />
                    </div>
                  )}
                </article>
              );
            })
          )}
        </div>
      ) : (
        <div className="card" style={{ display: 'grid', gap: 14 }}>
          <p style={{ margin: 0, fontSize: 14, lineHeight: 1.55, color: 'var(--text-secondary)' }}>
            {channel.description || 'Sem descrição adicional no feed.'}
          </p>
          <label style={{ display: 'grid', gap: 4, fontSize: 12, fontWeight: 700 }}>
            Categoria personalizada (Para Você)
            <select
              className="select-field"
              value={getEffectiveCategory(channel.id, channel.category)}
              onChange={(e) => setCategoryOverride(channel.id, e.target.value)}
            >
              {LYDRA_CATEGORIES.filter((c) => c !== 'Todos').map((cat) => (
                <option key={cat} value={cat}>{cat}</option>
              ))}
            </select>
          </label>
          {state.collectionFolders.length > 0 && (
            <div style={{ display: 'grid', gap: 6 }}>
              <div className="section-label" style={{ margin: 0 }}>Coleções</div>
              <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8 }}>
                {state.collectionFolders.map((cf) => {
                  const has = cf.feedUrls.includes(channel.feedUrl);
                  return (
                    <button
                      key={cf.id}
                      type="button"
                      className={`chip${has ? ' selected' : ''}`}
                      onClick={() => toggleChannelInCollection(cf.id, channel.feedUrl)}
                    >
                      {cf.name}
                    </button>
                  );
                })}
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
}
