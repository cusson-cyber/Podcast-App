import type {
  ByokProviderEntry,
  EpisodeChapter,
  EpisodeSmartSummary,
  PodcastEpisode,
} from '../types/models';
import { getActiveByokEntry, redactSecrets } from './byokVault';

export class MissingByokKeyError extends Error {
  constructor(
    message = 'Nenhuma chave de IA configurada. Adicione a sua própria chave em Definições → Chaves de IA (BYOK).'
  ) {
    super(message);
    this.name = 'MissingByokKeyError';
  }
}

function requireEntry(override?: ByokProviderEntry): ByokProviderEntry {
  const entry = override ?? getActiveByokEntry();
  if (!entry || !entry.apiKey.trim()) {
    throw new MissingByokKeyError();
  }
  return entry;
}

async function safeErrorMessage(res: Response): Promise<string> {
  try {
    const text = await res.text();
    const cleaned = redactSecrets(text).slice(0, 220);
    return `Erro HTTP ${res.status}: ${cleaned || res.statusText}`;
  } catch {
    return `Erro HTTP ${res.status}`;
  }
}

async function generateText(
  entry: ByokProviderEntry,
  systemPrompt: string,
  userPrompt: string,
  signal?: AbortSignal
): Promise<string> {
  const key = entry.apiKey.trim();
  if (!key) throw new MissingByokKeyError();

  if (entry.provider === 'gemini') {
    const url = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(entry.model)}:generateContent`;
    const res = await fetch(url, {
      method: 'POST',
      signal,
      headers: {
        'Content-Type': 'application/json',
        'x-goog-api-key': key,
      },
      body: JSON.stringify({
        systemInstruction: { parts: [{ text: systemPrompt }] },
        contents: [{ role: 'user', parts: [{ text: userPrompt }] }],
        generationConfig: { temperature: 0.35, maxOutputTokens: 2048 },
      }),
    });
    if (!res.ok) throw new Error(await safeErrorMessage(res));
    const json = (await res.json()) as {
      candidates?: Array<{ content?: { parts?: Array<{ text?: string }> } }>;
    };
    const text = json.candidates?.[0]?.content?.parts?.map((p) => p.text ?? '').join('').trim();
    if (!text) throw new Error('Resposta vazia do Gemini.');
    return text;
  }

  const endpoint =
    entry.provider === 'groq'
      ? 'https://api.groq.com/openai/v1/chat/completions'
      : 'https://api.openai.com/v1/chat/completions';

  const res = await fetch(endpoint, {
    method: 'POST',
    signal,
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${key}`,
    },
    body: JSON.stringify({
      model: entry.model,
      temperature: 0.35,
      messages: [
        { role: 'system', content: systemPrompt },
        { role: 'user', content: userPrompt },
      ],
    }),
  });
  if (!res.ok) throw new Error(await safeErrorMessage(res));
  const json = (await res.json()) as {
    choices?: Array<{ message?: { content?: string } }>;
  };
  const text = json.choices?.[0]?.message?.content?.trim();
  if (!text) throw new Error('Resposta vazia do provedor de IA.');
  return text;
}

function extractJsonBlock<T>(raw: string): T | null {
  const cleaned = raw
    .replace(/```json/gi, '')
    .replace(/```/g, '')
    .trim();
  const startObj = cleaned.indexOf('{');
  const startArr = cleaned.indexOf('[');
  const start =
    startObj === -1 ? startArr : startArr === -1 ? startObj : Math.min(startObj, startArr);
  if (start === -1) return null;
  const slice = cleaned.slice(start);
  try {
    return JSON.parse(slice) as T;
  } catch {
    return null;
  }
}

export async function testByokConnection(entry: ByokProviderEntry): Promise<string> {
  const reply = await generateText(
    entry,
    'Responda apenas com "OK" em uma palavra.',
    'Teste de ligação da LydraCast.'
  );
  return reply.slice(0, 40);
}

export async function runByokPrompt(
  systemPrompt: string,
  userPrompt: string,
  override?: ByokProviderEntry,
  signal?: AbortSignal
): Promise<string> {
  const entry = requireEntry(override);
  return generateText(entry, systemPrompt, userPrompt, signal);
}

export async function generateEpisodeSummary(
  episode: PodcastEpisode,
  contextText: string,
  override?: ByokProviderEntry,
  signal?: AbortSignal
): Promise<EpisodeSmartSummary> {
  const entry = requireEntry(override);
  const system =
    'És um editor de áudio rigoroso. Responde sempre em português e devolve apenas JSON válido no formato {"executiveSummary":"...","keyTakeaways":["...","..."]}. Sem Markdown.';
  const prompt = [
    `Episódio: ${episode.title}`,
    `Criador: ${episode.creatorName}`,
    `Tema: ${episode.topic}`,
    `Conteúdo:\n${contextText.slice(0, 14000)}`,
  ].join('\n\n');

  const raw = await generateText(entry, system, prompt, signal);
  const parsed = extractJsonBlock<{ executiveSummary?: string; keyTakeaways?: string[] }>(raw);
  if (parsed?.executiveSummary) {
    return {
      executiveSummary: parsed.executiveSummary.trim(),
      keyTakeaways: Array.isArray(parsed.keyTakeaways)
        ? parsed.keyTakeaways.filter((t) => typeof t === 'string' && t.trim()).slice(0, 6)
        : [],
      updatedAtMs: Date.now(),
      provider: entry.provider,
    };
  }
  return {
    executiveSummary: raw.slice(0, 900),
    keyTakeaways: [],
    updatedAtMs: Date.now(),
    provider: entry.provider,
  };
}

