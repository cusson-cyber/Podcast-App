import type { PodcastChannel, PodcastEpisode } from '../types/models';
import {
  generateDailyBriefing,
  runByokPrompt,
  semanticSearchEpisodes,
} from './byokAiClient';
import { hasAnyByokKey } from './byokVault';
import { searchApplePodcasts } from './itunesSearchService';
import { fetchAndParseRss } from './rssAndProxy';

export interface DailyBriefingData {
  headline: string;
  summaryText: string;
  episodeIds: string[];
  usedAi: boolean;
}

export interface SmartQueuePlanData {
  title: string;
  reasoning: string;
  episodes: PodcastEpisode[];
}

export interface MagicMixPromptCardData {
  id: string;
  title: string;
  subtitle: string;
  badge: string;
  prompt: string;
  assistantQuestion: string;
  useAccentHighlight?: boolean;
}

export interface MagicMixCreatedData {
  mixTitle: string;
  episodes: PodcastEpisode[];
  suggestedShows: PodcastChannel[];
  usedAi: boolean;
}

export interface MagicMixAssistantData {
  answer: string;
  suggestedMixTitle: string;
  suggestedShows: PodcastChannel[];
  suggestedEpisodes: PodcastEpisode[];
}

export const DEFAULT_MAGIC_MIX_CARDS: MagicMixPromptCardData[] = [
  {
    id: 'cooking_french',
    title: 'Cozinha em francês',
    subtitle: 'Vocabulário & gastronomia FR',
    badge: 'FR · Idiomas',
    prompt: 'episodios para aprender a falar sobre cozinha em frances',
    assistantQuestion: 'Episódios para aprender a falar sobre cozinha em francês',
    useAccentHighlight: true,
  },
  {
    id: 'tech_ai',
    title: 'Tecnologia e IA',
    subtitle: 'Software, IA & tendências',
    badge: 'PT/EN · Tech',
    prompt: 'Tecnologia, inteligência artificial e engenharia de software',
    assistantQuestion: 'Sugere episódios atuais sobre Tecnologia e IA',
  },
  {
    id: 'travel_culture',
    title: 'Viagens e Cultura',
    subtitle: 'Roteiros, cidades e arte',
    badge: 'PT/FR · Cultura',
    prompt: 'Viagens, cidades e cultura internacional',
    assistantQuestion: 'Quais os melhores episódios de Viagens e Cultura?',
  },
  {
    id: 'space_exploration',
    title: 'Exploração Espacial',
    subtitle: 'Astronomia, cosmos e ciência',
    badge: 'EN/PT · Ciência',
    prompt: 'Exploração espacial, astronomia e ciência',
    assistantQuestion: 'Recomenda episódios sobre Exploração Espacial',
    useAccentHighlight: true,
  },
  {
    id: 'portugal_history',
    title: 'História de Portugal',
    subtitle: 'Crónicas, património e factos',
    badge: 'PT · História',
    prompt: 'História de Portugal, sociedade e cultura lusófona',
    assistantQuestion: 'Sugere podcasts imperdíveis de História de Portugal',
  },
  {
    id: 'finance_business',
    title: 'Finanças & Negócios',
    subtitle: 'Gestão, carreira e mercados',
    badge: 'PT/EN · Negócios',
    prompt: 'Finanças pessoais, empreendedorismo e negócios',
    assistantQuestion: 'Sugere episódios práticos de Finanças e Negócios',
  },
];

export function isMorningBriefingWindow(): boolean {
  const hour = new Date().getHours();
  return hour >= 5 && hour <= 11;
}

export function buildDynamicMagicMixCards(
  channels: PodcastChannel[],
  episodes: PodcastEpisode[]
): MagicMixPromptCardData[] {
  const topics = Array.from(
    new Set(
      [...channels.map((c) => c.category), ...episodes.map((e) => e.topic)]
        .map((t) => t.trim())
        .filter((t) => t.length > 2)
    )
  ).slice(0, 2);

  const dynamic: MagicMixPromptCardData[] = topics.map((topic, idx) => ({
    id: `dyn_${idx}_${topic.toLowerCase().replace(/[^a-z0-9]/g, '')}`,
    title: topic,
    subtitle: 'Dos seus canais subscritos',
    badge: 'Biblioteca',
    prompt: `${topic} episódios recentes e destaques`,
    assistantQuestion: `Recomenda os melhores episódios recentes sobre ${topic}`,
    useAccentHighlight: idx === 0,
  }));

  return [...dynamic, ...DEFAULT_MAGIC_MIX_CARDS].slice(0, 7);
}

