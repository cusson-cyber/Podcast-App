import type { ByokProviderEntry, ByokProviderId } from '../types/models';

const STORAGE_KEY = 'lydra_byok_vault_v1';
const ENCRYPTED_STORAGE_KEY = 'lydra_byok_vault_enc_v2';
const ACTIVE_PROVIDER_KEY = 'lydra_byok_active_provider_v1';
const CRYPTO_DB = 'lydra_byok_crypto_db';
const CRYPTO_STORE = 'keys';
const CRYPTO_KEY_ID = 'aes_gcm_local';

export interface ByokProviderMeta {
  id: ByokProviderId;
  label: string;
  defaultModel: string;
  models: string[];
  supportsAudioTranscription: boolean;
  keyPrefixHint: string;
  docsUrl: string;
}

export const BYOK_PROVIDERS: ByokProviderMeta[] = [
  {
    id: 'gemini',
    label: 'Google Gemini',
    defaultModel: 'gemini-2.0-flash',
    models: ['gemini-2.0-flash', 'gemini-1.5-flash', 'gemini-1.5-pro'],
    supportsAudioTranscription: true,
    keyPrefixHint: 'AIza...',
    docsUrl: 'https://aistudio.google.com/apikey',
  },
  {
    id: 'openai',
    label: 'OpenAI',
    defaultModel: 'gpt-4o-mini',
    models: ['gpt-4o-mini', 'gpt-4o', 'gpt-4.1-mini'],
    supportsAudioTranscription: true,
    keyPrefixHint: 'sk-...',
    docsUrl: 'https://platform.openai.com/api-keys',
  },
  {
    id: 'groq',
    label: 'Groq',
    defaultModel: 'llama-3.3-70b-versatile',
    models: ['llama-3.3-70b-versatile', 'llama-3.1-8b-instant', 'gemma2-9b-it'],
    supportsAudioTranscription: true,
    keyPrefixHint: 'gsk_...',
    docsUrl: 'https://console.groq.com/keys',
  },
];

export function getProviderMeta(id: ByokProviderId): ByokProviderMeta {
  return BYOK_PROVIDERS.find((p) => p.id === id) ?? BYOK_PROVIDERS[0];
}

function defaultEntry(provider: ByokProviderId): ByokProviderEntry {
  return {
    provider,
    apiKey: '',
    model: getProviderMeta(provider).defaultModel,
    status: 'unconfigured',
  };
}

function emptyVault(): Record<ByokProviderId, ByokProviderEntry> {
  return {
    gemini: defaultEntry('gemini'),
    openai: defaultEntry('openai'),
    groq: defaultEntry('groq'),
  };
}

function normalizeEntries(raw: unknown): Record<ByokProviderId, ByokProviderEntry> {
  const base = emptyVault();
  if (!raw || typeof raw !== 'object') return base;
  const parsed = raw as Partial<Record<ByokProviderId, Partial<ByokProviderEntry>>>;
  for (const id of ['gemini', 'openai', 'groq'] as ByokProviderId[]) {
    const saved = parsed[id];
    if (!saved) continue;
    const meta = getProviderMeta(id);
    const apiKey = typeof saved.apiKey === 'string' ? saved.apiKey.trim() : '';
    base[id] = {
      provider: id,
      apiKey,
      model:
        typeof saved.model === 'string' && saved.model.trim() ? saved.model.trim() : meta.defaultModel,
      status: apiKey
        ? saved.status === 'valid' || saved.status === 'invalid'
          ? saved.status
          : 'unconfigured'
        : 'unconfigured',
      lastCheckedMs: typeof saved.lastCheckedMs === 'number' ? saved.lastCheckedMs : undefined,
      lastError: typeof saved.lastError === 'string' ? redactSecrets(saved.lastError) : undefined,
    };
  }
  return base;
}

let memoryCache: Record<ByokProviderId, ByokProviderEntry> | null = null;
let encryptionAvailable = false;

function hasWebCrypto(): boolean {
  return typeof window !== 'undefined' && Boolean(window.crypto?.subtle && window.indexedDB);
}

function openKeyDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const req = window.indexedDB.open(CRYPTO_DB, 1);
    req.onupgradeneeded = () => {
      const db = req.result;
      if (!db.objectStoreNames.contains(CRYPTO_STORE)) db.createObjectStore(CRYPTO_STORE);
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
}

async function getOrCreateLocalKey(): Promise<CryptoKey> {
  const db = await openKeyDb();
  const existing = await new Promise<CryptoKey | undefined>((resolve, reject) => {
    const tx = db.transaction(CRYPTO_STORE, 'readonly');
    const req = tx.objectStore(CRYPTO_STORE).get(CRYPTO_KEY_ID);
    req.onsuccess = () => resolve(req.result as CryptoKey | undefined);
    req.onerror = () => reject(req.error);
  });
  if (existing) {
    db.close();
    return existing;
  }
  const created = await window.crypto.subtle.generateKey(
    { name: 'AES-GCM', length: 256 },
    false,
    ['encrypt', 'decrypt']
  );
  await new Promise<void>((resolve, reject) => {
    const tx = db.transaction(CRYPTO_STORE, 'readwrite');
    const req = tx.objectStore(CRYPTO_STORE).put(created, CRYPTO_KEY_ID);
    req.onsuccess = () => resolve();
    req.onerror = () => reject(req.error);
  });
  db.close();
  return created;
}

