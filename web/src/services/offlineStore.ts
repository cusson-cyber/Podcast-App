import type { EpisodeTranscript } from '../types/models';

const DB_NAME = 'lydra-offline-db';
const DB_VERSION = 1;
const STORE_AUDIO = 'audio_blobs';
const STORE_META = 'audio_meta';
const STORE_TRANSCRIPTS = 'transcripts';

export interface OfflineAudioMeta {
  episodeId: string;
  sizeBytes: number;
  mimeType: string;
  savedAtMs: number;
}

function openDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const req = indexedDB.open(DB_NAME, DB_VERSION);
    req.onupgradeneeded = () => {
      const db = req.result;
      if (!db.objectStoreNames.contains(STORE_AUDIO)) {
        db.createObjectStore(STORE_AUDIO);
      }
      if (!db.objectStoreNames.contains(STORE_META)) {
        db.createObjectStore(STORE_META, { keyPath: 'episodeId' });
      }
      if (!db.objectStoreNames.contains(STORE_TRANSCRIPTS)) {
        db.createObjectStore(STORE_TRANSCRIPTS, { keyPath: 'episodeId' });
      }
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error ?? new Error('IndexedDB indisponível.'));
  });
}

function runTx<T>(
  storeNames: string[],
  mode: IDBTransactionMode,
  executor: (tx: IDBTransaction) => IDBRequest<T> | void
): Promise<T> {
  return openDb().then(
    (db) =>
      new Promise<T>((resolve, reject) => {
        const tx = db.transaction(storeNames, mode);
        let reqResult: T;
        let hasRequest = false;
        tx.oncomplete = () => {
          db.close();
          if (hasRequest) resolve(reqResult);
          else resolve(undefined as T);
        };
        tx.onerror = () => {
          db.close();
          reject(tx.error ?? new Error('Erro de escrita no armazenamento offline.'));
        };
        tx.onabort = () => {
          db.close();
          reject(tx.error ?? new Error('Operação offline cancelada.'));
        };
        const req = executor(tx);
        if (req) {
          hasRequest = true;
          req.onsuccess = () => {
            reqResult = req.result;
          };
        }
      })
  );
}

export async function saveAudioBlob(episodeId: string, blob: Blob): Promise<OfflineAudioMeta> {
  const meta: OfflineAudioMeta = {
    episodeId,
    sizeBytes: blob.size,
    mimeType: blob.type || 'audio/mpeg',
    savedAtMs: Date.now(),
  };
  await runTx([STORE_AUDIO, STORE_META], 'readwrite', (tx) => {
    tx.objectStore(STORE_AUDIO).put(blob, episodeId);
    tx.objectStore(STORE_META).put(meta);
  });
  return meta;
}

export async function getAudioBlob(episodeId: string): Promise<Blob | null> {
  const blob = await runTx<Blob | undefined>([STORE_AUDIO], 'readonly', (tx) =>
    tx.objectStore(STORE_AUDIO).get(episodeId)
  );
  return blob ?? null;
}

export async function deleteAudioBlob(episodeId: string): Promise<void> {
  await runTx([STORE_AUDIO, STORE_META], 'readwrite', (tx) => {
    tx.objectStore(STORE_AUDIO).delete(episodeId);
    tx.objectStore(STORE_META).delete(episodeId);
  });
}

export async function listDownloadedMeta(): Promise<OfflineAudioMeta[]> {
  try {
    const items = await runTx<OfflineAudioMeta[]>([STORE_META], 'readonly', (tx) =>
      tx.objectStore(STORE_META).getAll()
    );
    return Array.isArray(items) ? items : [];
  } catch {
    return [];
  }
}

export async function saveCachedTranscript(transcript: EpisodeTranscript): Promise<void> {
  try {
    await runTx([STORE_TRANSCRIPTS], 'readwrite', (tx) => {
      tx.objectStore(STORE_TRANSCRIPTS).put(transcript);
    });
  } catch {
    // Ignore storage quota issues.
  }
}

export async function getCachedTranscript(episodeId: string): Promise<EpisodeTranscript | null> {
  try {
    const item = await runTx<EpisodeTranscript | undefined>([STORE_TRANSCRIPTS], 'readonly', (tx) =>
      tx.objectStore(STORE_TRANSCRIPTS).get(episodeId)
    );
    return item ?? null;
  } catch {
    return null;
  }
}

export async function getTotalOfflineBytes(): Promise<number> {
  const list = await listDownloadedMeta();
  return list.reduce((sum, item) => sum + (item.sizeBytes || 0), 0);
}

export function formatBytes(bytes: number): string {
  if (bytes <= 0) return '0 MB';
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(0)} KB`;
  if (bytes < 1024 * 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  return `${(bytes / (1024 * 1024 * 1024)).toFixed(2)} GB`;
}