export async function generateEpisodeAiHook(
  episode: PodcastEpisode,
  override?: ByokProviderEntry,
  signal?: AbortSignal
): Promise<{ hookLine: string; keyPoints: string[]; skipIntroSeconds: number } | null> {
  const entry = requireEntry(override);
  const system =
    'És o curador de descoberta rápida do LydraCast. Responde apenas JSON válido sem Markdown: {"hookLine":"...","keyPoints":["..."],"skipIntroSeconds":45}.';
  const prompt = [
    `Gera em português um gancho curto e direto ("Por que ouvir?") para:`,
    `Título: ${episode.title}`,
    `Canal: ${episode.creatorName}`,
    `Categoria: ${episode.topic}`,
    `Descrição: ${episode.description.slice(0, 700)}`,
  ].join('\n');
  const raw = await generateText(entry, system, prompt, signal);
  const parsed = extractJsonBlock<{
    hookLine?: string;
    keyPoints?: string[];
    skipIntroSeconds?: number;
  }>(raw);
  if (!parsed?.hookLine) return null;
  return {
    hookLine: parsed.hookLine.trim(),
    keyPoints: Array.isArray(parsed.keyPoints)
      ? parsed.keyPoints.filter((k) => typeof k === 'string' && k.trim()).slice(0, 3)
      : [],
    skipIntroSeconds: Math.max(10, Math.min(240, Math.round(Number(parsed.skipIntroSeconds) || 45))),
  };
}

export async function generateEpisodeChapters(
  episode: PodcastEpisode,
  transcriptText: string,
  override?: ByokProviderEntry,
  signal?: AbortSignal
): Promise<EpisodeChapter[]> {
  const entry = requireEntry(override);
  const durationSec = Math.max(60, Math.round(episode.fullDurationMs / 1000) || 1800);
  const system =
    'Gera capítulos de podcast em português. Devolve apenas um array JSON válido: [{"title":"...","startTimeSec":0,"shortSummary":"..."}]. Sem Markdown.';
  const prompt = [
    `Episódio: ${episode.title} (${durationSec}s)`,
    `Base (notas/transcrição):\n${transcriptText.slice(0, 12000)}`,
  ].join('\n\n');

  const raw = await generateText(entry, system, prompt, signal);
  const parsed = extractJsonBlock<Array<{ title?: string; startTimeSec?: number; shortSummary?: string }>>(raw);
  if (!Array.isArray(parsed)) return [];
  return parsed
    .filter((c) => typeof c.title === 'string' && c.title.trim())
    .map((c, idx) => ({
      title: c.title!.trim(),
      startTimeMs: Math.max(0, Math.round((Number(c.startTimeSec) || idx * 180) * 1000)),
      shortSummary: typeof c.shortSummary === 'string' ? c.shortSummary.trim() : undefined,
    }))
    .slice(0, 12);
}

export async function askEpisodeQuestion(
  episode: PodcastEpisode,
  contextText: string,
  question: string,
  override?: ByokProviderEntry,
  signal?: AbortSignal
): Promise<string> {
  const entry = requireEntry(override);
  const system =
    'Responde em português com precisão e clareza com base apenas no contexto fornecido do episódio. Se não houver informação suficiente, diz isso explicitamente.';
  const prompt = `Episódio: ${episode.title} (${episode.creatorName})\n\nContexto:\n${contextText.slice(0, 14000)}\n\nPergunta: ${question}`;
  return generateText(entry, system, prompt, signal);
}

export async function translateText(
  text: string,
  targetLanguage: string,
  override?: ByokProviderEntry,
  signal?: AbortSignal
): Promise<string> {
  const entry = requireEntry(override);
  return generateText(
    entry,
    `Traduz o texto fielmente para ${targetLanguage}. Devolve apenas a tradução.`,
    text.slice(0, 12000),
    signal
  );
}

export async function generateDailyBriefing(
  episodes: PodcastEpisode[],
  override?: ByokProviderEntry,
  signal?: AbortSignal
): Promise<string> {
  const entry = requireEntry(override);
  const digest = episodes.slice(0, 5).map((ep, idx) =>
    `${idx + 1}. ${ep.title} (${ep.creatorName}, ${ep.topic}, ${ep.country}): ${ep.description.slice(0, 260)}`
  ).join('\n');
  return generateText(
    entry,
    'És o editor-chefe de um briefing matinal de podcasts em português. Resume os episódios em secções curtas e claras, indicando por que vale a pena ouvir cada um.',
    `Prepara um Briefing Diário conciso com base nestes episódios:\n\n${digest}`,
    signal
  );
}

