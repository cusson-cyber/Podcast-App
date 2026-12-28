import { type ReactNode } from 'react';
import {
  ArrowRight,
  Bookmark,
  Calendar,
  Clock,
  FolderKanban,
  HardDrive,
  Heart,
  History,
  Inbox,
  ListMusic,
  PlayCircle,
  Sparkles,
} from 'lucide-react';
import { formatBytes } from '../services/offlineStore';

export function LibrarySquareCard({
  title,
  subtitle,
  icon,
  accent,
  count,
  fullWidth = false,
  testId,
  onClick,
}: {
  title: string;
  subtitle?: string;
  icon: ReactNode;
  accent: string;
  count: number;
  fullWidth?: boolean;
  testId?: string;
  onClick: () => void;
}) {
  const resolvedSub = subtitle ?? (count === 1 ? '1 episódio' : `${count} episódios`);
  return (
    <button
      type="button"
      className={`filters-square-card${fullWidth ? ' full' : ''}`}
      style={{
        borderColor: `color-mix(in srgb, ${accent} 28%, var(--outline-soft))`,
        background: `linear-gradient(145deg, color-mix(in srgb, ${accent} 13%, var(--surface)) 0%, var(--surface) 65%)`,
      }}
      onClick={onClick}
      data-testid={testId}
    >
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', width: '100%' }}>
        <span
          className="filters-entry-icon-box"
          style={{
            background: `color-mix(in srgb, ${accent} 16%, transparent)`,
            border: `0.75px solid color-mix(in srgb, ${accent} 30%, transparent)`,
            color: accent,
          }}
        >
          {icon}
        </span>
        <span style={{ display: 'inline-flex', alignItems: 'center', gap: 4 }}>
          <span
            className="tabular"
            style={{
              padding: '2px 8px',
              borderRadius: 9999,
              fontSize: 11,
              fontWeight: 800,
              background: `color-mix(in srgb, ${accent} 15%, transparent)`,
              color: accent,
            }}
          >
            {count}
          </span>
          <ArrowRight size={13} color="var(--text-secondary)" />
        </span>
      </div>
      <div>
        <div style={{ fontSize: 14.5, fontWeight: 800, color: 'var(--text-primary)' }} className="truncate-1">
          {title}
        </div>
        <div style={{ fontSize: 11, fontWeight: 600, color: 'var(--text-secondary)' }} className="truncate-1">
          {resolvedSub}
        </div>
      </div>
    </button>
  );
}

export function CoreLibraryCardsGrid({
  inboxCount,
  continueCount,
  historyCount,
  likedCount,
  savedCount,
  recentCount,
  yesterdayCount,
  onOpenInbox,
  onSelectSection,
}: {
  inboxCount: number;
  continueCount: number;
  historyCount: number;
  likedCount: number;
  savedCount: number;
  recentCount: number;
  yesterdayCount: number;
  onOpenInbox: () => void;
  onSelectSection: (section: string) => void;
}) {
  return (
    <div className="filters-cards-strip" aria-label="Atalhos da biblioteca">
      <LibrarySquareCard
        title="Caixa de Entrada"
        subtitle="Triagem rápida"
        icon={<Inbox size={19} />}
        accent="var(--primary)"
        count={inboxCount}
        testId="filter_card_caixa_de_entrada"
        onClick={onOpenInbox}
      />
      <LibrarySquareCard
        title="Continuar"
        subtitle="Retomar agora"
        icon={<PlayCircle size={19} />}
        accent="var(--primary)"
        count={continueCount}
        testId="filter_card_continuar"
        onClick={() => onSelectSection('Continuar')}
      />
      <LibrarySquareCard
        title="Histórico"
        subtitle="Ouvidos"
        icon={<History size={19} />}
        accent="#2E9E6B"
        count={historyCount}
        testId="filter_card_historico"
        onClick={() => onSelectSection('Histórico')}
      />
      <LibrarySquareCard
        title="Favoritos"
        subtitle="Curtidos"
        icon={<Heart size={19} />}
        accent="#E91E63"
        count={likedCount}
        testId="filter_card_favoritos"
        onClick={() => onSelectSection('Favoritos')}
      />
      <LibrarySquareCard
        title="Salvos"
        subtitle="Guardados"
        icon={<Bookmark size={19} />}
        accent="var(--playlist)"
        count={savedCount}
        testId="filter_card_salvos"
        onClick={() => onSelectSection('Salvos')}
      />
      <LibrarySquareCard
        title="Novidades"
        subtitle="Recentes"
        icon={<Clock size={19} />}
        accent="var(--gold)"
        count={recentCount}
        testId="filter_card_novidades"
        onClick={() => onSelectSection('Novidades')}
      />
      <LibrarySquareCard
        title="Ouvido Ontem"
        subtitle="Sessão anterior"
        icon={<Calendar size={19} />}
        accent="#009688"
        count={yesterdayCount}
        testId="filter_card_ouvido_ontem"
        onClick={() => onSelectSection('Ontem')}
      />
    </div>
  );
}

