import {
  addDoc,
  collection,
  deleteDoc,
  doc,
  onSnapshot,
  orderBy,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
  type Timestamp,
  type Unsubscribe,
} from 'firebase/firestore';
import type { LiveMessageDoc, LiveParticipantDoc, LiveRoomDoc } from '../types/models';
import { getFirebaseAuth, getFirebaseDb } from './firebaseClient';

function toMs(val: unknown): number {
  if (val && typeof (val as Timestamp).toMillis === 'function') {
    return (val as Timestamp).toMillis();
  }
  return Date.now();
}

export function subscribeActiveLiveRooms(
  onData: (rooms: LiveRoomDoc[]) => void,
  onError?: (err: Error) => void
): Unsubscribe {
  const db = getFirebaseDb();
  if (!db) {
    onData([]);
    return () => undefined;
  }
  const q = query(collection(db, 'live_rooms'), where('status', '==', 'LIVE'));
  return onSnapshot(
    q,
    (snap) => {
      const rooms: LiveRoomDoc[] = [];
      snap.forEach((d) => {
        const data = d.data();
        rooms.push({
          id: d.id,
          hostId: String(data.hostId ?? ''),
          hostName: String(data.hostName ?? 'Anfitrião'),
          title: String(data.title ?? 'Sala ao vivo'),
          category: String(data.category ?? 'Geral'),
          status: data.status === 'ENDED' ? 'ENDED' : 'LIVE',
          contentType:
            data.contentType === 'radio' || data.contentType === 'podcast'
              ? data.contentType
              : 'voice',
          currentContentUrl: data.currentContentUrl ? String(data.currentContentUrl) : null,
          viewerCount: Number(data.viewerCount) || 0,
          createdAtMs: toMs(data.createdAt),
        });
      });
      rooms.sort((a, b) => b.createdAtMs - a.createdAtMs);
      onData(rooms);
    },
    (err) => onError?.(err)
  );
}

export function subscribeLiveRoomParticipants(
  roomId: string,
  onData: (participants: LiveParticipantDoc[]) => void
): Unsubscribe {
  const db = getFirebaseDb();
  if (!db) return () => undefined;
  return onSnapshot(collection(db, 'live_rooms', roomId, 'participants'), (snap) => {
    const list: LiveParticipantDoc[] = [];
    snap.forEach((d) => {
      const data = d.data();
      list.push({
        userId: String(data.userId ?? d.id),
        displayName: String(data.displayName ?? 'Ouvinte'),
        avatarUrl: data.avatarUrl ? String(data.avatarUrl) : null,
        role:
          data.role === 'HOST' || data.role === 'SPEAKER' ? data.role : 'LISTENER',
        handRaised: Boolean(data.handRaised),
        muted: Boolean(data.muted),
      });
    });
    onData(list);
  });
}

export function subscribeLiveRoomMessages(
  roomId: string,
  onData: (messages: LiveMessageDoc[]) => void
): Unsubscribe {
  const db = getFirebaseDb();
  if (!db) return () => undefined;
  const q = query(
    collection(db, 'live_rooms', roomId, 'messages'),
    orderBy('createdAt', 'asc')
  );
  return onSnapshot(q, (snap) => {
    const list: LiveMessageDoc[] = [];
    snap.forEach((d) => {
      const data = d.data();
      list.push({
        id: d.id,
        senderId: String(data.senderId ?? ''),
        senderName: String(data.senderName ?? 'Utilizador'),
        message: String(data.message ?? ''),
        systemMsg: Boolean(data.systemMsg),
        createdAtMs: toMs(data.createdAt),
      });
    });
    onData(list);
  });
}

export function subscribeLiveRoom(
  roomId: string,
  onData: (room: LiveRoomDoc | null) => void
): Unsubscribe {
  const db = getFirebaseDb();
  if (!db) {
    onData(null);
    return () => undefined;
  }
  return onSnapshot(doc(db, 'live_rooms', roomId), (snap) => {
    if (!snap.exists()) {
      onData(null);
      return;
    }
    const data = snap.data();
    onData({
      id: snap.id,
      hostId: String(data.hostId ?? ''),
      hostName: String(data.hostName ?? 'Anfitrião'),
      title: String(data.title ?? 'Sala ao vivo'),
      category: String(data.category ?? 'Geral'),
      status: data.status === 'ENDED' ? 'ENDED' : 'LIVE',
      contentType:
        data.contentType === 'radio' || data.contentType === 'podcast'
          ? data.contentType
          : 'voice',
      currentContentUrl: data.currentContentUrl ? String(data.currentContentUrl) : null,
      viewerCount: Number(data.viewerCount) || 0,
      createdAtMs: toMs(data.createdAt),
    });
  });
}

