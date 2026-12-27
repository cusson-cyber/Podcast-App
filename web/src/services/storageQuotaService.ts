import { formatBytes, listDownloadedMeta, type OfflineAudioMeta } from './offlineStore';

export interface BrowserStorageEstimate {
  usageBytes: number;
  quotaBytes: number;
  downloadsBytes: number;
  downloadsCount: number;
  items: OfflineAudioMeta[];
}

export async function inspectStorageEstimate(): Promise<BrowserStorageEstimate> {
  const items = await listDownloadedMeta();
  const downloadsBytes = items.reduce((sum, item) => sum + (item.sizeBytes || 0), 0);
  let usageBytes = downloadsBytes;
  let quotaBytes = 0;

  if (navigator.storage?.estimate) {
    try {
      const est = await navigator.storage.estimate();
      usageBytes = est.usage ?? downloadsBytes;
      quotaBytes = est.quota ?? 0;
    } catch {
      // Fallback to IndexedDB meta sum only.
    }
  }

  return {
    usageBytes,
    quotaBytes,
    downloadsBytes,
    downloadsCount: items.length,
    items: items.slice().sort((a, b) => b.savedAtMs - a.savedAtMs),
  };
}

export function formatStorageSummary(est: BrowserStorageEstimate): string {
  if (est.quotaBytes > 0) {
    return `${formatBytes(est.usageBytes)} de ${formatBytes(est.quotaBytes)} usados`;
  }
  return `${formatBytes(est.downloadsBytes)} guardados offline`;
}
