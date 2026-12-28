import {
  ArrowLeft,
  ArrowRight,
  Flame,
  Play,
  Radio,
  Search,
  Sparkles,
  Users,
  X,
} from 'lucide-react';
import { formatDurationMs } from '../services/rssAndProxy';
import type { PodcastEpisode } from '../types/models';
import { PodcastArtwork } from './PodcastArtwork';

interface HeaderProps {
  selectedSection: string | null;
  isSearchExpanded: boolean;
  searchQuery: string;
  streakDays: number;
  weeklyMinutes: number;
  weeklyEpisodesCount: number;
  hasAiBadge: boolean;
  isAiPanelOpen: boolean;
  onBackSection: () => void;
  onExpandSearch: () => void;
  onToggleAiPanel: () => void;
  onSearchQueryChange: (q: string) => void;
  onCloseSearch: () => void;
}

export function FiltersHeaderSection({
  selectedSection,
  isSearchExpanded,
  searchQuery,
  streakDays,
  weeklyMinutes,
  weeklyEpisodesCount,
  hasAiBadge,
  isAiPanelOpen,
  onBackSection,
  onExpandSearch,
  onToggleAiPanel,
  onSearchQueryChange,
  onCloseSearch,
}: HeaderProps) {
  const hours = Math.floor(weeklyMinutes / 60);
  const mins = Math.round(weeklyMinutes % 60);

  return (
    <header className="filters-header">
      <div className="filters-header-top">
        {!isSearchExpanded ? (
          <>
            <div style={{ display: 'flex', alignItems: 'center', gap: 6, minWidth: 0, flex: 1 }}>
              {selectedSection && (
                <button
                  type="button"
                  className="icon-btn-uniform"
                  onClick={onBackSection}
                  aria-label="Voltar à biblioteca"
                  data-testid="filters_back_section_btn"
                >
                  <ArrowLeft size={20} />
                </button>
              )}
              <h1 className="page-title truncate-1" style={{ fontSize: selectedSection ? 26 : 24 }}>
                {selectedSection ?? 'Biblioteca'}
              </h1>
            </div>

            {!selectedSection && (
              <div style={{ display: 'flex', alignItems: 'center', gap: 4 }}>
                <button
                  type="button"
                  className="android-icon-btn"
                  onClick={onExpandSearch}
                  aria-label="Pesquisar na biblioteca"
                  data-testid="filters_search_open_btn"
                >
                  <span className="android-icon-btn-box">
                    <Search size={19} />
                  </span>
                </button>
                <button
                  type="button"
                  className="android-icon-btn"
                  onClick={onToggleAiPanel}
                  aria-label="Briefing Diário e Magic Mix IA"
                  data-testid="filters_magic_mix_button"
                  style={{ position: 'relative' }}
                >
                  <span
                    className="android-icon-btn-box circular"
                    style={{
                      color: 'var(--ai)',
                      background: isAiPanelOpen
                        ? 'color-mix(in srgb, var(--ai) 18%, transparent)'
                        : undefined,
                    }}
                  >
                    <Sparkles size={19} />
                  </span>
                  {!isAiPanelOpen && hasAiBadge && (
                    <span className="filters-ai-dot" data-testid="filters_magic_mix_badge_dot" />
                  )}
                </button>
                {streakDays > 0 && (
                  <span className="filters-streak-pill tabular" title="Sequência de escuta">
                    <Flame size={14} color="#ff7043" />
                    {streakDays} {streakDays === 1 ? 'dia' : 'dias'}
                  </span>
                )}
              </div>
            )}
          </>
        ) : (
          <div className="filters-search-bar">
            <Search size={18} color="var(--primary)" />
            <input
              autoFocus
              value={searchQuery}
              onChange={(e) => onSearchQueryChange(e.target.value)}
              placeholder="Pesquisar na biblioteca..."
              aria-label="Pesquisar na biblioteca"
              data-testid="filters_search_input"
            />
            <button
              type="button"
              className="touch-target"
              onClick={onCloseSearch}
              aria-label="Fechar pesquisa"
              data-testid="filters_search_close_btn"
            >
              <X size={18} />
            </button>
          </div>
        )}
      </div>

      {!selectedSection && (
        <div className="filters-weekly-row">
          <div>
            <div className="filters-stat-label">Horas esta semana</div>
            <div className="filters-stat-value tabular">
              {hours}h {mins}m
            </div>
          </div>
          <div style={{ textAlign: 'right' }}>
            <div className="filters-stat-label">Episódios ouvidos</div>
            <div className="filters-stat-value tabular">{weeklyEpisodesCount}</div>
          </div>
        </div>
      )}
    </header>
  );
}

