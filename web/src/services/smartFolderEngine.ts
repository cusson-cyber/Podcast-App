import type {
  PodcastEpisode,
  SmartFolder,
  SmartFolderCrossRef,
  SmartFolderRuleSpec,
} from '../types/models';

export const SMART_FOLDER_TEMPLATES: Array<{
  title: string;
  description: string;
  rule: SmartFolderRuleSpec;
}> = [
  {
    title: 'Episódios Rápidos (< 20 min)',
    description: 'Ideal para deslocações curtas ou pausas rápidas.',
    rule: { maxDurationMinutes: 20, unplayedOnly: true },
  },
  {
    title: 'Prontos Offline',
    description: 'Episódios já guardados no navegador para ouvir sem rede.',
    rule: { downloadedOnly: true },
  },
  {
    title: 'Novidades da Semana',
    description: 'Publicados nos últimos 7 dias e ainda por ouvir.',
    rule: { recentDays: 7, unplayedOnly: true },
  },
  {
    title: 'Notícias & Geopolítica',
    description: 'Atualidade e análise internacional em destaque.',
    rule: { topicFilter: 'Notícias' },
  },
];

export function parseRuleJson(ruleJson: string): SmartFolderRuleSpec {
  if (!ruleJson) return {};
  try {
    const parsed = JSON.parse(ruleJson) as SmartFolderRuleSpec;
    return parsed && typeof parsed === 'object' ? parsed : {};
  } catch {
    return {};
  }
}

export function isDynamicRule(rule: SmartFolderRuleSpec): boolean {
  return Boolean(
    rule.maxDurationMinutes ||
      rule.unplayedOnly ||
      rule.downloadedOnly ||
      rule.recentDays ||
      rule.topicFilter?.trim() ||
      rule.languageFilter?.trim()
  );
}

export function evaluateSmartFolder(
  folder: SmartFolder,
  episodes: PodcastEpisode[],
  crossRefs: SmartFolderCrossRef[],
  completedIds: Set<string>,
  downloadedIds: Set<string>
): PodcastEpisode[] {
  const rule = parseRuleJson(folder.ruleJson);
  const linkedFeeds = new Set(
    crossRefs.filter((r) => r.folderId === folder.id).map((r) => r.podcastFeedUrl)
  );
  const nowMs = Date.now();

  return episodes.filter((ep) => {
    if (linkedFeeds.size > 0 && !linkedFeeds.has(ep.feedUrl)) {
      return false;
    }
    if (rule.unplayedOnly && completedIds.has(ep.id)) return false;
    if (rule.downloadedOnly && !downloadedIds.has(ep.id)) return false;
    if (rule.maxDurationMinutes && ep.fullDurationMs > rule.maxDurationMinutes * 60000) {
      return false;
    }
    if (rule.topicFilter?.trim()) {
      const target = rule.topicFilter.trim().toLowerCase();
      if (!ep.topic.toLowerCase().includes(target)) return false;
    }
    if (rule.languageFilter?.trim()) {
      if (ep.language.toUpperCase() !== rule.languageFilter.trim().toUpperCase()) return false;
    }
    if (rule.recentDays && ep.publishedAt) {
      const pubMs = Date.parse(ep.publishedAt);
      if (Number.isFinite(pubMs) && nowMs - pubMs > rule.recentDays * 86400000) {
        return false;
      }
    }
    return true;
  });
}

export function describeRule(rule: SmartFolderRuleSpec): string {
  const parts: string[] = [];
  if (rule.unplayedOnly) parts.push('Não ouvidos');
  if (rule.downloadedOnly) parts.push('Offline');
  if (rule.maxDurationMinutes) parts.push(`≤ ${rule.maxDurationMinutes} min`);
  if (rule.recentDays) parts.push(`Últimos ${rule.recentDays} dias`);
  if (rule.topicFilter) parts.push(rule.topicFilter);
  if (rule.languageFilter) parts.push(rule.languageFilter.toUpperCase());
  return parts.length > 0 ? parts.join(' · ') : 'Todos os episódios ligados';
}