export interface SemanticSearchResult {
  episodeId: string;
  score: number;
  reason: string;
}

export async function semanticSearchEpisodes(
  query: string,
  episodes: PodcastEpisode[],
  override?: ByokProviderEntry,
  signal?: AbortSignal
): Promise<SemanticSearchResult[]> {
  const entry = requireEntry(override);
  const catalog = episodes.slice(0, 40).map((ep) => ({
    id: ep.id,
    title: ep.title,
    creator: ep.creatorName,
    topic: ep.topic,
    desc: ep.description.slice(0, 180),
  }));
  const system =
    'Seleciona até 6 episódios mais relevantes para a pesquisa semântica. Devolve apenas JSON: [{"episodeId":"...","score":0.9,"reason":"..."}] em português.';
  const prompt = `Pesquisa: ${query}\n\nCatálogo:\n${JSON.stringify(catalog)}`;
  const raw = await generateText(entry, system, prompt, signal);
  const parsed = extractJsonBlock<SemanticSearchResult[]>(raw);
  if (!Array.isArray(parsed)) return [];
  const validIds = new Set(episodes.map((e) => e.id));
  return parsed
    .filter((r) => validIds.has(r.episodeId))
    .map((r) => ({
      episodeId: r.episodeId,
      score: Math.min(1, Math.max(0, Number(r.score) || 0.7)),
      reason: String(r.reason ?? '').trim(),
    }));
}

function blobToBase64(blob: Blob): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onloadend = () => {
      const result = String(reader.result ?? '');
      const comma = result.indexOf(',');
      resolve(comma >= 0 ? result.slice(comma + 1) : result);
    };
    reader.onerror = () => reject(reader.error ?? new Error('Falha ao ler áudio.'));
    reader.readAsDataURL(blob);
  });
}

export async function transcribeAudioChunk(
  audioBlob: Blob,
  languageHint: string,
  mimeType: string,
  override?: ByokProviderEntry,
  signal?: AbortSignal
): Promise<Array<{ startSec: number; endSec: number; text: string }>> {
  const entry = requireEntry(override);
  const key = entry.apiKey.trim();

  if (entry.provider === 'gemini') {
    const b64 = await blobToBase64(audioBlob);
    const url = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(entry.model)}:generateContent`;
    const res = await fetch(url, {
      method: 'POST',
      signal,
      headers: {
        'Content-Type': 'application/json',
        'x-goog-api-key': key,
      },
      body: JSON.stringify({
        contents: [
          {
            role: 'user',
            parts: [
              {
                text: `Transcreve este segmento de áudio em ${languageHint || 'idioma original'}. Devolve apenas texto contínuo em frases curtas.`,
              },
              { inlineData: { mimeType: mimeType || 'audio/mpeg', data: b64 } },
            ],
          },
        ],
      }),
    });
    if (!res.ok) throw new Error(await safeErrorMessage(res));
    const json = (await res.json()) as {
      candidates?: Array<{ content?: { parts?: Array<{ text?: string }> } }>;
    };
    const text = json.candidates?.[0]?.content?.parts?.map((p) => p.text ?? '').join(' ').trim();
    if (!text) return [];
    const sentences = text.split(/(?<=[.!?])\s+/).filter(Boolean);
    return sentences.map((s, i) => ({ startSec: i * 10, endSec: (i + 1) * 10, text: s }));
  }

  const endpoint =
    entry.provider === 'groq'
      ? 'https://api.groq.com/openai/v1/audio/transcriptions'
      : 'https://api.openai.com/v1/audio/transcriptions';
  const model = entry.provider === 'groq' ? 'whisper-large-v3-turbo' : 'whisper-1';

  const form = new FormData();
  form.append('file', audioBlob, 'chunk.mp3');
  form.append('model', model);
  form.append('response_format', 'verbose_json');
  if (languageHint && languageHint.length === 2) {
    form.append('language', languageHint.toLowerCase());
  }

  const res = await fetch(endpoint, {
    method: 'POST',
    signal,
    headers: { Authorization: `Bearer ${key}` },
    body: form,
  });
  if (!res.ok) throw new Error(await safeErrorMessage(res));
  const json = (await res.json()) as {
    text?: string;
    segments?: Array<{ start: number; end: number; text: string }>;
  };
  if (Array.isArray(json.segments) && json.segments.length > 0) {
    return json.segments
      .filter((s) => s.text && s.text.trim())
      .map((s) => ({ startSec: s.start, endSec: s.end, text: s.text.trim() }));
  }
  if (json.text?.trim()) {
    return [{ startSec: 0, endSec: 60, text: json.text.trim() }];
  }
  return [];
}
