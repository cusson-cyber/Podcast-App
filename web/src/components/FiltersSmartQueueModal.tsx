import { useState } from 'react';
import { ListMusic, Sparkles, X } from 'lucide-react';
import {
  buildSmartQueuePlan,
  type SmartQueuePlanData,
} from '../services/filtersAiService';
import type { PodcastEpisode } from '../types/models';
import { PodcastArtwork } from './PodcastArtwork';

const QUICK_QUEUE_PRESETS = [
  '25 min de ciência em português',
  '20 min de notícias de hoje',
  '45 min de história e tecnologia',
  'Episódios curtos para viagem',
];

export function SmartQueueBuilderModal({
  episodes,
  completedIds,
  onApplyQueue,
  onClose,
}: {
  episodes: PodcastEpisode[];
  completedIds: Set<string>;
  onApplyQueue: (episodeIds: string[], replaceExisting: boolean) => void;
  onClose: () => void;
}) {
  const [prompt, setPrompt] = useState('');
  const [replaceExisting, setReplaceExisting] = useState(false);
  const [loading, setLoading] = useState(false);
  const [plan, setPlan] = useState<SmartQueuePlanData | null>(null);

  const handleGenerate = async (targetPrompt: string) => {
    const clean = targetPrompt.trim() || '30 min de destaques recentes';
    setLoading(true);
    try {
      const result = await buildSmartQueuePlan(clean, episodes, completedIds);
      setPlan(result);
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div
        className="modal-sheet"
        style={{ maxWidth: 620 }}
        role="dialog"
        aria-modal="true"
        aria-label="Construtor de Fila IA"
        onClick={(e) => e.stopPropagation()}
      >
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 10 }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
            <ListMusic size={20} color="var(--ai)" />
            <div>
              <h2 className="section-title">Construtor de Fila IA</h2>
              <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
                Descreve a duração, idioma ou tema pretendido
              </div>
            </div>
          </div>
          <button type="button" className="touch-target" onClick={onClose} aria-label="Fechar">
            <X size={19} />
          </button>
        </div>

        <div style={{ display: 'grid', gap: 10 }}>
          <div className="chip-row" style={{ overflowX: 'auto', flexWrap: 'nowrap', paddingBottom: 4 }}>
            {QUICK_QUEUE_PRESETS.map((preset) => (
              <button
                key={preset}
                type="button"
                className={`chip${prompt === preset ? ' selected' : ''}`}
                disabled={loading}
                onClick={() => {
                  setPrompt(preset);
                  void handleGenerate(preset);
                }}
              >
                {preset}
              </button>
            ))}
          </div>

          <textarea
            className="input-field"
            rows={2}
            value={prompt}
            onChange={(e) => setPrompt(e.target.value)}
            placeholder="Ex: 30 min de tecnologia em português..."
            data-testid="smart_queue_prompt_input"
          />

          <div className="chip-row">
            <button
              type="button"
              className={`chip${!replaceExisting ? ' selected' : ''}`}
              onClick={() => setReplaceExisting(false)}
            >
              Inserir a seguir
            </button>
            <button
              type="button"
              className={`chip${replaceExisting ? ' selected' : ''}`}
              onClick={() => setReplaceExisting(true)}
            >
              Substituir fila
            </button>
          </div>

          <button
            type="button"
            className="btn-primary"
            style={{ background: 'var(--ai)' }}
            disabled={loading}
            onClick={() => void handleGenerate(prompt)}
            data-testid="smart_queue_generate_button"
          >
            <Sparkles size={16} />
            {loading ? 'A montar fila inteligente...' : 'Gerar Sugestão de Fila'}
          </button>

          {plan && (
            <div className="card" style={{ display: 'grid', gap: 4 }}>
              <div style={{ fontSize: 13.5, fontWeight: 700 }}>{plan.title}</div>
              <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>{plan.reasoning}</div>
            </div>
          )}

          {plan && plan.episodes.length > 0 && (
            <div style={{ display: 'grid', gap: 6, maxHeight: 220, overflowY: 'auto' }}>
              {plan.episodes.map((ep) => (
                <div key={ep.id} className="filters-ep-card" style={{ padding: 9 }}>
                  <PodcastArtwork
                    src={ep.creatorAvatar}
                    alt={ep.title}
                    title={ep.creatorName}
                    feedUrl={ep.feedUrl}
                    style={{ width: 42, height: 42, borderRadius: 8, objectFit: 'cover', flexShrink: 0 }}
                  />
                  <div style={{ minWidth: 0, flex: 1 }}>
                    <div style={{ fontSize: 13, fontWeight: 700 }} className="truncate-1">{ep.title}</div>
                    <div style={{ fontSize: 11, color: 'var(--text-secondary)' }} className="truncate-1">
                      {ep.creatorName} · {ep.fullDuration}
                    </div>
                  </div>
                </div>
              ))}
            </div>
          )}

          {plan && plan.episodes.length > 0 && (
            <button
              type="button"
              className="btn-primary"
              style={{ background: 'var(--play)' }}
              onClick={() => {
                onApplyQueue(
                  plan.episodes.map((e) => e.id),
                  replaceExisting
                );
                onClose();
              }}
              data-testid="smart_queue_apply_button"
            >
              Aplicar {plan.episodes.length} episódio(s) à fila
            </button>
          )}
        </div>
      </div>
    </div>
  );
}