export async function generateDailyBriefingData(
  subscribedEpisodes: PodcastEpisode[],
  fallbackEpisodes: PodcastEpisode[]
): Promise<DailyBriefingData> {
  const pool = (subscribedEpisodes.length > 0 ? subscribedEpisodes : fallbackEpisodes).slice(0, 6);
  if (pool.length === 0) {
    return {
      headline: 'Resumo da Manhã',
      summaryText:
        'Subscreva os seus podcasts favoritos na aba Descobrir para receber um resumo diário personalizado dos novos episódios.',
      episodeIds: [],
      usedAi: false,
    };
  }

  if (hasAnyByokKey()) {
    try {
      const text = await generateDailyBriefing(pool);
      return {
        headline: 'Resumo da Manhã (IA)',
        summaryText: text,
        episodeIds: pool.map((e) => e.id),
        usedAi: true,
      };
    } catch {
      // Fallback gracefully to local briefing summary below
    }
  }

  const lines = pool.slice(0, 4).map((ep, i) => {
    const dur = ep.fullDuration ? ` (${ep.fullDuration})` : '';
    return `${i + 1}. ${ep.title} — ${ep.creatorName}${dur}`;
  });
  return {
    headline: isMorningBriefingWindow() ? 'Resumo da Manhã' : 'Destaques da Biblioteca',
    summaryText: `Selecionámos ${lines.length} episódio(s) recentes para o seu dia:\n${lines.join('\n')}`,
    episodeIds: pool.map((e) => e.id),
    usedAi: false,
  };
}

function parseTargetMinutes(prompt: string): number {
  const match = prompt.match(/(\d+)\s*(?:min|minutos?|m\b)/i);
  if (!match) return 30;
  const val = Number(match[1]);
  return Number.isFinite(val) ? Math.max(10, Math.min(180, val)) : 30;
}

export async function buildSmartQueuePlan(
  prompt: string,
  episodes: PodcastEpisode[],
  completedIds: Set<string>
): Promise<SmartQueuePlanData> {
  const targetMin = parseTargetMinutes(prompt);
  const targetMs = targetMin * 60_000;
  const uncompleted = episodes.filter((ep) => !completedIds.has(ep.id));
  const pool = uncompleted.length > 0 ? uncompleted : episodes;

  let ordered = pool;
  let reasoning = `Fila organizada localmente para ~${targetMin} minutos com base na sua biblioteca.`;

  if (hasAnyByokKey() && pool.length > 0) {
    try {
      const semantic = await semanticSearchEpisodes(prompt, pool);
      if (semantic.length > 0) {
        const byId = new Map(pool.map((e) => [e.id, e]));
        const matched = semantic
          .map((s) => byId.get(s.episodeId))
          .filter((e): e is PodcastEpisode => Boolean(e));
        const usedIds = new Set(matched.map((e) => e.id));
        ordered = [...matched, ...pool.filter((e) => !usedIds.has(e.id))];
        reasoning = semantic[0]?.reason || `Curadoria IA alinhada ao tema "${prompt}".`;
      }
    } catch {
      // Fallback to local keyword scoring
    }
  } else {
    const tokens = prompt
      .toLowerCase()
      .split(/\s+/)
      .filter((t) => t.length > 2 && !/^\d+$/.test(t) && t !== 'min');
    if (tokens.length > 0) {
      ordered = [...pool].sort((a, b) => {
        const hayA = `${a.title} ${a.topic} ${a.creatorName} ${a.description}`.toLowerCase();
        const hayB = `${b.title} ${b.topic} ${b.creatorName} ${b.description}`.toLowerCase();
        const scoreA = tokens.reduce((acc, t) => acc + (hayA.includes(t) ? 2 : 0), 0);
        const scoreB = tokens.reduce((acc, t) => acc + (hayB.includes(t) ? 2 : 0), 0);
        return scoreB - scoreA;
      });
    }
  }

  const picked: PodcastEpisode[] = [];
  let accMs = 0;
  for (const ep of ordered) {
    const dur = ep.fullDurationMs > 0 ? ep.fullDurationMs : 20 * 60_000;
    if (picked.length > 0 && accMs + dur > targetMs + 10 * 60_000) continue;
    picked.push(ep);
    accMs += dur;
    if (accMs >= targetMs || picked.length >= 8) break;
  }

  return {
    title: `Fila Inteligente · ${Math.max(1, Math.round(accMs / 60_000))} min`,
    reasoning,
    episodes: picked,
  };
}

