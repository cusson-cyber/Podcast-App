import { useEffect, useState } from 'react';
import { HardDrive, Trash2, X } from 'lucide-react';
import { useAppState } from '../services/appState';
import { formatBytes } from '../services/offlineStore';
import {
  formatStorageSummary,
  inspectStorageEstimate,
  type BrowserStorageEstimate,
} from '../services/storageQuotaService';

export function StorageManagerModal({ onClose }: { onClose: () => void }) {
  const { state, removeDownload, setStorageAutoRules, showToast } = useAppState();
  const [estimate, setEstimate] = useState<BrowserStorageEstimate | null>(null);

  const refresh = () => {
    inspectStorageEstimate().then(setEstimate);
  };

  useEffect(() => {
    refresh();
  }, []);

  const usedPct =
    estimate && estimate.quotaBytes > 0
      ? Math.min(100, (estimate.usageBytes / estimate.quotaBytes) * 100)
      : 0;

  const handleDeleteCompleted = async () => {
    if (!estimate) return;
    let count = 0;
    for (const item of estimate.items) {
      if (state.completedEpisodeIds.includes(item.episodeId)) {
        await removeDownload(item.episodeId);
        count += 1;
      }
    }
    showToast(count > 0 ? `${count} downloads concluídos removidos.` : 'Sem downloads concluídos.');
    refresh();
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal-sheet" role="dialog" aria-modal="true" aria-label="Gestor de Armazenamento" onClick={(e) => e.stopPropagation()}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 14 }}>
          <h2 className="section-title" style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
            <HardDrive size={18} color="var(--primary)" /> Armazenamento Offline
          </h2>
          <button type="button" className="touch-target" onClick={onClose} aria-label="Fechar">
            <X size={20} />
          </button>
        </div>

        <div className="card" style={{ display: 'grid', gap: 8, marginBottom: 14 }}>
          <div style={{ fontSize: 13, fontWeight: 700 }}>
            {estimate ? formatStorageSummary(estimate) : 'A calcular...'}
          </div>
          <div className="signal-bar">
            <div className="signal-bar-fill" style={{ width: `${usedPct}%`, background: 'var(--primary)' }} />
          </div>
          <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
            {estimate ? `${estimate.downloadsCount} episódio(s) descarregado(s) (${formatBytes(estimate.downloadsBytes)})` : ''}
          </div>
        </div>

        <div className="card" style={{ display: 'grid', gap: 10, marginBottom: 14 }}>
          <label style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', fontSize: 13, fontWeight: 600 }}>
            <span>Limpar automaticamente concluídos</span>
            <input
              type="checkbox"
              checked={state.storageAutoRules.autoDeleteCompleted}
              onChange={(e) =>
                setStorageAutoRules({
                  ...state.storageAutoRules,
                  autoDeleteCompleted: e.target.checked,
                })
              }
            />
          </label>
          <div style={{ display: 'grid', gap: 6 }}>
            <div style={{ fontSize: 12, fontWeight: 600, color: 'var(--text-secondary)' }}>
              Limite de downloads por canal
            </div>
            <div className="chip-row">
              {[
                { label: 'Sem limite', value: 0 },
                { label: 'Últimos 3', value: 3 },
                { label: 'Últimos 5', value: 5 },
                { label: 'Últimos 10', value: 10 },
              ].map((opt) => (
                <button
                  key={opt.value}
                  type="button"
                  className={`chip${(state.storageAutoRules.maxDownloadsPerChannel ?? 0) === opt.value ? ' selected' : ''}`}
                  onClick={() =>
                    setStorageAutoRules({
                      ...state.storageAutoRules,
                      maxDownloadsPerChannel: opt.value,
                    })
                  }
                >
                  {opt.label}
                </button>
              ))}
            </div>
          </div>
          <button type="button" className="btn-secondary" onClick={handleDeleteCompleted}>
            <Trash2 size={16} /> Remover concluídos agora
          </button>
        </div>

        <div style={{ display: 'grid', gap: 8, maxHeight: 220, overflowY: 'auto' }}>
          {estimate?.items.map((item) => {
            const ep = state.episodes.find((e) => e.id === item.episodeId);
            return (
              <div key={item.episodeId} className="card" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: 10 }}>
                <div style={{ minWidth: 0, flex: 1 }}>
                  <div style={{ fontSize: 13, fontWeight: 700 }} className="truncate-1">
                    {ep?.title || item.episodeId}
                  </div>
                  <div style={{ fontSize: 11, color: 'var(--text-secondary)' }}>{formatBytes(item.sizeBytes)}</div>
                </div>
                <button
                  type="button"
                  className="touch-target"
                  aria-label="Apagar download"
                  onClick={async () => {
                    await removeDownload(item.episodeId);
                    refresh();
                  }}
                >
                  <Trash2 size={16} />
                </button>
              </div>
            );
          })}
        </div>
      </div>
    </div>
  );
}
