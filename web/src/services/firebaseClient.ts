import { initializeApp, type FirebaseApp } from 'firebase/app';
import {
  getAuth,
  GoogleAuthProvider,
  onAuthStateChanged,
  signInWithPopup,
  signOut,
  type Auth,
  type User,
} from 'firebase/auth';
import {
  collection,
  doc,
  getDoc,
  getDocs,
  getFirestore,
  setDoc,
  type Firestore,
} from 'firebase/firestore';
import type { PodcastChannel, RadioStation, UserBackupPayload } from '../types/models';
import { isSafeHttpUrl } from './rssAndProxy';

const DEFAULT_DB_ID = 'ai-studio-android-castflow-2cf60e4d-808f-4ed3-9bf3-32aa5a569c2a';

interface RuntimeFirebaseConfig {
  apiKey?: string;
  authDomain?: string;
  projectId?: string;
  storageBucket?: string;
  messagingSenderId?: string;
  appId?: string;
  databaseId?: string;
}

const runtimeCfg: RuntimeFirebaseConfig =
  (typeof window !== 'undefined' &&
    (window as unknown as { __LYDRA_FIREBASE_CONFIG__?: RuntimeFirebaseConfig })
      .__LYDRA_FIREBASE_CONFIG__) ||
  {};

const firebaseConfig = {
  apiKey: runtimeCfg.apiKey || import.meta.env.VITE_FIREBASE_API_KEY || '',
  authDomain: runtimeCfg.authDomain || import.meta.env.VITE_FIREBASE_AUTH_DOMAIN || '',
  projectId: runtimeCfg.projectId || import.meta.env.VITE_FIREBASE_PROJECT_ID || '',
  storageBucket: runtimeCfg.storageBucket || import.meta.env.VITE_FIREBASE_STORAGE_BUCKET || '',
  messagingSenderId:
    runtimeCfg.messagingSenderId || import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID || '',
  appId: runtimeCfg.appId || import.meta.env.VITE_FIREBASE_APP_ID || '',
};

const databaseId =
  runtimeCfg.databaseId || import.meta.env.VITE_FIREBASE_DATABASE_ID || DEFAULT_DB_ID;

export const isFirebaseConfigured = Boolean(
  firebaseConfig.apiKey && firebaseConfig.projectId && firebaseConfig.appId
);

let appInstance: FirebaseApp | null = null;
let authInstance: Auth | null = null;
let dbInstance: Firestore | null = null;

function ensureFirebase(): { auth: Auth; db: Firestore } | null {
  if (!isFirebaseConfigured) return null;
  if (!appInstance) {
    appInstance = initializeApp(firebaseConfig);
    authInstance = getAuth(appInstance);
    dbInstance = getFirestore(appInstance, databaseId);
  }
  return { auth: authInstance!, db: dbInstance! };
}

export function getFirebaseDb(): Firestore | null {
  return ensureFirebase()?.db ?? null;
}

export function getFirebaseAuth(): Auth | null {
  return ensureFirebase()?.auth ?? null;
}

export function subscribeAuthUser(callback: (user: User | null) => void): () => void {
  const fb = ensureFirebase();
  if (!fb) {
    callback(null);
    return () => undefined;
  }
  return onAuthStateChanged(fb.auth, callback);
}

export async function signInWithGoogle(): Promise<User | null> {
  const fb = ensureFirebase();
  if (!fb) throw new Error('Sincronização Firebase não configurada neste ambiente (.env).');
  const provider = new GoogleAuthProvider();
  const result = await signInWithPopup(fb.auth, provider);
  return result.user;
}

export async function signOutAccount(): Promise<void> {
  const fb = ensureFirebase();
  if (!fb) return;
  await signOut(fb.auth);
}

export async function loadUserBackup(uid: string): Promise<Partial<UserBackupPayload> | null> {
  const fb = ensureFirebase();
  if (!fb) return null;
  const snap = await getDoc(doc(fb.db, 'users', uid));
  if (!snap.exists()) return null;
  return snap.data() as Partial<UserBackupPayload>;
}

/**
 * Saves strictly non-secret user preferences, smart folders, stats, and handoff metadata.
 * BYOK AI keys are NEVER accepted or written to Firestore.
 */
