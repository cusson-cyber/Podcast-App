import { useEffect, useRef, useState } from 'react';
import { Copy, Download, Share2, X } from 'lucide-react';
import { useAppState } from '../services/appState';
import { formatDurationMs } from '../services/rssAndProxy';
import type { PodcastEpisode } from '../types/models';

interface QuoteCardModalProps {
  episode: PodcastEpisode;
  timestampMs: number;
  initialExcerpt?: string;
  onClose: () => void;
}

function wrapLines(
  ctx: CanvasRenderingContext2D,
  text: string,
  maxWidth: number,
  maxLines: number
): string[] {
  const words = text.trim().split(/\s+/).filter(Boolean);
  const lines: string[] = [];
  let current = '';
  for (const word of words) {
    const test = current ? `${current} ${word}` : word;
    if (ctx.measureText(test).width > maxWidth && current) {
      lines.push(current);
      current = word;
      if (lines.length >= maxLines - 1) break;
    } else {
      current = test;
    }
  }
  if (current && lines.length < maxLines) lines.push(current);
  if (lines.length === maxLines && words.length > 0) {
    const last = lines[maxLines - 1];
    if (!last.endsWith('…')) lines[maxLines - 1] = `${last.slice(0, Math.max(1, last.length - 1))}…`;
  }
  return lines;
}

