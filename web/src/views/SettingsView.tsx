import { useState } from 'react';
import { ArrowLeft, CheckCircle2, Cloud, KeyRound, LogOut, ShieldCheck, Trash2, XCircle } from 'lucide-react';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import { testByokConnection } from '../services/byokAiClient';
import { BYOK_PROVIDERS, maskApiKey, redactSecrets } from '../services/byokVault';
import {
  firebaseDatabaseId,
  formatAuthError,
  isFirebaseConfigured,
  signInWithGoogle,
} from '../services/firebaseClient';
import type { ByokProviderId, ThemePreference } from '../types/models';

interface SettingsViewProps {
  onBack: () => void;
}

export function SettingsView({ onBack }: SettingsViewProps) {
  const {
    state,
    user,
    authError,
    clearAuthError,
    syncStatus,
    byokEntries,
    activeByokProvider,
    vaultEncrypted,
    setThemePreference,
    setPlaybackPrefs,
    setDefaultExportOptions,
    updateByokEntry,
    removeByokKey,
    clearAllKeys,
    setActiveByokProvider,
    syncNow,
    signOutUser,
    showToast,
  } = useAppState();
  const { stopAndClear } = useAudioEngine();
  const [localAuthErr, setLocalAuthErr] = useState<string | null>(null);
  const visibleAuthError = localAuthErr || authError;

  const hasAnyByokKey = BYOK_PROVIDERS.some((p) => Boolean(byokEntries[p.id].apiKey.trim()));

  const [draftKeys, setDraftKeys] = useState<Record<ByokProviderId, string>>({
    gemini: '',
    openai: '',
    groq: '',
  });
  const [testingId, setTestingId] = useState<ByokProviderId | null>(null);

  const handleSaveKey = (provider: ByokProviderId) => {
    const key = draftKeys[provider].trim();
    if (!key) {
      showToast('Introduza uma chave válida antes de guardar.');
      return;
    }
    const existing = byokEntries[provider];
    updateByokEntry({
      ...existing,
      apiKey: key,
      status: 'unconfigured',
      lastError: undefined,
    });
    setDraftKeys((prev) => ({ ...prev, [provider]: '' }));
    setActiveByokProvider(provider);
    showToast('Chave guardada apenas neste navegador.');
  };

  const handleTestKey = async (provider: ByokProviderId) => {
    const entry = byokEntries[provider];
    if (!entry.apiKey.trim()) {
      showToast('Guarde primeiro uma chave para testar.');
      return;
    }
    setTestingId(provider);
    try {
      await testByokConnection(entry);
      updateByokEntry({
        ...entry,
        status: 'valid',
        lastCheckedMs: Date.now(),
        lastError: undefined,
      });
      showToast('Ligação validada com sucesso.');
    } catch (err) {
      const msg = redactSecrets(err instanceof Error ? err.message : 'Falha no teste.');
      updateByokEntry({
        ...entry,
        status: 'invalid',
        lastCheckedMs: Date.now(),
        lastError: msg,
      });
      showToast('A chave não respondeu como esperado.');
    } finally {
      setTestingId(null);
    }
  };

  return (
    <div>
      <header className="page-header" style={{ justifyContent: 'flex-start' }}>
        <button
          type="button"
          className="icon-btn-uniform"
          onClick={onBack}
          aria-label="Voltar"
          data-testid="settings_back_btn"
        >
          <ArrowLeft size={20} />
        </button>
        <div>
          <h1 className="page-title">Definições</h1>
          <p className="page-subtitle">Tema, reprodução, sincronização e chaves BYOK</p>
        </div>
      </header>

      {/* Theme */}
      <div className="section-label">Aparência</div>
      <div className="card" style={{ display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)', gap: 8 }}>
        {(
          [
            ['system', 'Sistema'],
            ['light', 'Claro'],
            ['dark', 'Escuro'],
          ] as Array<[ThemePreference, string]>
        ).map(([pref, label]) => (
          <button
            key={pref}
            type="button"
            className={`chip${state.themePreference === pref ? ' selected' : ''}`}
            style={{ justifyContent: 'center' }}
            onClick={() => setThemePreference(pref)}
            data-testid={`settings_theme_${pref}`}
          >
            {label}
          </button>
        ))}
      </div>

      {/* Dedicated BYOK Panel */}
      <div className="section-label" style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
        <KeyRound size={14} color="var(--ai)" /> Chaves de IA (BYOK — apenas local)
      </div>
      <div className="card" style={{ display: 'grid', gap: 14 }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: 8, flexWrap: 'wrap' }}>
          <p style={{ margin: 0, fontSize: 12, color: 'var(--text-secondary)', lineHeight: 1.45, flex: 1, minWidth: 200 }}>
            {vaultEncrypted
              ? 'Encriptadas localmente no navegador (AES-GCM 256-bit).'
              : 'Guardadas apenas neste navegador.'}{' '}
            Nunca são enviadas para o Firestore nem para servidores intermediários.
          </p>
          {vaultEncrypted && (
            <span
              className="chip"
              style={{ fontSize: 10.5, minHeight: 28, padding: '0 8px', color: 'var(--success)' }}
            >
              <ShieldCheck size={12} /> AES-GCM
            </span>
          )}
        </div>
        {hasAnyByokKey && (
          <div>
            <button
              type="button"
              className="btn-secondary"
              style={{ color: 'var(--live-red)' }}
              onClick={clearAllKeys}
              data-testid="byok_clear_all_btn"
            >
              <Trash2 size={15} /> Limpar todas as chaves
            </button>
          </div>
        )}

        {BYOK_PROVIDERS.map((meta) => {
          const entry = byokEntries[meta.id];
          const isActive = activeByokProvider === meta.id;
          const hasKey = Boolean(entry.apiKey.trim());
          return (
            <div
              key={meta.id}
              style={{
                border: `1px solid ${isActive ? 'var(--ai)' : 'var(--outline)'}`,
                borderRadius: 'var(--radius-md)',
                padding: 12,
                display: 'grid',
                gap: 10,
                background: 'var(--bg)',
              }}
              data-testid={`byok_card_${meta.id}`}
            >
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8 }}>
                <div>
                  <div style={{ fontSize: 14, fontWeight: 800 }}>{meta.label}</div>
                  <div style={{ fontSize: 11, color: 'var(--text-secondary)', display: 'flex', alignItems: 'center', gap: 5 }}>
                    {entry.status === 'valid' && <CheckCircle2 size={13} color="var(--success)" />}
                    {entry.status === 'invalid' && <XCircle size={13} color="var(--live-red)" />}
                    <span>
                      {hasKey ? `Guardada: ${maskApiKey(entry.apiKey)}` : 'Não configurada'}
                    </span>
                  </div>
                </div>
                <button
                  type="button"
                  className={`chip${isActive ? ' selected' : ''}`}
                  onClick={() => setActiveByokProvider(meta.id)}
                >
                  {isActive ? 'Ativo' : 'Usar'}
                </button>
              </div>

              <select
                className="select-field"
                value={entry.model}
                onChange={(e) => updateByokEntry({ ...entry, model: e.target.value })}
                aria-label={`Modelo de ${meta.label}`}
              >
                {meta.models.map((m) => (
                  <option key={m} value={m}>
                    {m}
                  </option>
                ))}
              </select>

              <div style={{ display: 'flex', gap: 8 }}>
                <input
                  className="input-field"
                  type="password"
                  autoComplete="off"
                  value={draftKeys[meta.id]}
                  onChange={(e) =>
                    setDraftKeys((prev) => ({ ...prev, [meta.id]: e.target.value }))
                  }
                  placeholder={hasKey ? 'Substituir chave...' : meta.keyPrefixHint}
                  data-testid={`byok_input_${meta.id}`}
                />
                <button
                  type="button"
                  className="btn-primary"
                  onClick={() => handleSaveKey(meta.id)}
                  data-testid={`byok_save_${meta.id}`}
                >
                  Guardar
                </button>
              </div>

              <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                <button
                  type="button"
                  className="btn-secondary"
                  disabled={!hasKey || testingId === meta.id}
                  onClick={() => handleTestKey(meta.id)}
                  data-testid={`byok_test_${meta.id}`}
                >
                  {testingId === meta.id ? 'A testar...' : 'Testar chave'}
                </button>
                {hasKey && (
                  <button
                    type="button"
                    className="btn-secondary"
                    style={{ color: 'var(--live-red)' }}
                    onClick={() => removeByokKey(meta.id)}
                    data-testid={`byok_remove_${meta.id}`}
                  >
                    <Trash2 size={15} /> Remover
                  </button>
                )}
              </div>

              {entry.lastError && (
                <div style={{ fontSize: 11, color: 'var(--live-red)' }}>{entry.lastError}</div>
              )}
            </div>
          );
        })}
      </div>

      {/* Playback Automations */}
      <div className="section-label">Reprodução</div>
      <div className="card" style={{ display: 'grid', gap: 12 }}>
        <label style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', fontSize: 14, fontWeight: 600 }}>
          <span>Reproduzir próximo automaticamente</span>
          <input
            type="checkbox"
            checked={state.autoPlayNext}
            onChange={(e) => setPlaybackPrefs({ autoPlayNext: e.target.checked })}
          />
        </label>
        <label style={{ display: 'grid', gap: 4, fontSize: 12, fontWeight: 600 }}>
          Velocidade padrão
          <select
            className="select-field"
            value={state.playbackSpeed}
            onChange={(e) => setPlaybackPrefs({ playbackSpeed: Number(e.target.value) })}
          >
            {[0.8, 1, 1.25, 1.5, 1.75, 2].map((s) => (
              <option key={s} value={s}>
                {s}×
              </option>
            ))}
          </select>
        </label>
        <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 10 }}>
          <label style={{ display: 'grid', gap: 4, fontSize: 12, fontWeight: 600 }}>
            Saltar introdução (seg)
            <input
              className="input-field"
              type="number"
              min={0}
              max={300}
              value={Math.round(state.skipIntroMs / 1000)}
              onChange={(e) => setPlaybackPrefs({ skipIntroMs: Math.max(0, Number(e.target.value) || 0) * 1000 })}
            />
          </label>
          <label style={{ display: 'grid', gap: 4, fontSize: 12, fontWeight: 600 }}>
            Saltar final (seg)
            <input
              className="input-field"
              type="number"
              min={0}
              max={300}
              value={Math.round(state.skipOutroMs / 1000)}
              onChange={(e) => setPlaybackPrefs({ skipOutroMs: Math.max(0, Number(e.target.value) || 0) * 1000 })}
            />
          </label>
        </div>
      </div>

      {/* Default Export Preferences */}
      <div className="section-label">Exportação de Estudo</div>
      <div className="card" style={{ display: 'grid', gap: 10 }}>
        <div className="segmented" style={{ marginBottom: 0 }}>
          <button
            type="button"
            className={state.defaultExportOptions.format === 'md' ? 'active' : ''}
            onClick={() =>
              setDefaultExportOptions({ ...state.defaultExportOptions, format: 'md' })
            }
          >
            Markdown (.md)
          </button>
          <button
            type="button"
            className={state.defaultExportOptions.format === 'txt' ? 'active' : ''}
            onClick={() =>
              setDefaultExportOptions({ ...state.defaultExportOptions, format: 'txt' })
            }
          >
            Texto (.txt)
          </button>
        </div>
      </div>

      {/* Firestore Cloud Sync */}
      <div className="section-label" style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
        <Cloud size={14} /> Sincronização Cloud (Firestore)
      </div>
      <div className="card" style={{ display: 'grid', gap: 10 }}>
        <div style={{ fontSize: 13, color: 'var(--text-secondary)' }}>
          Estado: <strong style={{ color: 'var(--text-primary)' }}>{syncStatus}</strong>
        </div>
        {!isFirebaseConfigured ? (
          <div style={{ fontSize: 12, color: 'var(--text-secondary)', lineHeight: 1.45 }}>
            Configure as variáveis públicas `VITE_FIREBASE_*` no `.env` (base de dados{' '}
            <code>{firebaseDatabaseId}</code>) para ativar o login Google e retomar o mesmo episódio
            entre Web e Android.
          </div>
        ) : user ? (
          <div style={{ display: 'grid', gap: 8 }}>
            <div style={{ fontSize: 13, fontWeight: 700 }}>{user.email || user.displayName}</div>
            <div style={{ fontSize: 11.5, color: 'var(--text-secondary)' }}>
              Sincronização contínua ativa (Web ↔ Android · base <code>{firebaseDatabaseId}</code>).
            </div>
            <div style={{ display: 'flex', gap: 8 }}>
              <button type="button" className="btn-primary" onClick={() => syncNow()}>
                Sincronizar agora
              </button>
              <button type="button" className="btn-secondary" onClick={() => signOutUser(stopAndClear)}>
                <LogOut size={16} /> Sair
              </button>
            </div>
          </div>
        ) : (
          <button
            type="button"
            className="btn-primary"
            onClick={() => {
              setLocalAuthErr(null);
              clearAuthError();
              signInWithGoogle().catch((err) => {
                const msg = formatAuthError(err);
                setLocalAuthErr(msg);
                showToast(msg);
              });
            }}
          >
            Entrar com Google
          </button>
        )}
        {visibleAuthError && (
          <div style={{ fontSize: 12, color: 'var(--live-red)', lineHeight: 1.4 }} role="alert">
            {visibleAuthError}
          </div>
        )}
      </div>
    </div>
  );
}
