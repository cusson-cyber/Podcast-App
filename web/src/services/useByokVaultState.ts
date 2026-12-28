import { useCallback, useEffect, useState } from 'react';
import type { ByokProviderEntry, ByokProviderId } from '../types/models';
import {
  clearAllByokKeys,
  hydrateEncryptedByokVault,
  isVaultEncrypted,
  loadActiveProvider,
  loadByokEntries,
  saveActiveProvider,
  saveByokEntries,
} from './byokVault';

export function useByokVaultState(showToast: (msg: string) => void) {
  const [byokEntries, setByokEntries] = useState<Record<ByokProviderId, ByokProviderEntry>>(() =>
    loadByokEntries()
  );
  const [activeByokProvider, setActiveProviderState] = useState<ByokProviderId>(() =>
    loadActiveProvider()
  );
  const [vaultEncrypted, setVaultEncrypted] = useState<boolean>(() => isVaultEncrypted());

  useEffect(() => {
    hydrateEncryptedByokVault().then((hydrated) => {
      setByokEntries(hydrated);
      setVaultEncrypted(isVaultEncrypted());
    });
  }, []);

  const updateByokEntry = useCallback((entry: ByokProviderEntry) => {
    setByokEntries((prev) => {
      const next = { ...prev, [entry.provider]: entry };
      saveByokEntries(next);
      return next;
    });
  }, []);

  const removeByokKey = useCallback(
    (provider: ByokProviderId) => {
      setByokEntries((prev) => {
        const next = {
          ...prev,
          [provider]: {
            ...prev[provider],
            apiKey: '',
            status: 'unconfigured' as const,
            lastCheckedMs: undefined,
            lastError: undefined,
          },
        };
        saveByokEntries(next);
        return next;
      });
      showToast('Chave removida deste navegador.');
    },
    [showToast]
  );

  const clearAllKeys = useCallback(() => {
    clearAllByokKeys();
    setByokEntries(loadByokEntries());
    showToast('Todas as chaves locais foram removidas.');
  }, [showToast]);

  const setActiveByokProvider = useCallback((provider: ByokProviderId) => {
    setActiveProviderState(provider);
    saveActiveProvider(provider);
  }, []);

  return {
    byokEntries,
    activeByokProvider,
    vaultEncrypted,
    updateByokEntry,
    removeByokKey,
    clearAllKeys,
    setActiveByokProvider,
  };
}