function bytesToBase64(bytes: Uint8Array): string {
  let out = '';
  for (let i = 0; i < bytes.length; i += 1) out += String.fromCharCode(bytes[i]);
  return btoa(out);
}

function base64ToBytes(b64: string): Uint8Array<ArrayBuffer> {
  const raw = atob(b64);
  const buf = new ArrayBuffer(raw.length);
  const out = new Uint8Array(buf);
  for (let i = 0; i < raw.length; i += 1) out[i] = raw.charCodeAt(i);
  return out;
}

export function isVaultEncrypted(): boolean {
  return encryptionAvailable;
}

export async function hydrateEncryptedByokVault(): Promise<Record<ByokProviderId, ByokProviderEntry>> {
  if (!hasWebCrypto()) return loadByokEntries();
  try {
    const key = await getOrCreateLocalKey();
    encryptionAvailable = true;
    const rawEnc = window.localStorage.getItem(ENCRYPTED_STORAGE_KEY);
    if (rawEnc) {
      const payload = JSON.parse(rawEnc) as { iv: string; data: string };
      const plain = await window.crypto.subtle.decrypt(
        { name: 'AES-GCM', iv: base64ToBytes(payload.iv) },
        key,
        base64ToBytes(payload.data)
      );
      const decoded = JSON.parse(new TextDecoder().decode(plain));
      memoryCache = normalizeEntries(decoded);
      window.localStorage.removeItem(STORAGE_KEY);
      return memoryCache;
    }
    const legacy = loadByokEntries();
    if (Object.values(legacy).some((e) => Boolean(e.apiKey))) {
      await persistEncryptedVault(legacy);
    }
    return legacy;
  } catch {
    return loadByokEntries();
  }
}

async function persistEncryptedVault(entries: Record<ByokProviderId, ByokProviderEntry>): Promise<void> {
  if (!hasWebCrypto()) return;
  const key = await getOrCreateLocalKey();
  const iv = window.crypto.getRandomValues(new Uint8Array(12));
  const encoded = new TextEncoder().encode(JSON.stringify(entries));
  const cipher = await window.crypto.subtle.encrypt({ name: 'AES-GCM', iv }, key, encoded);
  window.localStorage.setItem(
    ENCRYPTED_STORAGE_KEY,
    JSON.stringify({ iv: bytesToBase64(iv), data: bytesToBase64(new Uint8Array(cipher)) })
  );
  window.localStorage.removeItem(STORAGE_KEY);
  encryptionAvailable = true;
}

export function loadByokEntries(): Record<ByokProviderId, ByokProviderEntry> {
  if (memoryCache) return memoryCache;
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (!raw) return emptyVault();
    memoryCache = normalizeEntries(JSON.parse(raw));
    return memoryCache;
  } catch {
    return emptyVault();
  }
}

export function saveByokEntries(entries: Record<ByokProviderId, ByokProviderEntry>): void {
  memoryCache = normalizeEntries(entries);
  if (hasWebCrypto()) {
    persistEncryptedVault(memoryCache).catch(() => {
      try {
        window.localStorage.setItem(STORAGE_KEY, JSON.stringify(memoryCache));
      } catch {
        // Ignore storage errors.
      }
    });
    return;
  }
  try {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(memoryCache));
  } catch {
    // Ignore storage quota errors without crashing UI.
  }
}

export function clearAllByokKeys(): void {
  memoryCache = emptyVault();
  try {
    window.localStorage.removeItem(STORAGE_KEY);
    window.localStorage.removeItem(ENCRYPTED_STORAGE_KEY);
  } catch {
    // Ignore errors.
  }
}

export function loadActiveProvider(): ByokProviderId {
  try {
    const raw = window.localStorage.getItem(ACTIVE_PROVIDER_KEY);
    if (raw === 'gemini' || raw === 'openai' || raw === 'groq') return raw;
  } catch {
    // Fall back to gemini.
  }
  return 'gemini';
}

export function saveActiveProvider(provider: ByokProviderId): void {
  try {
    window.localStorage.setItem(ACTIVE_PROVIDER_KEY, provider);
  } catch {
    // Ignore storage errors.
  }
}

export function getActiveByokEntry(): ByokProviderEntry | null {
  const entries = loadByokEntries();
  const preferred = loadActiveProvider();
  if (entries[preferred].apiKey.trim()) return entries[preferred];
  for (const id of ['gemini', 'openai', 'groq'] as ByokProviderId[]) {
    if (entries[id].apiKey.trim()) return entries[id];
  }
  return null;
}

export function hasAnyByokKey(): boolean {
  return getActiveByokEntry() !== null;
}

export function maskApiKey(key: string): string {
  const trimmed = key.trim();
  if (!trimmed) return '';
  if (trimmed.length <= 8) return '•'.repeat(trimmed.length);
  return `${trimmed.slice(0, 4)}••••••••${trimmed.slice(-4)}`;
}

export function redactSecrets(input: string): string {
  if (!input) return '';
  return input
    .replace(/AIza[0-9A-Za-z_-]{20,}/g, '[CHAVE_OCULTA]')
    .replace(/sk-[0-9A-Za-z_-]{16,}/g, '[CHAVE_OCULTA]')
    .replace(/gsk_[0-9A-Za-z_-]{16,}/g, '[CHAVE_OCULTA]')
    .replace(/key=[0-9A-Za-z_-]{16,}/gi, 'key=[CHAVE_OCULTA]')
    .replace(/Bearer\s+[0-9A-Za-z._-]{16,}/gi, 'Bearer [CHAVE_OCULTA]');
}
