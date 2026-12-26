import type { ByokProviderEntry, ByokProviderId } from '../types/models';

const STORAGE_KEY = 'lydra_byok_vault_v1';
const ACTIVE_PROVIDER_KEY = 'lydra_byok_active_provider_v1';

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

export function loadByokEntries(): Record<ByokProviderId, ByokProviderEntry> {
  const base: Record<ByokProviderId, ByokProviderEntry> = {
    gemini: defaultEntry('gemini'),
    openai: defaultEntry('openai'),
    groq: defaultEntry('groq'),
  };
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (!raw) return base;
    const parsed = JSON.parse(raw) as Partial<Record<ByokProviderId, Partial<ByokProviderEntry>>>;
    for (const id of ['gemini', 'openai', 'groq'] as ByokProviderId[]) {
      const saved = parsed[id];
      if (!saved) continue;
      const meta = getProviderMeta(id);
      const apiKey = typeof saved.apiKey === 'string' ? saved.apiKey.trim() : '';
      base[id] = {
        provider: id,
        apiKey,
        model: typeof saved.model === 'string' && saved.model.trim() ? saved.model.trim() : meta.defaultModel,
        status: apiKey
          ? saved.status === 'valid' || saved.status === 'invalid'
            ? saved.status
            : 'unconfigured'
          : 'unconfigured',
        lastCheckedMs: typeof saved.lastCheckedMs === 'number' ? saved.lastCheckedMs : undefined,
        lastError: typeof saved.lastError === 'string' ? redactSecrets(saved.lastError) : undefined,
      };
    }
  } catch {
    return base;
  }
  return base;
}

export function saveByokEntries(entries: Record<ByokProviderId, ByokProviderEntry>): void {
  try {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(entries));
  } catch {
    // Ignore storage quota errors without crashing UI.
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
