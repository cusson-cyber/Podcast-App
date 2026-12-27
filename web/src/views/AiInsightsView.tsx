import { useState, type FormEvent } from 'react';
import { KeyRound, Languages, Newspaper, Search, Sparkles } from 'lucide-react';
import { useAppState } from '../services/appState';
import {
  askEpisodeQuestion,
  generateDailyBriefing,
  semanticSearchEpisodes,
  translateText,
  type SemanticSearchResult,
} from '../services/byokAiClient';
import { getProviderMeta, hasAnyByokKey } from '../services/byokVault';
import type { PodcastEpisode } from '../types/models';

interface AiInsightsViewProps {
  onOpenEpisode: (episode: PodcastEpisode) => void;
  onOpenSettings: () => void;
}

export function AiInsightsView({ onOpenEpisode, onOpenSettings }: AiInsightsViewProps) {
  const { state, activeByokProvider, byokEntries } = useAppState();
  const [tool, setTool] = useState<'search' | 'qa' | 'translate' | 'briefing'>('search');
  const [query, setQuery] = useState('');
  const [selectedEpId, setSelectedEpId] = useState(state.episodes[0]?.id ?? '');
  const [targetLang, setTargetLang] = useState('Português');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [searchResults, setSearchResults] = useState<SemanticSearchResult[]>([]);
  const [answerText, setAnswerText] = useState('');

  const configured = hasAnyByokKey();
  const activeEntry = byokEntries[activeByokProvider];
  const providerMeta = getProviderMeta(activeByokProvider);

  const handleRun = async (e: FormEvent) => {
    e.preventDefault();
    if (tool !== 'briefing' && !query.trim()) return;
    setLoading(true);
    setError('');
    try {
      if (tool === 'search') {
        const res = await semanticSearchEpisodes(query.trim(), state.episodes);
        setSearchResults(res);
      } else if (tool === 'qa') {
        const ep = state.episodes.find((item) => item.id === selectedEpId) ?? state.episodes[0];
        if (!ep) throw new Error('Nenhum episódio disponível.');
        const ans = await askEpisodeQuestion(ep, ep.description, query.trim());
        setAnswerText(ans);
      } else if (tool === 'briefing') {
        const briefing = await generateDailyBriefing(state.episodes);
        setAnswerText(briefing);
      } else {
        const translated = await translateText(query.trim(), targetLang);
        setAnswerText(translated);
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Erro ao contactar o provedor de IA.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div>
      <header className="page-header">
        <div>
          <h1 className="page-title">IA Insights</h1>
          <p className="page-subtitle">
            <Sparkles size={14} color="var(--ai)" />
            <span>
              {configured
                ? `BYOK ativo: ${providerMeta.label} (${activeEntry.model})`
                : 'Sem chave local configurada (modo BYOK)'}
            </span>
          </p>
        </div>
        <button
          type="button"
          className="btn-secondary"
          onClick={onOpenSettings}
          data-testid="ai_open_byok_btn"
        >
          <KeyRound size={16} /> Chaves BYOK
        </button>
      </header>

      {!configured && (
        <div
          className="card"
          style={{ borderColor: 'var(--ai)', marginBottom: 16, display: 'grid', gap: 10 }}
        >
          <div style={{ fontWeight: 700, fontSize: 14 }}>
            Adicione a sua própria chave de IA (Gemini, OpenAI ou Groq)
          </div>
          <p style={{ margin: 0, fontSize: 13, color: 'var(--text-secondary)', lineHeight: 1.45 }}>
            A Lydra não inclui chaves de servidor nem armazena chaves na nuvem. A sua chave fica
            exclusivamente neste navegador e é enviada diretamente ao provedor escolhido.
          </p>
          <button type="button" className="btn-primary" onClick={onOpenSettings}>
            Configurar em Definições → Chaves de IA (BYOK)
          </button>
        </div>
      )}

      <div className="chip-row" style={{ marginBottom: 14 }}>
        <button
          type="button"
          className={`chip${tool === 'search' ? ' selected' : ''}`}
          onClick={() => {
            setTool('search');
            setError('');
          }}
        >
          <Search size={15} /> Pesquisa semântica
        </button>
        <button
          type="button"
          className={`chip${tool === 'qa' ? ' selected' : ''}`}
          onClick={() => {
            setTool('qa');
            setError('');
          }}
        >
          <Sparkles size={15} /> Perguntar ao episódio
        </button>
        <button
          type="button"
          className={`chip${tool === 'translate' ? ' selected' : ''}`}
          onClick={() => {
            setTool('translate');
            setError('');
          }}
        >
          <Languages size={15} /> Tradução
        </button>
        <button
          type="button"
          className={`chip${tool === 'briefing' ? ' selected' : ''}`}
          onClick={() => {
            setTool('briefing');
            setError('');
          }}
        >
          <Newspaper size={15} /> Briefing diário
        </button>
      </div>

      <form onSubmit={handleRun} className="card" style={{ display: 'grid', gap: 12, marginBottom: 16 }}>
        {tool === 'qa' && (
          <label style={{ display: 'grid', gap: 4, fontSize: 12, fontWeight: 600 }}>
            Episódio
            <select
              className="select-field"
              value={selectedEpId}
              onChange={(e) => setSelectedEpId(e.target.value)}
            >
              {state.episodes.map((ep) => (
                <option key={ep.id} value={ep.id}>
                  {ep.title} ({ep.creatorName})
                </option>
              ))}
            </select>
          </label>
        )}

        {tool === 'translate' && (
          <label style={{ display: 'grid', gap: 4, fontSize: 12, fontWeight: 600 }}>
            Idioma de destino
            <select
              className="select-field"
              value={targetLang}
              onChange={(e) => setTargetLang(e.target.value)}
            >
              <option value="Português">Português</option>
              <option value="Inglês">Inglês</option>
              <option value="Francês">Francês</option>
              <option value="Espanhol">Espanhol</option>
            </select>
          </label>
        )}

        {tool === 'briefing' ? (
          <p style={{ margin: 0, fontSize: 13, color: 'var(--text-secondary)', lineHeight: 1.45 }}>
            Gera um resumo executivo dos 5 episódios mais recentes do seu catálogo utilizando
            exclusivamente a sua chave local.
          </p>
        ) : (
          <textarea
            className="textarea-field"
            rows={tool === 'translate' ? 4 : 2}
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder={
              tool === 'search'
                ? 'Ex: Episódios sobre IA e privacidade ou energia em Angola...'
                : tool === 'qa'
                ? 'Faça uma pergunta sobre o episódio selecionado...'
                : 'Cole o texto ou notas a traduzir...'
            }
            data-testid="ai_query_input"
          />
        )}

        {error && (
          <div style={{ color: 'var(--live-red)', fontSize: 12, fontWeight: 600 }}>{error}</div>
        )}

        <button
          type="submit"
          className="btn-primary"
          disabled={loading || !configured}
          data-testid="ai_submit_btn"
        >
          {loading
            ? 'A processar...'
            : tool === 'briefing'
            ? 'Gerar briefing diário'
            : 'Executar com a minha chave'}
        </button>
      </form>

      {tool === 'search' && searchResults.length > 0 && (
        <div style={{ display: 'grid', gap: 10 }}>
          {searchResults.map((res) => {
            const ep = state.episodes.find((item) => item.id === res.episodeId);
            if (!ep) return null;
            return (
              <article
                key={res.episodeId}
                className="card card-interactive"
                style={{ cursor: 'pointer', display: 'grid', gap: 6 }}
                onClick={() => onOpenEpisode(ep)}
              >
                <div style={{ display: 'flex', justifyContent: 'space-between', gap: 8 }}>
                  <div style={{ fontWeight: 700, fontSize: 14 }}>{ep.title}</div>
                  <span style={{ fontSize: 12, fontWeight: 700, color: 'var(--ai)' }} className="tabular">
                    {Math.round(res.score * 100)}%
                  </span>
                </div>
                <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>{res.reason}</div>
              </article>
            );
          })}
        </div>
      )}

      {tool !== 'search' && answerText && (
        <div className="card" style={{ whiteSpace: 'pre-wrap', fontSize: 14, lineHeight: 1.55 }}>
          {answerText}
        </div>
      )}
    </div>
  );
}
