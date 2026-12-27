import { useMemo, useState } from 'react';
import { ArrowLeft, Check, Play, RefreshCw } from 'lucide-react';
import { LYDRA_CATEGORIES } from '../data/curatedData';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import { fetchAndParseRss } from '../services/rssAndProxy';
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
    setCategoryOverride,
    getEffectiveCategory,
    toggleChannelInCollection,
    mergeEpisodes,
    showToast,
  } = useAppState();
  const { playEpisode } = useAudioEngine();

  const [query, setQuery] = useState('');
  const [sort, setSort] = useState<'newest' | 'oldest'>('newest');
  const [tab, setTab] = useState<'episodes' | 'about'>('episodes');
  const [refreshing, setRefreshing] = useState(false);

  const isSubscribed = state.subscribedChannels.some((c) => c.id === channel.id || c.feedUrl === channel.feedUrl);
  const episodes = useMemo(() => {
    const base = state.episodes.filter(
      (ep) => ep.channelId === channel.id || ep.feedUrl === channel.feedUrl
    );
    const filtered = query.trim()
      ? base.filter((ep) => ep.title.toLowerCase().includes(query.trim().toLowerCase()))
      : base;
    return sort === 'newest' ? filtered : filtered.slice().reverse();
  }, [channel.feedUrl, channel.id, query, sort, state.episodes]);

  const handleRefresh = async () => {
    setRefreshing(true);
    try {
      const parsed = await fetchAndParseRss(channel.feedUrl, {
        country: channel.country,
        category: channel.category,
      });
      mergeEpisodes(parsed.episodes);
      showToast(`${parsed.episodes.length} episódio(s) sincronizado(s) do RSS.`);
    } catch {
      showToast('Não foi possível atualizar o feed RSS.');
    } finally {
      setRefreshing(false);
    }
  };

  return (
    <div>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 12 }}>
        <button type="button" className="icon-btn-uniform" onClick={onBack} aria-label="Voltar">
          <ArrowLeft size={20} />
        </button>
        <button type="button" className="btn-secondary" disabled={refreshing} onClick={handleRefresh}>
          <RefreshCw size={16} /> {refreshing ? 'A atualizar...' : 'Atualizar RSS'}
        </button>
      </div>

      <div className="card" style={{ display: 'flex', gap: 14, alignItems: 'center', marginBottom: 14 }}>
        <img
          src={channel.imageUrl || '/icon.svg'}
          alt={channel.title}
          style={{ width: 88, height: 88, borderRadius: 14, objectFit: 'cover', flexShrink: 0 }}
          onError={(e) => {
            e.currentTarget.src = '/icon.svg';
          }}
        />
        <div style={{ flex: 1, minWidth: 0 }}>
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
          Sobre & Opções
        </button>
      </div>

      {tab === 'episodes' ? (
        <div style={{ display: 'grid', gap: 10 }}>
          <div style={{ display: 'flex', gap: 8 }}>
            <input
              className="input-field"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Pesquisar episódios deste canal..."
            />
            <button
              type="button"
              className="btn-secondary"
              onClick={() => setSort((s) => (s === 'newest' ? 'oldest' : 'newest'))}
            >
              {sort === 'newest' ? 'Recentes' : 'Antigos'}
            </button>
          </div>
          {episodes.length === 0 ? (
            <div className="card" style={{ textAlign: 'center', padding: 24, color: 'var(--text-secondary)', fontSize: 13 }}>
              Clique em <strong>Atualizar RSS</strong> para carregar os episódios deste canal.
            </div>
          ) : (
            episodes.map((ep) => (
              <article
                key={ep.id}
                className="card card-interactive"
                style={{ display: 'flex', gap: 12, alignItems: 'center', cursor: 'pointer' }}
                onClick={() => onOpenEpisode(ep)}
              >
                <div style={{ flex: 1, minWidth: 0 }}>
                  <div style={{ fontSize: 14, fontWeight: 700 }} className="truncate-2">{ep.title}</div>
                  <div style={{ fontSize: 12, color: 'var(--text-secondary)', marginTop: 2 }}>
                    {ep.publishedAt ? `${ep.publishedAt.slice(0, 16)} · ` : ''}
                    {ep.fullDuration}
                  </div>
                </div>
                <button
                  type="button"
                  className="touch-target"
                  style={{ color: 'var(--primary)' }}
                  onClick={(e) => {
                    e.stopPropagation();
                    playEpisode(ep, state.episodeProgress[ep.id] ?? 0);
                  }}
                >
                  <Play size={18} />
                </button>
              </article>
            ))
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