export function FiltersLiveAndResumeCards({
  radiosCount,
  playingRadioName,
  activeRoomsCount,
  activeRoomTitle,
  lastEpisode,
  lastEpisodePosMs,
  onOpenRadios,
  onOpenLiveRooms,
  onResumeEpisode,
}: {
  radiosCount: number;
  playingRadioName: string | null;
  activeRoomsCount: number;
  activeRoomTitle?: string | null;
  lastEpisode: PodcastEpisode | null;
  lastEpisodePosMs: number;
  onOpenRadios: () => void;
  onOpenLiveRooms: () => void;
  onResumeEpisode: (ep: PodcastEpisode) => void;
}) {
  const isRadioPlaying = Boolean(playingRadioName);
  const hasActiveRooms = activeRoomsCount > 0;
  const pct =
    lastEpisode && lastEpisode.fullDurationMs > 0
      ? Math.min(100, Math.round((lastEpisodePosMs / lastEpisode.fullDurationMs) * 100))
      : 0;

  const radioSub = isRadioPlaying
    ? `A ouvir: ${playingRadioName}`
    : radiosCount > 0
      ? `${radiosCount} estações em direto`
      : 'Sintonize agora';

  const liveSub =
    activeRoomsCount > 1
      ? `${activeRoomsCount} salas no ar`
      : activeRoomsCount === 1 && activeRoomTitle
        ? activeRoomTitle
        : activeRoomsCount === 1
          ? '1 sala aberta agora'
          : 'Criar ou participar';

  return (
    <div>
      <div className="filters-quick-duo">
        <button
          type="button"
          className={`filters-entry-card radio${isRadioPlaying ? ' active-pulse' : ''}`}
          onClick={onOpenRadios}
          data-testid="filters_radios_card"
        >
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <span
              className="filters-entry-icon-box"
              style={{ background: 'color-mix(in srgb, var(--primary) 18%, transparent)' }}
            >
              <Radio size={19} color="var(--primary)" />
            </span>
            {isRadioPlaying ? (
              <span className="filters-pulse-pill primary">
                <span className="filters-pulse-dot" /> NO AR
              </span>
            ) : (
              <span
                className="filters-entry-badge"
                style={{
                  background: 'color-mix(in srgb, var(--primary) 15%, transparent)',
                  color: 'var(--primary)',
                }}
              >
                FM
              </span>
            )}
          </div>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-end', gap: 6 }}>
            <div style={{ minWidth: 0 }}>
              <div style={{ fontSize: 15, fontWeight: 800 }}>Rádios</div>
              <div
                style={{
                  fontSize: 11,
                  color: isRadioPlaying ? 'var(--primary)' : 'var(--text-secondary)',
                  fontWeight: isRadioPlaying ? 600 : 400,
                }}
                className="truncate-1"
              >
                {radioSub}
              </div>
            </div>
            <ArrowRight size={15} color="var(--primary)" />
          </div>
        </button>

        <button
          type="button"
          className={`filters-entry-card live${hasActiveRooms ? ' active-pulse' : ''}`}
          onClick={onOpenLiveRooms}
          data-testid="filters_live_rooms_card"
        >
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <span
              className="filters-entry-icon-box"
              style={{ background: 'color-mix(in srgb, var(--live-red) 18%, transparent)' }}
            >
              <Users size={19} color="var(--live-red)" />
            </span>
            {hasActiveRooms ? (
              <span className="filters-pulse-pill live">
                <span className="filters-pulse-dot" /> {activeRoomsCount} LIVE
              </span>
            ) : (
              <span
                className="filters-entry-badge"
                style={{
                  background: 'color-mix(in srgb, var(--live-red) 15%, transparent)',
                  color: 'var(--live-red)',
                }}
              >
                LIVE
              </span>
            )}
          </div>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-end', gap: 6 }}>
            <div style={{ minWidth: 0 }}>
              <div style={{ fontSize: 15, fontWeight: 800 }}>Salas ao Vivo</div>
              <div
                style={{
                  fontSize: 11,
                  color: hasActiveRooms ? 'var(--live-red)' : 'var(--text-secondary)',
                  fontWeight: hasActiveRooms ? 600 : 400,
                }}
                className="truncate-1"
              >
                {liveSub}
              </div>
            </div>
            <ArrowRight size={15} color="var(--live-red)" />
          </div>
        </button>
      </div>

      {lastEpisode && (
        <button
          type="button"
          className="filters-resume-card"
          onClick={() => onResumeEpisode(lastEpisode)}
          data-testid="filters_resume_card"
        >
          <PodcastArtwork
            src={lastEpisode.creatorAvatar}
            alt={lastEpisode.title}
            title={lastEpisode.creatorName}
            feedUrl={lastEpisode.feedUrl}
            style={{ width: 44, height: 44, borderRadius: 10, objectFit: 'cover', flexShrink: 0 }}
          />
          <div style={{ flex: 1, minWidth: 0 }}>
            <div style={{ fontSize: 9.5, fontWeight: 800, color: 'var(--primary)', letterSpacing: '0.04em' }}>
              CONTINUARES ONDE PARASTE
            </div>
            <div style={{ fontSize: 13.5, fontWeight: 700 }} className="truncate-1">
              {lastEpisode.title}
            </div>
            <div className="signal-bar" style={{ marginTop: 5, height: 3 }}>
              <div className="signal-bar-fill" style={{ width: `${pct}%`, background: 'var(--primary)' }} />
            </div>
            <div style={{ fontSize: 10.5, color: 'var(--text-secondary)', marginTop: 3 }} className="tabular">
              {formatDurationMs(lastEpisodePosMs)} / {lastEpisode.fullDuration || '—'}
            </div>
          </div>
          <span className="filters-resume-pill">
            <Play size={12} fill="currentColor" /> Retomar
          </span>
        </button>
      )}
    </div>
  );
}