export async function saveUserBackup(uid: string, payload: UserBackupPayload): Promise<void> {
  const fb = ensureFirebase();
  if (!fb) return;
  const cleanPayload = {
    subscribedPodcastIds: payload.subscribedPodcastIds,
    subscribedChannels: payload.subscribedChannels,
    episodeProgress: payload.episodeProgress,
    likedEpisodeIds: payload.likedEpisodeIds,
    savedEpisodeIds: payload.savedEpisodeIds,
    historyEpisodeIds: payload.historyEpisodeIds,
    completedEpisodeIds: payload.completedEpisodeIds,
    queue: payload.queue,
    bookmarks: payload.bookmarks,
    smartFolders: payload.smartFolders,
    smartFolderCrossRefs: payload.smartFolderCrossRefs,
    collectionFolders: payload.collectionFolders,
    listeningStats: payload.listeningStats,
    streakDays: Math.trunc(Number(payload.streakDays) || 0),
    lastStreakDateMs: Math.trunc(Number(payload.lastStreakDateMs) || 0),
    activeEpisodeId: payload.activeEpisodeId ?? null,
    lastPlaybackPositionMs:
      payload.lastPlaybackPositionMs != null
        ? Math.trunc(Number(payload.lastPlaybackPositionMs))
        : null,
    activePlaybackUpdatedAt:
      payload.activePlaybackUpdatedAt != null
        ? Math.trunc(Number(payload.activePlaybackUpdatedAt))
        : null,
    themePreference: String(payload.themePreference || 'system').toUpperCase(),
    playbackSpeed: Math.min(4.0, Math.max(0.25, Number(payload.playbackSpeed) || 1.0)),
    skipIntroMs: Math.trunc(Number(payload.skipIntroMs) || 0),
    skipOutroMs: Math.trunc(Number(payload.skipOutroMs) || 0),
    autoPlayNext: Boolean(payload.autoPlayNext),
    lastUpdated: Math.trunc(Number(payload.lastUpdated) || Date.now()),
    lastDeviceId: payload.lastDeviceId,
    lastDeviceName: payload.lastDeviceName,
  };
  await setDoc(doc(fb.db, 'users', uid), cleanPayload, { merge: true });
}

export async function fetchCuratedRadiosFromFirestore(): Promise<RadioStation[]> {
  const fb = ensureFirebase();
  if (!fb) return [];
  try {
    const snap = await getDocs(collection(fb.db, 'curated_radios'));
    const stations: RadioStation[] = [];
    snap.forEach((docSnap) => {
      const d = docSnap.data() as Partial<RadioStation>;
      if (d.name && d.streamUrl && isSafeHttpUrl(d.streamUrl)) {
        stations.push({
          id: docSnap.id,
          name: String(d.name),
          region: String(d.region || 'Internacional'),
          streamUrl: String(d.streamUrl),
          imageUrl: isSafeHttpUrl(d.imageUrl) ? String(d.imageUrl) : '/icon.svg',
          description: d.description ? String(d.description) : undefined,
          category: String(d.category || 'Geral'),
          websiteUrl: isSafeHttpUrl(d.websiteUrl) ? String(d.websiteUrl) : undefined,
        });
      }
    });
    return stations;
  } catch {
    return [];
  }
}

export async function fetchCuratedFeedsFromFirestore(): Promise<PodcastChannel[]> {
  const fb = ensureFirebase();
  if (!fb) return [];
  try {
    const snap = await getDocs(collection(fb.db, 'curated_rss_feeds'));
    const channels: PodcastChannel[] = [];
    snap.forEach((docSnap) => {
      const d = docSnap.data() as Partial<PodcastChannel>;
      if (d.title && d.feedUrl && isSafeHttpUrl(d.feedUrl)) {
        channels.push({
          id: docSnap.id,
          title: String(d.title),
          author: String(d.author || d.title),
          feedUrl: String(d.feedUrl),
          imageUrl: isSafeHttpUrl(d.imageUrl) ? String(d.imageUrl) : '/icon.svg',
          category: String(d.category || 'Notícias'),
          language: String(d.language || 'PT'),
          country: String(d.country || 'Internacional'),
          description: d.description ? String(d.description) : undefined,
        });
      }
    });
    return channels;
  } catch {
    return [];
  }
}