export function SmartPlaylistsSection({
  recommendationsCount,
  smartFoldersCount,
  totalPlaylistsCount,
  onOpenForYouSection,
  onOpenSmartFolders,
  onOpenPlaylists,
}: {
  recommendationsCount: number;
  smartFoldersCount: number;
  totalPlaylistsCount: number;
  onOpenForYouSection: () => void;
  onOpenSmartFolders: () => void;
  onOpenPlaylists: () => void;
}) {
  return (
    <section style={{ display: 'grid', gap: 10, marginBottom: 16 }}>
      <h2 className="section-title">Smart Playlists</h2>
      <LibrarySquareCard
        fullWidth
        title="Para Você (IA)"
        subtitle="Sugestões personalizadas"
        icon={<Sparkles size={19} />}
        accent="var(--ai)"
        count={recommendationsCount}
        testId="filter_card_para_voce"
        onClick={onOpenForYouSection}
      />
      <LibrarySquareCard
        fullWidth
        title="Pastas Inteligentes"
        subtitle="Filtros e regras automáticas"
        icon={<FolderKanban size={19} />}
        accent="var(--primary)"
        count={smartFoldersCount}
        testId="filter_card_smart_folders"
        onClick={onOpenSmartFolders}
      />
      <LibrarySquareCard
        fullWidth
        title="Playlists"
        subtitle="Coleções e Magic Mix"
        icon={<ListMusic size={19} />}
        accent="#607D8B"
        count={totalPlaylistsCount}
        testId="filter_card_playlists"
        onClick={onOpenPlaylists}
      />
    </section>
  );
}

export function DownloadsStorageSummaryBanner({
  totalBytes,
  episodeCount,
  maxPerChannel,
  autoDeleteCompleted,
  onManageClick,
}: {
  totalBytes: number;
  episodeCount: number;
  maxPerChannel: number;
  autoDeleteCompleted: boolean;
  onManageClick: () => void;
}) {
  const channelRuleText = maxPerChannel > 0 ? `Últimos ${maxPerChannel}/canal` : 'Sem limite/canal';
  const autoCleanText = autoDeleteCompleted ? 'Auto-limpeza ativa' : 'Manter concluídos';

  return (
    <div
      className="card"
      style={{
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'space-between',
        gap: 12,
        marginBottom: 12,
      }}
    >
      <div style={{ display: 'flex', alignItems: 'center', gap: 12, minWidth: 0 }}>
        <span
          style={{
            width: 40,
            height: 40,
            borderRadius: 9999,
            background: 'color-mix(in srgb, var(--primary) 15%, transparent)',
            display: 'inline-flex',
            alignItems: 'center',
            justifyContent: 'center',
            flexShrink: 0,
          }}
        >
          <HardDrive size={19} color="var(--primary)" />
        </span>
        <div style={{ minWidth: 0 }}>
          <div style={{ fontSize: 14, fontWeight: 700 }} className="tabular">
            {formatBytes(totalBytes)} · {episodeCount} episódio(s)
          </div>
          <div style={{ fontSize: 11.5, color: 'var(--text-secondary)' }} className="truncate-1">
            {channelRuleText} · {autoCleanText}
          </div>
        </div>
      </div>
      <button
        type="button"
        className="btn-secondary"
        onClick={onManageClick}
        data-testid="downloads_manage_storage_button"
      >
        Gerir
      </button>
    </div>
  );
}
