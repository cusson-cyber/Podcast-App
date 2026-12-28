import { useMemo, useState, type FormEvent } from 'react';
import {
  Check,
  Copy,
  KeyRound,
  ListPlus,
  Play,
  Send,
  Settings,
  Sparkles,
  Wand2,
  X,
} from 'lucide-react';
import { hasAnyByokKey } from '../services/byokVault';
import {
  askMagicMixAssistant,
  buildDynamicMagicMixCards,
  createMagicMixWithDiscovery,
  type MagicMixAssistantData,
  type MagicMixCreatedData,
} from '../services/filtersAiService';
import type { PodcastChannel, PodcastEpisode } from '../types/models';
import { PodcastArtwork } from './PodcastArtwork';

export function MagicMixAiHubModal({
  channels,
  episodes,
  queueIds,
  libraryHint,
  onSaveMix,
  onPlayMixEpisodes,
  onPlayEpisode,
  onToggleQueue,
  onOpenChannel,
  onOpenSettings,
  onShowToast,
  onClose,
}: {
  channels: PodcastChannel[];
  episodes: PodcastEpisode[];
  queueIds: Set<string>;
  libraryHint: string;
  onSaveMix: (title: string, subtitle: string, chosen: PodcastEpisode[]) => void;
  onPlayMixEpisodes: (chosen: PodcastEpisode[]) => void;
  onPlayEpisode: (ep: PodcastEpisode) => void;
  onToggleQueue: (ep: PodcastEpisode) => void;
  onOpenChannel: (ch: PodcastChannel) => void;
  onOpenSettings: () => void;
  onShowToast: (msg: string) => void;
  onClose: () => void;
}) {
  const hasKey = hasAnyByokKey();
  const [tab, setTab] = useState<'mix' | 'assistant'>('mix');
  const [prompt, setPrompt] = useState('');
  const [loadingMix, setLoadingMix] = useState(false);
  const [mixError, setMixError] = useState<string | null>(null);
  const [createdMix, setCreatedMix] = useState<MagicMixCreatedData | null>(null);

  const [assistantQuery, setAssistantQuery] = useState('');
  const [loadingAssistant, setLoadingAssistant] = useState(false);
  const [assistantError, setAssistantError] = useState<string | null>(null);
  const [assistantResult, setAssistantResult] = useState<MagicMixAssistantData | null>(null);
  const [assistantSaved, setAssistantSaved] = useState(false);

  const cards = useMemo(() => buildDynamicMagicMixCards(channels, episodes), [channels, episodes]);

  const runMix = async (targetPrompt: string) => {
    setLoadingMix(true);
    setMixError(null);
    try {
      const res = await createMagicMixWithDiscovery(targetPrompt, episodes);
      if (res.episodes.length === 0) {
        setMixError('Não encontrámos episódios para este tema. Tente outro termo.');
      } else {
        setCreatedMix(res);
        onSaveMix(
          res.mixTitle,
          res.usedAi ? 'Apple Podcasts + IA' : 'Apple Podcasts · Local',
          res.episodes
        );
      }
    } catch (err) {
      setMixError(err instanceof Error ? err.message : 'Erro ao criar Magic Mix.');
    } finally {
      setLoadingMix(false);
    }
  };

  const runAssistant = async (q: string) => {
    if (!q.trim()) return;
    setLoadingAssistant(true);
    setAssistantError(null);
    setAssistantSaved(false);
    try {
      const res = await askMagicMixAssistant(q, libraryHint, episodes);
      setAssistantResult(res);
    } catch (err) {
      setAssistantError(err instanceof Error ? err.message : 'Erro ao consultar assistente.');
    } finally {
      setLoadingAssistant(false);
    }
  };

  const renderShowsRow = (title: string, shows: PodcastChannel[]) => {
    if (shows.length === 0) return null;
    return (
      <div style={{ display: 'grid', gap: 6 }}>
        <div style={{ fontSize: 12, fontWeight: 700, color: 'var(--text-secondary)' }}>{title}</div>
        <div className="filters-cards-strip">
          {shows.map((show) => (
            <button
              key={show.id}
              type="button"
              className="filters-magic-show-card"
              onClick={() => {
                onClose();
                onOpenChannel(show);
              }}
            >
              <PodcastArtwork
                src={show.imageUrl}
                alt={show.title}
                title={show.title}
                feedUrl={show.feedUrl}
                style={{ width: 42, height: 42, borderRadius: 8, objectFit: 'cover', flexShrink: 0 }}
              />
              <div style={{ minWidth: 0, textAlign: 'left' }}>
                <div style={{ fontSize: 12, fontWeight: 700 }} className="truncate-1">{show.title}</div>
                <div style={{ fontSize: 10.5, color: 'var(--text-secondary)' }} className="truncate-1">
                  {show.category}
                </div>
              </div>
            </button>
          ))}
        </div>
      </div>
    );
  };

  const renderEpisodeSuggestion = (ep: PodcastEpisode) => {
    const isQueued = queueIds.has(ep.id);
    return (
      <div key={ep.id} className="filters-ep-card" style={{ padding: 8 }}>
        <PodcastArtwork
          src={ep.creatorAvatar}
          alt={ep.title}
          title={ep.creatorName}
          feedUrl={ep.feedUrl}
          style={{ width: 44, height: 44, borderRadius: 8, objectFit: 'cover', flexShrink: 0 }}
        />
        <div style={{ minWidth: 0, flex: 1 }}>
          <div style={{ fontSize: 13, fontWeight: 700 }} className="truncate-1">{ep.title}</div>
          <div style={{ fontSize: 11, color: 'var(--text-secondary)' }} className="truncate-1">
            {ep.creatorName} · {ep.fullDuration}
          </div>
        </div>
        <button
          type="button"
          className="touch-target"
          onClick={() => onToggleQueue(ep)}
          aria-label={isQueued ? 'Na fila' : 'Adicionar à fila'}
          style={{ color: isQueued ? 'var(--play)' : 'var(--text-secondary)' }}
        >
          {isQueued ? <Check size={17} /> : <ListPlus size={17} />}
        </button>
        <button
          type="button"
          className="touch-target"
          onClick={() => onPlayEpisode(ep)}
          aria-label={`Ouvir ${ep.title}`}
        >
          <span className="filters-play-circle" style={{ background: 'color-mix(in srgb, var(--primary) 15%, transparent)', color: 'var(--primary)' }}>
            <Play size={15} />
          </span>
        </button>
      </div>
    );
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div
        className="modal-sheet"
        style={{ maxWidth: 660, maxHeight: '88vh', overflowY: 'auto' }}
        role="dialog"
        aria-modal="true"
        aria-label="Magic Mix IA"
        onClick={(e) => e.stopPropagation()}
      >
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 12 }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
            <Wand2 size={20} color="var(--ai)" />
            <div>
              <h2 className="section-title" data-testid="magic_mix_fullscreen_title">Magic Mix</h2>
              <div style={{ fontSize: 11.5, color: hasKey ? 'var(--play)' : 'var(--text-secondary)' }}>
                {hasKey ? 'BYOK IA + Apple Podcasts' : 'Apple Podcasts · Local'}
              </div>
            </div>
          </div>
          <div style={{ display: 'flex', alignItems: 'center', gap: 4 }}>
            <button
              type="button"
              className="touch-target"
              onClick={() => {
                onClose();
                onOpenSettings();
              }}
              aria-label="Configurar IA"
              data-testid="magic_mix_ai_config_button"
            >
              <Settings size={18} color="var(--primary)" />
            </button>
            <button type="button" className="touch-target" onClick={onClose} aria-label="Fechar">
              <X size={19} />
            </button>
          </div>
        </div>

        {!hasKey && (
          <div className="filters-briefing-overlay" style={{ marginBottom: 12 }}>
            <div style={{ fontSize: 13.5, fontWeight: 700 }}>Quer usar IA gratuitamente?</div>
            <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
              Escolha uma sugestão abaixo ou ative a curadoria BYOK + Assistente IA com a sua chave local.
            </div>
            <button
              type="button"
              className="btn-secondary"
              onClick={() => {
                onClose();
                onOpenSettings();
              }}
              data-testid="magic_mix_setup_cta_button"
            >
              <KeyRound size={15} color="var(--ai)" /> Ativar IA com chave gratuita
            </button>
          </div>
        )}

        <div className="chip-row" style={{ marginBottom: 12 }}>
          <button
            type="button"
            className={`chip${tab === 'mix' ? ' selected' : ''}`}
            onClick={() => setTab('mix')}
            data-testid="magic_mix_tab_playlist"
          >
            Criar Mix (IA)
          </button>
          <button
            type="button"
            className={`chip${tab === 'assistant' ? ' selected' : ''}`}
            onClick={() => setTab('assistant')}
            data-testid="magic_mix_tab_assistant"
          >
            Assistente IA
          </button>
        </div>

        <div style={{ display: 'grid', gap: 12 }}>
          <div style={{ fontSize: 12, fontWeight: 700, color: 'var(--text-secondary)' }}>
            Para si · deslize para explorar
          </div>
          <div className="filters-cards-strip" data-testid="magic_mix_prompt_cards_row">
            {cards.map((card) => (
              <button
                key={card.id}
                type="button"
                className={`filters-magic-prompt-card${card.useAccentHighlight ? ' accent' : ''}`}
                disabled={loadingMix || loadingAssistant}
                onClick={() => {
                  if (tab === 'mix') {
                    setPrompt(card.prompt);
                    void runMix(card.prompt);
                  } else {
                    setAssistantQuery(card.assistantQuestion);
                    void runAssistant(card.assistantQuestion);
                  }
                }}
              >
                <span className="filters-magic-card-badge">{card.badge}</span>
                <div style={{ fontSize: 13, fontWeight: 700 }} className="truncate-1">{card.title}</div>
                <div style={{ fontSize: 11, color: 'var(--text-secondary)' }} className="truncate-1">{card.subtitle}</div>
              </button>
            ))}
          </div>

          {tab === 'mix' ? (
            <form
              onSubmit={(e: FormEvent) => {
                e.preventDefault();
                void runMix(prompt);
              }}
              style={{ display: 'grid', gap: 10 }}
            >
              <textarea
                className="input-field"
                rows={2}
                value={prompt}
                onChange={(e) => setPrompt(e.target.value)}
                placeholder="Ex: Aprender francês a cozinhar, Ciência..."
                data-testid="magic_mix_prompt_input"
              />
              {mixError && <div style={{ fontSize: 12, color: 'var(--live-red)' }}>{mixError}</div>}
              <button
                type="submit"
                className="btn-primary"
                style={{ background: 'var(--ai)' }}
                disabled={loadingMix}
                data-testid="magic_mix_generate_button"
              >
                <Sparkles size={15} />
                {loadingMix
                  ? 'A pesquisar Apple Podcasts...'
                  : hasKey
                    ? 'Gerar Magic Mix com IA'
                    : 'Gerar Magic Mix (Apple)'}
              </button>

              {createdMix && (
                <div className="card" style={{ display: 'grid', gap: 10 }} data-testid="magic_mix_created_summary_card">
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 10 }}>
                    <div style={{ minWidth: 0 }}>
                      <div style={{ fontSize: 15, fontWeight: 700 }} className="truncate-1">{createdMix.mixTitle}</div>
                      <div style={{ fontSize: 11.5, color: 'var(--play)' }}>
                        {createdMix.episodes.length} episódios · Apple Podcasts{createdMix.usedAi ? ' + IA' : ''}
                      </div>
                    </div>
                    <button
                      type="button"
                      className="btn-primary"
                      style={{ background: 'var(--play)' }}
                      onClick={() => {
                        onPlayMixEpisodes(createdMix.episodes);
                        onClose();
                      }}
                    >
                      <Play size={14} fill="currentColor" /> Ouvir Mix
                    </button>
                  </div>
                  {renderShowsRow('Programas sugeridos (Apple Podcasts)', createdMix.suggestedShows)}
                  <div style={{ display: 'grid', gap: 8 }}>
                    {createdMix.episodes.slice(0, 4).map(renderEpisodeSuggestion)}
                  </div>
                </div>
              )}
            </form>
          ) : (
            <div style={{ display: 'grid', gap: 10 }}>
              <form
                onSubmit={(e: FormEvent) => {
                  e.preventDefault();
                  void runAssistant(assistantQuery);
                }}
                style={{ display: 'flex', gap: 8 }}
              >
                <input
                  className="input-field"
                  value={assistantQuery}
                  onChange={(e) => setAssistantQuery(e.target.value)}
                  placeholder="Ex: cozinha em francês, IA, espaço..."
                  data-testid="magic_mix_assistant_input"
                />
                <button
                  type="submit"
                  className="btn-primary"
                  disabled={!assistantQuery.trim() || loadingAssistant}
                  aria-label="Enviar pergunta"
                  data-testid="magic_mix_assistant_send_button"
                >
                  <Send size={16} />
                </button>
              </form>

              {loadingAssistant && (
                <div className="card" style={{ fontSize: 13, color: 'var(--text-secondary)', textAlign: 'center' }}>
                  A pesquisar Apple Podcasts + IA...
                </div>
              )}
              {assistantError && <div style={{ fontSize: 12, color: 'var(--live-red)' }}>{assistantError}</div>}

              {assistantResult && (
                <div style={{ display: 'grid', gap: 10 }}>
                  <div className="card" style={{ display: 'grid', gap: 8 }}>
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                      <strong style={{ fontSize: 13 }}>Resposta do Assistente</strong>
                      <button
                        type="button"
                        className="quick-chip"
                        onClick={() => {
                          navigator.clipboard?.writeText(assistantResult.answer);
                          onShowToast('Resposta copiada!');
                        }}
                      >
                        <Copy size={13} /> Copiar
                      </button>
                    </div>
                    <div style={{ fontSize: 12.5, lineHeight: 1.5, whiteSpace: 'pre-wrap' }}>
                      {assistantResult.answer}
                    </div>
                  </div>

                  {assistantResult.suggestedEpisodes.length > 0 && (
                    <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                      <button
                        type="button"
                        className="btn-secondary"
                        style={{ flex: 1 }}
                        disabled={assistantSaved}
                        onClick={() => {
                          onSaveMix(
                            assistantResult.suggestedMixTitle,
                            'Assistente IA',
                            assistantResult.suggestedEpisodes
                          );
                          setAssistantSaved(true);
                        }}
                      >
                        <ListPlus size={15} color="var(--ai)" />
                        {assistantSaved ? 'Guardado como Magic Mix' : 'Guardar como Magic Mix'}
                      </button>
                      <button
                        type="button"
                        className="btn-primary"
                        style={{ flex: 1, background: 'var(--play)' }}
                        onClick={() => {
                          onPlayMixEpisodes(assistantResult.suggestedEpisodes);
                          onClose();
                        }}
                      >
                        <Play size={14} fill="currentColor" /> Reproduzir Playlist
                      </button>
                    </div>
                  )}

                  {renderShowsRow('Programas Apple recomendados', assistantResult.suggestedShows)}
                  <div style={{ display: 'grid', gap: 8 }}>
                    {assistantResult.suggestedEpisodes.slice(0, 6).map(renderEpisodeSuggestion)}
                  </div>
                </div>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