export async function createLiveRoom(input: {
  title: string;
  category: string;
  contentType: 'radio' | 'podcast' | 'voice';
  currentContentUrl?: string | null;
}): Promise<string> {
  const db = getFirebaseDb();
  const user = getFirebaseAuth()?.currentUser;
  if (!db || !user) throw new Error('Inicie sessão com Google para criar uma sala ao vivo.');

  const trimmedUrl = (input.currentContentUrl || '').trim();
  const payload: Record<string, unknown> = {
    hostId: user.uid,
    hostName: (user.displayName || user.email || 'Anfitrião').slice(0, 80),
    title: input.title.trim().slice(0, 140),
    category: input.category.trim().slice(0, 60) || 'Geral',
    status: 'LIVE',
    contentType: input.contentType,
    viewerCount: 1,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  if (trimmedUrl) payload.currentContentUrl = trimmedUrl.slice(0, 600);

  const ref = await addDoc(collection(db, 'live_rooms'), payload);

  await setDoc(doc(db, 'live_rooms', ref.id, 'participants', user.uid), {
    userId: user.uid,
    displayName: (user.displayName || user.email || 'Anfitrião').slice(0, 80),
    avatarUrl: user.photoURL || null,
    role: 'HOST',
    handRaised: false,
    muted: false,
    joinedAt: serverTimestamp(),
  });
  return ref.id;
}

export async function updateLiveRoomContentUrl(
  roomId: string,
  currentContentUrl: string | null
): Promise<void> {
  const db = getFirebaseDb();
  if (!db) return;
  const clean = (currentContentUrl || '').trim();
  await updateDoc(doc(db, 'live_rooms', roomId), {
    currentContentUrl: clean ? clean.slice(0, 600) : null,
    updatedAt: serverTimestamp(),
  });
}

export async function joinLiveRoom(roomId: string, isHost: boolean): Promise<void> {
  const db = getFirebaseDb();
  const user = getFirebaseAuth()?.currentUser;
  if (!db || !user) throw new Error('Inicie sessão com Google para entrar na sala.');

  await setDoc(doc(db, 'live_rooms', roomId, 'participants', user.uid), {
    userId: user.uid,
    displayName: (user.displayName || user.email || 'Ouvinte').slice(0, 80),
    avatarUrl: user.photoURL || null,
    role: isHost ? 'HOST' : 'LISTENER',
    handRaised: false,
    muted: !isHost,
    joinedAt: serverTimestamp(),
  });
}

export async function leaveLiveRoom(roomId: string): Promise<void> {
  const db = getFirebaseDb();
  const user = getFirebaseAuth()?.currentUser;
  if (!db || !user) return;
  await deleteDoc(doc(db, 'live_rooms', roomId, 'participants', user.uid));
}

export async function updateMyParticipant(
  roomId: string,
  patch: { handRaised?: boolean; muted?: boolean }
): Promise<void> {
  const db = getFirebaseDb();
  const user = getFirebaseAuth()?.currentUser;
  if (!db || !user) return;
  await updateDoc(doc(db, 'live_rooms', roomId, 'participants', user.uid), patch);
}

export async function promoteParticipant(
  roomId: string,
  targetUserId: string,
  role: 'SPEAKER' | 'LISTENER'
): Promise<void> {
  const db = getFirebaseDb();
  if (!db) return;
  await updateDoc(doc(db, 'live_rooms', roomId, 'participants', targetUserId), {
    role,
    handRaised: false,
    muted: role === 'LISTENER',
  });
}

export async function sendLiveMessage(roomId: string, message: string): Promise<void> {
  const db = getFirebaseDb();
  const user = getFirebaseAuth()?.currentUser;
  const text = message.trim();
  if (!db || !user || !text) return;
  await addDoc(collection(db, 'live_rooms', roomId, 'messages'), {
    senderId: user.uid,
    senderName: (user.displayName || user.email || 'Ouvinte').slice(0, 80),
    message: text.slice(0, 500),
    systemMsg: false,
    createdAt: serverTimestamp(),
  });
}

export async function endLiveRoom(roomId: string): Promise<void> {
  const db = getFirebaseDb();
  if (!db) return;
  await updateDoc(doc(db, 'live_rooms', roomId), {
    status: 'ENDED',
    updatedAt: serverTimestamp(),
  });
}
