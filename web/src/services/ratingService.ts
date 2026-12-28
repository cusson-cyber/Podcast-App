import { doc, getDoc, serverTimestamp, setDoc } from 'firebase/firestore';
import type { PodcastChannel } from '../types/models';
import { ensureFirebase } from './authService';
import { getCanonicalPodcastId } from './syncService';

function fnv1aHash(input: string): string {
  let hash = 2166136261;
  for (let i = 0; i < input.length; i += 1) {
    hash ^= input.charCodeAt(i);
    hash = Math.imul(hash, 16777619);
  }
  return (hash >>> 0).toString(36);
}

/**
 * Generates a Firestore-rules-compliant ID matching `^[a-zA-Z0-9_-]{1,128}$`
 * for `podcasts/{podcastId}/ratings/{userId}`.
 */
export function toValidFirestorePodcastId(ch: {
  id?: string;
  feedUrl?: string;
  title?: string;
}): string {
  const canonical = getCanonicalPodcastId(ch);
  const slug = (ch.title || ch.id || 'podcast')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '_')
    .replace(/^_+|_+$/g, '')
    .slice(0, 48);
  const suffix = fnv1aHash(canonical);
  return `pod_${slug || 'show'}_${suffix}`.slice(0, 128);
}

export function getChannelProfileKey(ch: Pick<PodcastChannel, 'id' | 'feedUrl' | 'title'>): string {
  return getCanonicalPodcastId(ch);
}

export async function loadUserPodcastRating(
  channel: PodcastChannel,
  userId: string
): Promise<number | null> {
  const fb = ensureFirebase();
  if (!fb || !userId) return null;
  const podcastId = toValidFirestorePodcastId(channel);
  const snap = await getDoc(doc(fb.db, 'podcasts', podcastId, 'ratings', userId));
  if (!snap.exists()) return null;
  const rating = Number(snap.data()?.rating);
  return Number.isInteger(rating) && rating >= 1 && rating <= 5 ? rating : null;
}

export async function saveUserPodcastRating(
  channel: PodcastChannel,
  userId: string,
  rating: number
): Promise<void> {
  const fb = ensureFirebase();
  if (!fb || !userId) throw new Error('Inicie sessão com Google para avaliar podcasts.');
  const clamped = Math.min(5, Math.max(1, Math.round(rating)));
  const podcastId = toValidFirestorePodcastId(channel);
  await setDoc(
    doc(fb.db, 'podcasts', podcastId, 'ratings', userId),
    {
      userId,
      podcastId,
      rating: clamped,
      timestamp: Date.now(),
      updatedAt: serverTimestamp(),
    },
    { merge: true }
  );
}
