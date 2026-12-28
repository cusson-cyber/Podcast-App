import { useEffect, useState } from 'react';
import {
  Play,
  RefreshCw,
  Sparkles,
  Square,
  Volume2,
  Wand2,
  X,
} from 'lucide-react';
import type { DailyBriefingData } from '../services/filtersAiService';
import type { PodcastEpisode } from '../types/models';

export function FiltersDailyBriefingCard({
  briefing,
  briefingEpisodes,
  isLoading,
  onRefresh,
  onPlayBriefing,
  onOpenSmartQueue,
  onOpenMagicMix,
  onDismiss,
}: {
  briefing: DailyBriefingData | null;
  briefingEpisodes: PodcastEpisode[];
  isLoading: boolean;
  onRefresh: () => void;
  onPlayBriefing: () => void;
  onOpenSmartQueue: () => void;
  onOpenMagicMix: () => void;
  onDismiss: () => void;
}) {
  const [isSpeaking, setIsSpeaking] = useState(false);

  useEffect(() => {
    return () => {
      if ('speechSynthesis' in window) {
        window.speechSynthesis.cancel();
      }
    };
  }, []);

  const handleToggleSpeak = () => {
    if (!('speechSynthesis' in window)) return;
    if (isSpeaking) {
      window.speechSynthesis.cancel();
      setIsSpeaking(false);
      return;
    }
    const text = briefing ? `${briefing.headline}. ${briefing.summaryText}` : '';
    if (!text.trim()) return;
    window.speechSynthesis.cancel();
    const utter = new SpeechSynthesisUtterance(text);
    utter.lang = 'pt-PT';
    utter.onend = () => setIsSpeaking(false);
    utter.onerror = () => setIsSpeaking(false);
    setIsSpeaking(true);
    window.speechSynthesis.speak(utter);
  };

  return (
    <section
      className="filters-briefing-overlay"
      aria-label="Resumo da Manhã e Assistente IA"
      data-testid="daily_briefing_card"
    >
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8 }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: 8, minWidth: 0, flex: 1 }}>
          <Sparkles size={19} color="var(--ai)" />
          <div style={{ minWidth: 0 }}>
            <div style={{ fontSize: 15, fontWeight: 800 }} className="truncate-1">
              {briefing?.headline || 'Resumo da Manhã'}
            </div>
            <div style={{ fontSize: 11, color: 'var(--text-secondary)' }}>
              {briefingEpisodes.length > 0
                ? `${briefingEpisodes.length} episódios selecionados`
                : 'Briefing diário inteligente'}
            </div>
          </div>
        </div>
        <div style={{ display: 'flex', alignItems: 'center' }}>
          <button
            type="button"
            className="touch-target"
            disabled={isLoading}
            onClick={onRefresh}
            aria-label="Atualizar resumo diário"
            data-testid="daily_briefing_refresh_button"
            style={{ color: 'var(--primary)' }}
          >
            <RefreshCw size={17} className={isLoading ? 'spin-slow' : undefined} />
          </button>
          <button
            type="button"
            className="touch-target"
            onClick={() => {
              if ('speechSynthesis' in window) window.speechSynthesis.cancel();
              setIsSpeaking(false);
              onDismiss();
            }}
            aria-label="Fechar painel IA"
            data-testid="daily_briefing_close_button"
          >
            <X size={18} />
          </button>
        </div>
      </div>

      {isLoading ? (
        <div style={{ fontSize: 12.5, color: 'var(--text-secondary)', padding: '6px 0' }}>
          A preparar o teu resumo da manhã...
        </div>
      ) : briefing ? (
        <div
          className="card"
          style={{ fontSize: 12.5, lineHeight: 1.5, whiteSpace: 'pre-wrap', maxHeight: 170, overflowY: 'auto' }}
        >
          {briefing.summaryText}
        </div>
      ) : (
        <p style={{ margin: 0, fontSize: 12.5, color: 'var(--text-secondary)', lineHeight: 1.45 }}>
          Gere um briefing rápido com os destaques dos teus podcasts recentes.
        </p>
      )}

      <div style={{ display: 'flex', gap: 8 }}>
        {briefing?.summaryText && 'speechSynthesis' in window && (
          <button
            type="button"
            className="btn-secondary"
            style={{ flex: 1 }}
            onClick={handleToggleSpeak}
            data-testid="daily_briefing_tts_button"
          >
            {isSpeaking ? <Square size={14} color="var(--live-red)" /> : <Volume2 size={15} color="var(--primary)" />}
            {isSpeaking ? 'Parar Voz' : 'Ouvir Voz'}
          </button>
        )}
        {briefingEpisodes.length > 0 ? (
          <button
            type="button"
            className="btn-primary"
            style={{ flex: 1, background: 'var(--play)' }}
            onClick={onPlayBriefing}
            data-testid="daily_briefing_play_button"
          >
            <Play size={15} fill="currentColor" /> Reproduzir
          </button>
        ) : (
          <button
            type="button"
            className="btn-secondary"
            style={{ flex: 1 }}
            onClick={onOpenSmartQueue}
            data-testid="daily_briefing_smart_queue_button"
          >
            <Sparkles size={15} color="var(--ai)" /> Montar Fila IA
          </button>
        )}
      </div>

      {briefingEpisodes.length > 0 && (
        <button
          type="button"
          className="quick-chip"
          style={{ justifyContent: 'center', color: 'var(--ai)', fontWeight: 700 }}
          onClick={onOpenSmartQueue}
          data-testid="open_smart_queue_builder_btn"
        >
          <Sparkles size={15} /> Criar Fila por Tempo ou Tema (IA)
        </button>
      )}

      <button
        type="button"
        className="btn-secondary"
        style={{ width: '100%', borderColor: 'color-mix(in srgb, var(--ai) 45%, transparent)' }}
        onClick={onOpenMagicMix}
        data-testid="daily_briefing_open_magic_mix_button"
      >
        <Wand2 size={15} color="var(--ai)" /> Abrir Magic Mix
      </button>
    </section>
  );
}
