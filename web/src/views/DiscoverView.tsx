import { useMemo, useState, type FormEvent } from 'react';
import {
  Check,
  ClipboardPaste,
  LayoutGrid,
  List,
  Play,
  Plus,
  Rss,
  Search,
  Sparkles,
  X,
} from 'lucide-react';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import { searchApplePodcasts } from '../services/itunesSearchService';
import { fetchAndParseRss, isSafeHttpUrl, type ParsedFeedResult } from '../services/rssAndProxy';
import type { PodcastChannel } from '../types/models';

const DISCOVER_CATEGORIES = [
  'Todos',
  'Tecnologia',
  'Notícias',
  'Negócios',
  'Cultura',
  'Ciência',
  'Saúde',
  'História',
  'Sociedade',
];

interface DiscoverViewProps {
  onOpenChannel: (channel: PodcastChannel) => void;
  onOpenAiHub: () => void;
}

export function DiscoverView({ onOpenChannel, onOpenAiHub }: DiscoverViewProps) {
  const { allChannels, state, toggleSubscribeChannel, importRssFeed, mergeEpisodes, showToast } =
    useAppState();
  const { playEpisode } = useAudioEngine();

  const [showSearchBar, setShowSearchBar] = useState(false);
  const [viewMode, setViewMode] = useState<'grid' | 'list'>('grid');
  const [query, setQuery] = useState('');
  const [country, setCountry] = useState('PT');
  const [selectedCat, setSelectedCat] = useState('Todos');
  const [loading, setLoading] = useState(false);
  const [previewingId, setPreviewingId] = useState<string | null>(null);
  const [results, setResults] = useState<PodcastChannel[]>([]);
  const [searched, setSearched] = useState(false);

  const [showRssModal, setShowRssModal] = useState(false);
  const [rssInput, setRssInput] = useState('');
  const [rssValidating, setRssValidating] = useState(false);
  const [rssError, setRssError] = useState('');
  const [rssPreview, setRssPreview] = useState<ParsedFeedResult | null>(null);

  const runSearch = async (term: string, cc = country) => {
    const q = term.trim();
    if (!q) return;
    setLoading(true);
    setSearched(true);
    try {
      const list = await searchApplePodcasts(q, cc, 24);
      setResults(list);
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Falha na pesquisa global.');
    } finally {
      setLoading(false);
    }
  };

  const handlePasteRssFromClipboard = async () => {
    try {
      const clip = (await navigator.clipboard.readText()).trim();
      if (!clip || !isSafeHttpUrl(clip)) {
        showToast('Nenhum URL RSS válido encontrado na área de transferência.');
        setShowRssModal(true);
        return;
      }
      setRssInput(clip);
      setShowRssModal(true);
      setRssValidating(true);
      setRssError('');
      const parsed = await fetchAndParseRss(clip, { forceRefresh: true });
      setRssPreview(parsed);
    } catch {
      showToast('Cole o URL RSS manualmente no campo.');
      setShowRssModal(true);
    } finally {
      setRssValidating(false);
    }
  };

  const handleCategoryClick = (cat: string) => {
    setSelectedCat(cat);
    if (cat === 'Todos') {
      setSearched(false);
      setResults([]);
    } else {
      setQuery(cat);
      runSearch(cat);
    }
  };

  const filteredCurated = useMemo(() => {
    if (selectedCat === 'Todos') return allChannels;
    return allChannels.filter((c) => c.category.toLowerCase().includes(selectedCat.toLowerCase()));
  }, [allChannels, selectedCat]);

  const handleSubscribe = async (ch: PodcastChannel) => {
    toggleSubscribeChannel(ch);
    try {
      await importRssFeed(ch.feedUrl, ch.country, ch.category);
    } catch {
      // Keep subscription even if RSS preview fails transiently.
    }
  };

  const handleInstantPreview = async (ch: PodcastChannel) => {
    const cachedEp = state.episodes.find(
      (ep) => ep.channelId === ch.id || ep.feedUrl === ch.feedUrl
    );
    if (cachedEp) {
      playEpisode(cachedEp, state.episodeProgress[cachedEp.id] ?? 0);
      return;
    }
    setPreviewingId(ch.id);
    try {
      const parsed = await fetchAndParseRss(ch.feedUrl, {
        country: ch.country,
        category: ch.category,
      });
      if (parsed.episodes.length === 0) {
        showToast('Este feed não tem episódios reproduzíveis.');
        return;
      }
      mergeEpisodes(parsed.episodes);
      playEpisode(parsed.episodes[0], 0);
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Pré-escuta indisponível.');
    } finally {
      setPreviewingId(null);
    }
  };

  const handleValidateRss = async (e: FormEvent) => {
    e.preventDefault();
    if (!rssInput.trim()) return;
    setRssValidating(true);
    setRssError('');
    setRssPreview(null);
    try {
      const parsed = await fetchAndParseRss(rssInput.trim(), { forceRefresh: true });
      setRssPreview(parsed);
    } catch (err) {
      setRssError(err instanceof Error ? err.message : 'Feed RSS inválido.');
    } finally {
      setRssValidating(false);
    }
  };

  const renderChannelItem = (ch: PodcastChannel) => {
    const sub = state.subscribedChannels.some((s) => s.feedUrl === ch.feedUrl || s.id === ch.id);
    const previewing = previewingId === ch.id;

    if (viewMode === 'list') {
      return (
        <article
          key={ch.id}
          className="radio-list-row"
          style={{ cursor: 'pointer' }}
          onClick={() => onOpenChannel(ch)}
        >
          <img
            src={ch.imageUrl || '/lydracast-icon.jpg'}
            alt={ch.title}
            className="radio-list-art"
            onError={(e) => {
              e.currentTarget.src = '/lydracast-icon.jpg';
            }}
          />
          <div style={{ flex: 1, minWidth: 0 }}>
            <div style={{ fontSize: 14, fontWeight: 700 }} className="truncate-1">{ch.title}</div>
            <div style={{ fontSize: 12, color: 'var(--text-secondary)' }} className="truncate-1">
              {ch.category} · {ch.country}
            </div>
          </div>
          <div style={{ display: 'flex', gap: 6 }} onClick={(e) => e.stopPropagation()}>
            <button type="button" className="touch-target" disabled={previewing} onClick={() => handleInstantPreview(ch)} aria-label={`Pré-ouvir ${ch.title}`}>
              <Play size={16} />
            </button>
            <button
              type="button"
              className={sub ? 'btn-secondary' : 'btn-primary'}
              style={{ minHeight: 38, fontSize: 12, padding: '0 10px' }}
              onClick={() => handleSubscribe(ch)}
            >
              {sub ? <><Check size={14} /> Seguir</> : <><Plus size={14} /> Seguir</>}
            </button>
          </div>
        </article>
      );
    }

    return (
      <article
        key={ch.id}
        className="radio-card card-interactive"
        style={{ cursor: 'pointer' }}
        onClick={() => onOpenChannel(ch)}
      >
        <img
          src={ch.imageUrl || '/lydracast-icon.jpg'}
          alt={ch.title}
          className="radio-card-art"
          onError={(e) => {
            e.currentTarget.src = '/lydracast-icon.jpg';
          }}
        />
        <div style={{ fontSize: 13, fontWeight: 700 }} className="truncate-1">{ch.title}</div>
        <div style={{ fontSize: 11, color: 'var(--text-secondary)' }} className="truncate-1">
          {ch.category} · {ch.country}
        </div>
        <div style={{ display: 'flex', gap: 6 }} onClick={(e) => e.stopPropagation()}>
          <button
            type="button"
            className="btn-secondary"
            style={{ minHeight: 40, padding: '0 10px' }}
            disabled={previewing}
            aria-label={`Pré-ouvir ${ch.title}`}
            onClick={() => handleInstantPreview(ch)}
          >
            <Play size={14} />
          </button>
          <button
            type="button"
            className={sub ? 'btn-secondary' : 'btn-primary'}
            style={{ flex: 1, minHeight: 40, fontSize: 12, padding: '0 10px' }}
            onClick={() => handleSubscribe(ch)}
          >
            {sub ? <><Check size={14} /> Seguir</> : <><Plus size={14} /> Seguir</>}
          </button>
        </div>
      </article>
    );
  };

  return (
    <div>
      {/* Android Minimal Discover TopBar */}
      <header className="page-header" style={{ marginBottom: 10 }}>
        <div>
          <h1 className="page-title" style={{ letterSpacing: '-0.03em' }}>Descobrir</h1>
          <p className="page-subtitle" style={{ fontSize: 12 }}>
            Apple Podcasts, catálogo curado e RSS
          </p>
        </div>
        <div style={{ display: 'flex', alignItems: 'center' }}>
          <button
            type="button"
            className={`android-icon-btn${showSearchBar ? ' active' : ''}`}
            onClick={() => setShowSearchBar((v) => !v)}
            aria-label="Alternar pesquisa"
            data-testid="discover_toggle_search_btn"
          >
            <span className="android-icon-btn-box circular">
              <Search size={18} />
            </span>
          </button>
          <button
            type="button"
            className="android-icon-btn"
            onClick={() => setShowRssModal(true)}
            aria-label="Adicionar link RSS"
            data-testid="discover_add_rss_btn"
          >
            <span className="android-icon-btn-box">
              <Rss size={18} />
            </span>
          </button>
          <button
            type="button"
            className="android-icon-btn"
            onClick={() => setViewMode((m) => (m === 'grid' ? 'list' : 'grid'))}
            aria-label="Alternar grelha e lista"
          >
            <span className="android-icon-btn-box">
              {viewMode === 'grid' ? <List size={18} /> : <LayoutGrid size={18} />}
            </span>
          </button>
          <button
            type="button"
            className="android-icon-btn"
            onClick={onOpenAiHub}
            aria-label="Hub de IA"
          >
            <span className="android-icon-btn-box">
              <Sparkles size={18} color="var(--ai)" />
            </span>
          </button>
        </div>
      </header>

      {/* Expandable Search & RSS Assist Bar */}
      {showSearchBar && (
        <div className="card" style={{ display: 'grid', gap: 10, marginBottom: 12 }}>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              runSearch(query);
            }}
            style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}
          >
            <input
              autoFocus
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
              <Search size={17} /> {loading ? '...' : 'Ir'}
            </button>
          </form>

          <div className="chip-row">
            <button type="button" className="quick-chip coral" onClick={handlePasteRssFromClipboard}>
              <ClipboardPaste size={14} color="var(--primary)" /> Colar link RSS
            </button>
            <button type="button" className="quick-chip" onClick={() => setShowRssModal(true)}>
              <Rss size={14} /> Inserir URL RSS
            </button>
          </div>
        </div>
      )}

      {/* Category Chips */}
      <div className="chip-row" style={{ marginBottom: 14 }}>
        {DISCOVER_CATEGORIES.map((cat) => (
          <button
            key={cat}
            type="button"
            className={`chip${selectedCat === cat ? ' selected' : ''}`}
            onClick={() => handleCategoryClick(cat)}
          >
            {cat}
          </button>
        ))}
      </div>

      {searched && (
        <>
          <div className="section-label">Resultados ({results.length})</div>
          {results.length === 0 && !loading ? (
            <div className="card" style={{ padding: 20, textAlign: 'center', color: 'var(--text-secondary)', fontSize: 13 }}>
              Nenhum podcast encontrado para &ldquo;{query}&rdquo;.
            </div>
          ) : (
            <div className={viewMode === 'grid' ? 'radio-grid' : 'radio-list'} style={{ marginBottom: 20 }}>
              {results.map(renderChannelItem)}
            </div>
          )}
        </>
      )}

      <div className="section-label">Catálogo curado ({filteredCurated.length})</div>
      <div className={viewMode === 'grid' ? 'radio-grid' : 'radio-list'}>
        {filteredCurated.map(renderChannelItem)}
      </div>

      {/* Manual RSS Add Modal */}
      {showRssModal && (
        <div className="modal-backdrop" onClick={() => setShowRssModal(false)}>
          <div className="modal-sheet" role="dialog" aria-modal="true" aria-label="Adicionar feed RSS" onClick={(e) => e.stopPropagation()}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 12 }}>
              <h2 className="section-title">Adicionar Feed RSS</h2>
              <button type="button" className="touch-target" onClick={() => setShowRssModal(false)} aria-label="Fechar">
                <X size={20} />
              </button>
            </div>
            <form onSubmit={handleValidateRss} style={{ display: 'grid', gap: 10 }}>
              <input
                className="input-field"
                type="url"
                value={rssInput}
                onChange={(e) => setRssInput(e.target.value)}
                placeholder="https://exemplo.com/feed.xml"
                required
              />
              <button type="submit" className="btn-primary" disabled={rssValidating}>
                {rssValidating ? 'A validar...' : 'Validar e pré-visualizar'}
              </button>
            </form>
            {rssError && <div style={{ marginTop: 10, fontSize: 12, color: 'var(--live-red)' }}>{rssError}</div>}
            {rssPreview && (
              <div className="card" style={{ marginTop: 14, display: 'grid', gap: 10 }}>
                <div style={{ display: 'flex', gap: 10, alignItems: 'center' }}>
                  <img
                    src={rssPreview.channel.imageUrl || '/lydracast-icon.jpg'}
                    alt={rssPreview.channel.title}
                    style={{ width: 52, height: 52, borderRadius: 10, objectFit: 'cover' }}
                  />
                  <div style={{ flex: 1, minWidth: 0 }}>
                    <div style={{ fontSize: 14, fontWeight: 800 }} className="truncate-1">{rssPreview.channel.title}</div>
                    <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
                      {rssPreview.episodes.length} episódio(s) encontrados
                    </div>
                  </div>
                </div>
                <div style={{ display: 'flex', gap: 8 }}>
                  {rssPreview.episodes[0] && (
                    <button type="button" className="btn-secondary" onClick={() => playEpisode(rssPreview.episodes[0], 0)}>
                      <Play size={15} /> Pré-ouvir
                    </button>
                  )}
                  <button
                    type="button"
                    className="btn-primary"
                    style={{ flex: 1 }}
                    onClick={() => {
                      mergeEpisodes(rssPreview.episodes);
                      toggleSubscribeChannel(rssPreview.channel);
                      setShowRssModal(false);
                      setRssInput('');
                      setRssPreview(null);
                    }}
                  >
                    <Plus size={16} /> Subscrever canal
                  </button>
                </div>
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
