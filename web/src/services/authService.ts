import { initializeApp, type FirebaseApp } from 'firebase/app';
import {
  browserLocalPersistence,
  getAuth,
  getRedirectResult,
  GoogleAuthProvider,
  onAuthStateChanged,
  setPersistence,
  signInWithPopup,
  signInWithRedirect,
  signOut,
  type Auth,
  type User,
} from 'firebase/auth';
import { getFirestore, type Firestore } from 'firebase/firestore';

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

export const firebaseDatabaseId =
  runtimeCfg.databaseId || import.meta.env.VITE_FIREBASE_DATABASE_ID || DEFAULT_DB_ID;

export const isFirebaseConfigured = Boolean(
  firebaseConfig.apiKey && firebaseConfig.projectId && firebaseConfig.appId
);

let appInstance: FirebaseApp | null = null;
let authInstance: Auth | null = null;
let dbInstance: Firestore | null = null;
let persistenceReady = false;

export function ensureFirebase(): { auth: Auth; db: Firestore } | null {
  if (!isFirebaseConfigured) return null;
  if (!appInstance) {
    appInstance = initializeApp(firebaseConfig);
    authInstance = getAuth(appInstance);
    dbInstance = getFirestore(appInstance, firebaseDatabaseId);
    if (!persistenceReady && typeof window !== 'undefined') {
      persistenceReady = true;
      setPersistence(authInstance, browserLocalPersistence).catch(() => {
        // Fallback to default persistence if browser blocks IndexedDB/localStorage.
      });
    }
  }
  return { auth: authInstance!, db: dbInstance! };
}

export function getFirebaseDb(): Firestore | null {
  return ensureFirebase()?.db ?? null;
}

export function getFirebaseAuth(): Auth | null {
  return ensureFirebase()?.auth ?? null;
}

function isIosSafariOrStandalonePwa(): boolean {
  if (typeof window === 'undefined' || typeof navigator === 'undefined') return false;
  const ua = navigator.userAgent || '';
  const isIos = /iPad|iPhone|iPod/.test(ua);
  const isSafari = /Safari/.test(ua) && !/CriOS|FxiOS|EdgiOS/.test(ua);
  const standalone =
    window.matchMedia?.('(display-mode: standalone)').matches ||
    Boolean((navigator as { standalone?: boolean }).standalone);
  return (isIos && isSafari) || (isIos && standalone);
}

export function formatAuthError(err: unknown): string {
  const code =
    err && typeof err === 'object' && 'code' in err ? String((err as { code: unknown }).code) : '';
  const host = typeof window !== 'undefined' ? window.location.hostname : 'este domínio';

  switch (code) {
    case 'auth/unauthorized-domain':
      return `Domínio não autorizado (${host}). Adicione-o em Firebase Console → Authentication → Settings → Authorized domains.`;
    case 'auth/popup-blocked':
      return 'O popup de login foi bloqueado pelo navegador. Permita popups ou tente novamente.';
    case 'auth/popup-closed-by-user':
    case 'auth/cancelled-popup-request':
      return 'Login Google cancelado.';
    case 'auth/network-request-failed':
      return 'Sem ligação à rede para autenticar. Verifique a sua internet.';
    case 'auth/configuration-not-found':
    case 'auth/invalid-api-key':
      return 'Configuração Firebase Auth incompleta. Verifique VITE_FIREBASE_AUTH_DOMAIN e VITE_FIREBASE_API_KEY.';
    case 'auth/operation-not-allowed':
      return 'Google Sign-In não está ativado no Firebase Console (Authentication → Sign-in method).';
    case 'auth/missing-initial-state':
      return 'O navegador bloqueou o estado de sessão no redirecionamento. Desative a prevenção de rastreamento ou abra fora do modo privado.';
    default:
      if (err instanceof Error && err.message) return err.message;
      return 'Não foi possível iniciar sessão com Google.';
  }
}

export function subscribeAuthUser(callback: (user: User | null) => void): () => void {
  const fb = ensureFirebase();
  if (!fb) {
    callback(null);
    return () => undefined;
  }
  return onAuthStateChanged(fb.auth, callback);
}

export async function completeRedirectSignIn(): Promise<{
  user: User | null;
  error: string | null;
}> {
  const fb = ensureFirebase();
  if (!fb) return { user: null, error: null };
  try {
    const result = await getRedirectResult(fb.auth);
    return { user: result?.user ?? null, error: null };
  } catch (err) {
    return { user: null, error: formatAuthError(err) };
  }
}

export async function signInWithGoogle(): Promise<User | null> {
  const fb = ensureFirebase();
  if (!fb) {
    throw new Error('Sincronização Firebase não configurada neste ambiente (.env).');
  }
  await setPersistence(fb.auth, browserLocalPersistence).catch(() => undefined);

  const provider = new GoogleAuthProvider();
  provider.setCustomParameters({ prompt: 'select_account' });

  if (isIosSafariOrStandalonePwa()) {
    await signInWithRedirect(fb.auth, provider);
    return null;
  }

  try {
    const result = await signInWithPopup(fb.auth, provider);
    return result.user;
  } catch (err) {
    const code =
      err && typeof err === 'object' && 'code' in err ? String((err as { code: unknown }).code) : '';
    if (
      code === 'auth/popup-blocked' ||
      code === 'auth/operation-not-supported-in-this-environment'
    ) {
      await signInWithRedirect(fb.auth, provider);
      return null;
    }
    throw new Error(formatAuthError(err));
  }
}

export async function signOutAccount(): Promise<void> {
  const fb = ensureFirebase();
  if (!fb) return;
  await signOut(fb.auth);
}