async function discoverAppleEpisodes(query: string): Promise<{
  shows: PodcastChannel[];
  episodes: PodcastEpisode[];
}> {
  try {
    const shows = await searchApplePodcasts(query, 'PT', 6);
    const topShows = shows.slice(0, 3);
    const parsedLists = await Promise.allSettled(
      topShows.map((ch) => fetchAndParseRss(ch.feedUrl, { country: ch.country, category: ch.category }))
    );
    const episodes: PodcastEpisode[] = [];
    for (const res of parsedLists) {
      if (res.status === 'fulfilled') {
        episodes.push(...res.value.episodes.slice(0, 3));
      }
    }
    return { shows, episodes };
  } catch {
    return { shows: [], episodes: [] };
  }
}

export async function createMagicMixWithDiscovery(
  prompt: string,
  localEpisodes: PodcastEpisode[]
): Promise<MagicMixCreatedData> {
  const cleanPrompt = prompt.trim() || 'Destaques e tecnologia';
  const usedAi = hasAnyByokKey();

  const [appleRes, aiPicked] = await Promise.all([
    discoverAppleEpisodes(cleanPrompt),
    usedAi && localEpisodes.length > 0
      ? semanticSearchEpisodes(cleanPrompt, localEpisodes).catch(() => [])
      : Promise.resolve([]),
  ]);

  const byId = new Map(localEpisodes.map((e) => [e.id, e]));
  const aiEps = aiPicked
    .map((r) => byId.get(r.episodeId))
    .filter((e): e is PodcastEpisode => Boolean(e));

  const tokens = cleanPrompt.toLowerCase().split(/\s+/).filter((t) => t.length > 2);
  const localScored = [...localEpisodes]
    .map((ep) => {
      const hay = `${ep.title} ${ep.topic} ${ep.creatorName} ${ep.description}`.toLowerCase();
      const score = tokens.reduce((acc, t) => acc + (hay.includes(t) ? 2 : 0), 0);
      return { ep, score };
    })
    .sort((a, b) => b.score - a.score)
    .filter((x) => x.score > 0)
    .map((x) => x.ep);

  const combinedMap = new Map<string, PodcastEpisode>();
  [...aiEps, ...appleRes.episodes, ...localScored, ...localEpisodes].forEach((ep) => {
    if (!combinedMap.has(ep.id)) combinedMap.set(ep.id, ep);
  });

  return {
    mixTitle: cleanPrompt.length > 42 ? `${cleanPrompt.slice(0, 40)}…` : cleanPrompt,
    episodes: Array.from(combinedMap.values()).slice(0, 8),
    suggestedShows: appleRes.shows.slice(0, 6),
    usedAi,
  };
}

export async function askMagicMixAssistant(
  question: string,
  libraryHint: string,
  localEpisodes: PodcastEpisode[]
): Promise<MagicMixAssistantData> {
  const cleanQ = question.trim();
  const appleRes = await discoverAppleEpisodes(cleanQ);
  const candidateEps = [...appleRes.episodes, ...localEpisodes].slice(0, 12);

  let answer = '';
  if (hasAnyByokKey()) {
    const context = candidateEps
      .map((e) => `- ${e.title} (${e.creatorName}, ${e.topic})`)
      .join('\n');
    answer = await runByokPrompt(
      'És o Assistente de Podcasts da LydraCast. Responde em português de forma clara, recomendando programas e episódios concretos com base no contexto.',
      `Pedido: ${cleanQ}\n\nBiblioteca do utilizador: ${libraryHint}\n\nEpisódios encontrados:\n${context}`
    );
  } else {
    answer = `Encontrámos ${appleRes.shows.length} programa(s) e ${candidateEps.length} episódio(s) relacionados com "${cleanQ}".`;
  }

  return {
    answer,
    suggestedMixTitle: cleanQ.length > 36 ? cleanQ.slice(0, 36) : cleanQ,
    suggestedShows: appleRes.shows.slice(0, 6),
    suggestedEpisodes: candidateEps.slice(0, 8),
  };
}
