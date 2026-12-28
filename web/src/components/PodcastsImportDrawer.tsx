import { useRef, useState, type FormEvent } from 'react';
import { Download, Rss, Upload } from 'lucide-react';
import { useAppState } from '../services/appState';
import { downloadOpmlFile, parseOpmlFeeds } from '../services/itunesSearchService';

export function PodcastsImportDrawer({ onImported }: { onImported: () => void }) {
  const { state, importRssFeed, showToast } = useAppState();
  const [rssUrl, setRssUrl] = useState('');
  const [importing, setImporting] = useState(false);
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  const handleImportRss = async (e: FormEvent) => {
    e.preventDefault();
    if (!rssUrl.trim()) return;
    setImporting(true);
    try {
      await importRssFeed(rssUrl.trim());
      setRssUrl('');
      onImported();
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Falha ao importar feed RSS.');
    } finally {
      setImporting(false);
    }
  };

  const handleOpmlUpload = async (file: File | undefined) => {
    if (!file) return;
    setImporting(true);
    try {
      const entries = parseOpmlFeeds(await file.text()).slice(0, 15);
      let imported = 0;
      for (const entry of entries) {
        try {
          await importRssFeed(entry.feedUrl);
          imported += 1;
        } catch {
          // Continue with remaining OPML feeds.
        }
      }
      showToast(`${imported} feed(s) importado(s) do OPML.`);
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Erro ao ler OPML.');
    } finally {
      setImporting(false);
    }
  };

  const handleExportOpml = () => {
    const count = downloadOpmlFile(state.subscribedChannels);
    showToast(count > 0 ? `${count} subscrições exportadas em OPML.` : 'Sem feeds para exportar.');
  };

  return (
    <div className="card" style={{ display: 'grid', gap: 10, marginBottom: 14 }}>
      <form onSubmit={handleImportRss} style={{ display: 'flex', gap: 8 }}>
        <input
          className="input-field"
          type="url"
          value={rssUrl}
          onChange={(e) => setRssUrl(e.target.value)}
          placeholder="URL do feed RSS (https://...)"
        />
        <button type="submit" className="btn-primary" disabled={importing}>
          <Rss size={16} /> {importing ? '...' : 'Subscrever'}
        </button>
      </form>
      <div style={{ display: 'flex', gap: 8, alignItems: 'center', flexWrap: 'wrap' }}>
        <input
          ref={fileInputRef}
          type="file"
          accept=".opml,.xml"
          className="sr-only"
          onChange={(e) => handleOpmlUpload(e.target.files?.[0])}
        />
        <button type="button" className="btn-secondary" disabled={importing} onClick={() => fileInputRef.current?.click()}>
          <Upload size={16} /> Importar OPML
        </button>
        <button type="button" className="btn-secondary" onClick={handleExportOpml} data-testid="export_opml_btn">
          <Download size={16} /> Exportar OPML
        </button>
      </div>
    </div>
  );
}
