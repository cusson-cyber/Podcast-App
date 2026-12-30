import { useEffect, useState } from 'react';
import { normalizeFeedUrlKey } from './subscriptionMatch';

export interface MutedShowEntry {
  key: string;
  name: string;
  feedUrl: string;
  artworkUrl: string;
  mutedAtMs: number;
}

const STORAGE_KEY = 'lydra_muted_shows_v1';
const MAX_MUTED = 200;

type Listener = () => void;
const listeners = new Set<Listener>();
let loaded = false;
let mutedCache: MutedShowEntry[] = [];
let lastMutedEvent: MutedShowEntry | null = null;
let undoTimer: number | null = null;

function notify() {
  listeners.forEach((fn) => fn());
}

function readFromStorage(): MutedShowEntry[] {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw) as unknown;
    if (!Array.isArray(parsed)) return [];
    return parsed
      .filter((item): item is Partial<MutedShowEntry> => Boolean(item && typeof item === 'object'))
      .map((item) => ({
        key: String(item.key || '').trim(),
        name: String(item.name || '').trim(),
        feedUrl: String(item.feedUrl || '').trim(),
        artworkUrl: String(item.artworkUrl || '').trim(),
        mutedAtMs: Number(item.mutedAtMs) || 0,
      }))
      .filter((item) => item.key.length > 0 && item.name.length > 0);
  } catch {
    return [];
  }
}

function ensureLoaded(): MutedShowEntry[] {
  if (!loaded) {
    loaded = true;
    mutedCache = readFromStorage();
  }
  return mutedCache;
}

function persist(next: MutedShowEntry[]) {
  mutedCache = next;
  try {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(next));
  } catch {
    // Ignore storage quota/privacy errors.
  }
  notify();
}

export function buildMutedShowKey(feedUrl: string, name: string): string {
  const normFeed = normalizeFeedUrlKey(feedUrl);
  if (normFeed) return `feed:${normFeed}`;
  const cleanName = name.trim().toLowerCase();
  return cleanName ? `name:${cleanName}` : '';
}

export function muteShow(input: { name: string; feedUrl?: string; artworkUrl?: string }): MutedShowEntry | null {
  const cleanName = input.name.trim() || 'Canal';
  const feedUrl = (input.feedUrl || '').trim();
  const key = buildMutedShowKey(feedUrl, cleanName);
  if (!key) return null;

  const current = ensureLoaded();
  const entry: MutedShowEntry = {
    key,
    name: cleanName,
    feedUrl,
    artworkUrl: (input.artworkUrl || '').trim(),
    mutedAtMs: Date.now(),
  };
  lastMutedEvent = entry;
  if (undoTimer !== null) window.clearTimeout(undoTimer);
  undoTimer = window.setTimeout(() => {
    lastMutedEvent = null;
    undoTimer = null;
    notify();
  }, 5000);

  persist([entry, ...current.filter((item) => item.key !== key)].slice(0, MAX_MUTED));
  return entry;
}

export function unmuteShow(key: string) {
  const current = ensureLoaded();
  const next = current.filter((item) => item.key !== key);
  if (lastMutedEvent?.key === key) {
    lastMutedEvent = null;
    if (undoTimer !== null) {
      window.clearTimeout(undoTimer);
      undoTimer = null;
    }
  }
  persist(next);
}

export function unmuteAllShows() {
  ensureLoaded();
  lastMutedEvent = null;
  if (undoTimer !== null) {
    window.clearTimeout(undoTimer);
    undoTimer = null;
  }
  persist([]);
}

export function dismissMutedUndo() {
  if (!lastMutedEvent) return;
  lastMutedEvent = null;
  if (undoTimer !== null) {
    window.clearTimeout(undoTimer);
    undoTimer = null;
  }
  notify();
}

export function isShowMuted(feedUrl: string, name: string, mutedList: MutedShowEntry[]): boolean {
  if (mutedList.length === 0) return false;
  const feedKey = normalizeFeedUrlKey(feedUrl);
  const normName = name.trim().toLowerCase();
  return mutedList.some(
    (entry) =>
      (feedKey && entry.key === `feed:${feedKey}`) ||
      (normName && (entry.key === `name:${normName}` || entry.name.trim().toLowerCase() === normName))
  );
}

export function useMutedShows() {
  const [, setVersion] = useState(0);
  useEffect(() => {
    ensureLoaded();
    const onChange = () => setVersion((v) => v + 1);
    listeners.add(onChange);
    return () => {
      listeners.delete(onChange);
    };
  }, []);
  return {
    mutedShows: ensureLoaded(),
    lastMutedEvent,
  };
}
