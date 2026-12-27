import { useState, type FormEvent } from 'react';
import { Check, Plus, Search, Sparkles } from 'lucide-react';
import { useAppState } from '../services/appState';
import { searchApplePodcasts } from '../services/itunesSearchService';
import type { PodcastChannel } from '../types/models';

interface DiscoverViewProps {
  onOpenChannel: (channel: PodcastChannel) => void;
  onOpenAiHub: () => void;
}

export function DiscoverView({ onOpenChannel, onOpenAiHub }: DiscoverViewProps) {
  const { allChannels, state, toggleSubscribeChannel, importRssFeed, showToast } = useAppState();
  const [query, setQuery] = useState('');
  const [country, setCountry] = useState('PT');
  const [loading, setLoading] = useState(false);
  const [results, setResults] = useState<PodcastChannel[]>([]);
  const [searched, setSearched] = useState(false);

  const handleSearch = async (e: FormEvent) => {
    e.preventDefault();
    if (!query.trim()) return;
    setLoading(true);
    setSearched(true);
    try {
      const list = await searchApplePodcasts(query.trim(), country, 24);
      setResults(list);
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Falha na pesquisa global.');
    } finally {
      setLoading(false);
    }
  };

  const handleSubscribe = async (ch: PodcastChannel) => {
    toggleSubscribeChannel(ch);
    try {
      await importRssFeed(ch.feedUrl, ch.country, ch.category);
    } catch {
      // Keep subscription even if RSS preview fails transiently.
    }
  };

  return (
    <div>
      <header className="page-header">
        <div>
          <h1 className="page-title">Descobrir</h1>
          <p className="page-subtitle">Pesquisa global Apple Podcasts e catálogo curado</p>
        </div>
        <button type="button" className="btn-secondary" onClick={onOpenAiHub}>
          <Sparkles size={16} color="var(--ai)" /> Magic Mix (BYOK)
        </button>
      </header>

      <form onSubmit={handleSearch} className="card" style={{ display: 'flex', gap: 8, flexWrap: 'wrap', marginBottom: 16 }}>
        <input
          className="input-field"
          style={{ flex: 1, minWidth: 180 }}
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          placeholder="Pesquisar podcasts, temas ou emissores..."
          data-testid="discover_search_input"
        />
        <select
          className="select-field"
          style={{ width: 112 }}
          value={country}
          onChange={(e) => setCountry(e.target.value)}
          aria-label="País da pesquisa"
        >
          <option value="PT">Portugal</option>
          <option value="AO">Angola</option>
          <option value="BR">Brasil</option>
          <option value="US">Global</option>
        </select>
        <button type="submit" className="btn-primary" disabled={loading} data-testid="discover_search_btn">
          <Search size={18} /> {loading ? '...' : 'Pesquisar'}
        </button>
      </form>

      {searched && (
        <>
          <div className="section-label">Resultados ({results.length})</div>
          {results.length === 0 && !loading ? (
            <div className="card" style={{ padding: 20, textAlign: 'center', color: 'var(--text-secondary)', fontSize: 13 }}>
              Nenhum podcast encontrado para &ldquo;{query}&rdquo;.
            </div>
          ) : (
            <div className="radio-grid" style={{ marginBottom: 20 }}>
              {results.map((ch) => {
                const sub = state.subscribedChannels.some((s) => s.feedUrl === ch.feedUrl || s.id === ch.id);
                return (
                  <article key={ch.id} className="radio-card card-interactive" style={{ cursor: 'pointer' }} onClick={() => onOpenChannel(ch)}>
                    <img src={ch.imageUrl || '/icon.svg'} alt={ch.title} className="radio-card-art" onError={(e) => { e.currentTarget.src = '/icon.svg'; }} />
                    <div style={{ fontSize: 13, fontWeight: 700 }} className="truncate-1">{ch.title}</div>
                    <div style={{ fontSize: 11, color: 'var(--text-secondary)' }} className="truncate-1">{ch.author}</div>
                    <button
                      type="button"
                      className={sub ? 'btn-secondary' : 'btn-primary'}
                      style={{ minHeight: 40, fontSize: 12 }}
                      onClick={(e) => { e.stopPropagation(); handleSubscribe(ch); }}
                    >
                      {sub ? <><Check size={14} /> Subscrito</> : <><Plus size={14} /> Subscrever</>}
                    </button>
                  </article>
                );
              })}
            </div>
          )}
        </>
      )}

      <div className="section-label">Catálogo curado</div>
      <div className="radio-grid">
        {allChannels.map((ch) => {
          const sub = state.subscribedChannels.some((s) => s.id === ch.id || s.feedUrl === ch.feedUrl);
          return (
            <article key={ch.id} className="radio-card card-interactive" style={{ cursor: 'pointer' }} onClick={() => onOpenChannel(ch)}>
              <img src={ch.imageUrl || '/icon.svg'} alt={ch.title} className="radio-card-art" onError={(e) => { e.currentTarget.src = '/icon.svg'; }} />
              <div style={{ fontSize: 13, fontWeight: 700 }} className="truncate-1">{ch.title}</div>
              <div style={{ fontSize: 11, color: 'var(--text-secondary)' }} className="truncate-1">{ch.category} · {ch.country}</div>
              <button
                type="button"
                className={sub ? 'btn-secondary' : 'btn-primary'}
                style={{ minHeight: 40, fontSize: 12 }}
                onClick={(e) => { e.stopPropagation(); toggleSubscribeChannel(ch); }}
              >
                {sub ? <><Check size={14} /> Subscrito</> : <><Plus size={14} /> Subscrever</>}
              </button>
            </article>
          );
        })}
      </div>
    </div>
  );
}