export function QuoteCardModal({
  episode,
  timestampMs,
  initialExcerpt,
  onClose,
}: QuoteCardModalProps) {
  const { showToast } = useAppState();
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const [excerpt, setExcerpt] = useState(
    initialExcerpt?.trim() || episode.description.slice(0, 180) || episode.title
  );
  const [styleTheme, setStyleTheme] = useState<'coral' | 'noir' | 'light'>('coral');

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    const w = 1080;
    const h = 1080;
    canvas.width = w;
    canvas.height = h;

    const bgGrad = ctx.createLinearGradient(0, 0, w, h);
    if (styleTheme === 'coral') {
      bgGrad.addColorStop(0, '#2a1216');
      bgGrad.addColorStop(0.55, '#151218');
      bgGrad.addColorStop(1, '#0f0f11');
    } else if (styleTheme === 'noir') {
      bgGrad.addColorStop(0, '#18181c');
      bgGrad.addColorStop(1, '#09090b');
    } else {
      bgGrad.addColorStop(0, '#fff5f5');
      bgGrad.addColorStop(1, '#f1f5f9');
    }
    ctx.fillStyle = bgGrad;
    ctx.fillRect(0, 0, w, h);

    const textPrimary = styleTheme === 'light' ? '#1a202c' : '#f5f5f7';
    const textSecondary = styleTheme === 'light' ? '#64748b' : '#a1a1aa';

    // Top branding & timestamp badge
    ctx.fillStyle = '#ff5a5f';
    ctx.font = '800 28px Roboto, system-ui, sans-serif';
    ctx.fillText('LYDRACAST', 76, 98);

    const badge = formatDurationMs(timestampMs);
    ctx.fillStyle = styleTheme === 'light' ? '#ffeaea' : 'rgba(255, 90, 95, 0.18)';
    ctx.beginPath();
    ctx.roundRect(w - 220, 62, 144, 52, 26);
    ctx.fill();
    ctx.fillStyle = '#ff5a5f';
    ctx.font = '800 26px Roboto, system-ui, sans-serif';
    ctx.textAlign = 'center';
    ctx.fillText(badge, w - 148, 97);
    ctx.textAlign = 'left';

    // Quote text
    ctx.fillStyle = '#ff5a5f';
    ctx.font = '900 96px Georgia, serif';
    ctx.fillText('“', 72, 260);

    ctx.fillStyle = textPrimary;
    ctx.font = '800 44px Roboto, system-ui, sans-serif';
    const quoteLines = wrapLines(ctx, excerpt || episode.title, w - 152, 6);
    quoteLines.forEach((line, idx) => {
      ctx.fillText(line, 76, 330 + idx * 62);
    });

    // Footer card
    ctx.fillStyle = styleTheme === 'light' ? '#ffffff' : '#1b1b1f';
    ctx.beginPath();
    ctx.roundRect(68, 790, w - 136, 214, 28);
    ctx.fill();

    ctx.fillStyle = textPrimary;
    ctx.font = '800 32px Roboto, system-ui, sans-serif';
    const titleLines = wrapLines(ctx, episode.title, w - 340, 2);
    titleLines.forEach((line, idx) => {
      ctx.fillText(line, 236, 864 + idx * 42);
    });

    ctx.fillStyle = textSecondary;
    ctx.font = '600 26px Roboto, system-ui, sans-serif';
    ctx.fillText(episode.creatorName.slice(0, 40), 236, 964);

    // Rounded artwork fallback square
    ctx.fillStyle = '#ff5a5f';
    ctx.beginPath();
    ctx.roundRect(96, 824, 118, 118, 22);
    ctx.fill();
    ctx.fillStyle = '#ffffff';
    ctx.font = '900 46px Roboto, system-ui, sans-serif';
    ctx.textAlign = 'center';
    ctx.fillText((episode.creatorName || 'L')[0].toUpperCase(), 155, 898);
    ctx.textAlign = 'left';

    if (episode.creatorAvatar) {
      const img = new Image();
      img.crossOrigin = 'anonymous';
      img.onload = () => {
        ctx.save();
        ctx.beginPath();
        ctx.roundRect(96, 824, 118, 118, 22);
        ctx.clip();
        ctx.drawImage(img, 96, 824, 118, 118);
        ctx.restore();
      };
      img.src = episode.creatorAvatar;
    }
  }, [episode, excerpt, styleTheme, timestampMs]);

  const handleDownload = () => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const link = document.createElement('a');
    link.download = `lydracast-quote-${Date.now()}.png`;
    link.href = canvas.toDataURL('image/png');
    link.click();
    showToast('Cartão de citação guardado em PNG.');
  };

  const handleShare = async () => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    try {
      const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, 'image/png'));
      if (blob && navigator.share) {
        const file = new File([blob], 'lydracast-quote.png', { type: 'image/png' });
        if (!navigator.canShare || navigator.canShare({ files: [file] })) {
          await navigator.share({ title: episode.title, text: `"${excerpt}" — ${episode.creatorName}`, files: [file] });
          return;
        }
      }
      await navigator.clipboard.writeText(`"${excerpt}" — ${episode.title} (${episode.creatorName})`);
      showToast('Citação copiada para a área de transferência.');
    } catch {
      // User cancelled.
    }
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal-sheet" role="dialog" aria-modal="true" aria-label="Cartão de citação" onClick={(e) => e.stopPropagation()}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 12 }}>
          <h2 className="section-title">Partilhar Cartão (Quote Card)</h2>
          <button type="button" className="touch-target" onClick={onClose} aria-label="Fechar">
            <X size={20} />
          </button>
        </div>

        <canvas
          ref={canvasRef}
          style={{ width: '100%', aspectRatio: '1', borderRadius: 16, border: '1px solid var(--outline-hairline)', marginBottom: 12 }}
        />

        <div className="chip-row" style={{ marginBottom: 10 }}>
          {(['coral', 'noir', 'light'] as const).map((t) => (
            <button
              key={t}
              type="button"
              className={`chip${styleTheme === t ? ' selected' : ''}`}
              onClick={() => setStyleTheme(t)}
            >
              {t === 'coral' ? 'Coral Lydra' : t === 'noir' ? 'Escuro Noir' : 'Claro'}
            </button>
          ))}
        </div>

        <textarea
          className="textarea-field"
          rows={3}
          value={excerpt}
          onChange={(e) => setExcerpt(e.target.value)}
          placeholder="Texto da citação..."
          style={{ marginBottom: 12 }}
        />

        <div style={{ display: 'flex', gap: 8 }}>
          <button type="button" className="btn-secondary" style={{ flex: 1 }} onClick={handleDownload}>
            <Download size={16} /> PNG
          </button>
          <button type="button" className="btn-secondary" onClick={() => {
            navigator.clipboard.writeText(`"${excerpt}" — ${episode.title}`).catch(() => undefined);
            showToast('Texto copiado.');
          }}>
            <Copy size={16} />
          </button>
          <button type="button" className="btn-primary" style={{ flex: 1 }} onClick={handleShare}>
            <Share2 size={16} /> Partilhar
          </button>
        </div>
      </div>
    </div>
  );
}
