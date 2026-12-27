import { useEffect, useState, type FormEvent } from 'react';
import { ArrowLeft, Hand, Mic, MicOff, Plus, Send, Users } from 'lucide-react';
import { useAppState } from '../services/appState';
import { isFirebaseConfigured, signInWithGoogle } from '../services/firebaseClient';
import {
  createLiveRoom,
  endLiveRoom,
  joinLiveRoom,
  leaveLiveRoom,
  promoteParticipant,
  sendLiveMessage,
  subscribeActiveLiveRooms,
  subscribeLiveRoomMessages,
  subscribeLiveRoomParticipants,
  updateMyParticipant,
} from '../services/liveRoomsService';
import type { LiveMessageDoc, LiveParticipantDoc, LiveRoomDoc } from '../types/models';

export function LiveRoomsHubView({ onOpenRoom }: { onOpenRoom: (roomId: string) => void }) {
  const { user, showToast } = useAppState();
  const [rooms, setRooms] = useState<LiveRoomDoc[]>([]);
  const [title, setTitle] = useState('');
  const [category, setCategory] = useState('Notícias');
  const [creating, setCreating] = useState(false);

  useEffect(() => {
    if (!user || !isFirebaseConfigured) {
      setRooms([]);
      return undefined;
    }
    return subscribeActiveLiveRooms(setRooms, (err) => {
      showToast(err.message || 'Erro ao carregar salas ao vivo.');
    });
  }, [showToast, user]);

  const handleCreate = async (e: FormEvent) => {
    e.preventDefault();
    if (!title.trim()) return;
    setCreating(true);
    try {
      const id = await createLiveRoom({ title, category, contentType: 'voice' });
      setTitle('');
      onOpenRoom(id);
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Falha ao criar sala.');
    } finally {
      setCreating(false);
    }
  };

  if (!user) {
    return (
      <div>
        <h1 className="page-title" style={{ marginBottom: 14 }}>Live Rooms</h1>
        <div className="card" style={{ display: 'grid', gap: 12, textAlign: 'center', padding: 28 }}>
          <p style={{ margin: 0, fontSize: 14, color: 'var(--text-secondary)' }}>
            Inicie sessão com Google para criar ou entrar nas mesmas salas ao vivo em tempo real do app Android.
          </p>
          {isFirebaseConfigured && (
            <button
              type="button"
              className="btn-primary"
              style={{ justifySelf: 'center' }}
              onClick={() => signInWithGoogle().catch(() => showToast('Falha no login Google.'))}
            >
              Entrar com Google
            </button>
          )}
        </div>
      </div>
    );
  }

  return (
    <div>
      <header className="page-header">
        <div>
          <h1 className="page-title">Live Rooms</h1>
          <p className="page-subtitle">
            <span className="live-dot" aria-hidden="true" /> {rooms.length} sala(s) em direto no Firestore
          </p>
        </div>
      </header>

      <form onSubmit={handleCreate} className="card" style={{ display: 'grid', gap: 10, marginBottom: 16 }}>
        <div style={{ fontWeight: 700, fontSize: 13 }}>Criar nova sala ao vivo</div>
        <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
          <input
            className="input-field"
            style={{ flex: 1, minWidth: 180 }}
            value={title}
            onChange={(e) => setTitle(e.target.value)}
            placeholder="Tema da conversa ao vivo..."
          />
          <input
            className="input-field"
            style={{ width: 130 }}
            value={category}
            onChange={(e) => setCategory(e.target.value)}
            placeholder="Categoria"
          />
          <button type="submit" className="btn-primary" disabled={creating}>
            <Plus size={18} /> Criar
          </button>
        </div>
      </form>

      {rooms.length === 0 ? (
        <div className="card" style={{ textAlign: 'center', padding: 26, color: 'var(--text-secondary)', fontSize: 13 }}>
          Nenhuma sala ao vivo ativa neste momento. Crie a primeira acima!
        </div>
      ) : (
        <div style={{ display: 'grid', gap: 10 }}>
          {rooms.map((room) => (
            <article
              key={room.id}
              className="card card-interactive"
              style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', cursor: 'pointer' }}
              onClick={() => onOpenRoom(room.id)}
            >
              <div>
                <div style={{ display: 'flex', alignItems: 'center', gap: 6, fontSize: 11, fontWeight: 800, color: 'var(--live-red)' }}>
                  <span className="live-dot" aria-hidden="true" /> {room.category}
                </div>
                <div style={{ fontSize: 16, fontWeight: 800, marginTop: 2 }}>{room.title}</div>
                <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>Anfitrião: {room.hostName}</div>
              </div>
              <span className="btn-secondary">Entrar</span>
            </article>
          ))}
        </div>
      )}
    </div>
  );
}

export function LiveRoomView({ roomId, onBack }: { roomId: string; onBack: () => void }) {
  const { user, showToast } = useAppState();
  const [participants, setParticipants] = useState<LiveParticipantDoc[]>([]);
  const [messages, setMessages] = useState<LiveMessageDoc[]>([]);
  const [draftMsg, setDraftMsg] = useState('');

  const me = participants.find((p) => p.userId === user?.uid);
  const isHost = me?.role === 'HOST';

  useEffect(() => {
    if (!user) return undefined;
    joinLiveRoom(roomId, false).catch(() => undefined);
    const unsubP = subscribeLiveRoomParticipants(roomId, setParticipants);
    const unsubM = subscribeLiveRoomMessages(roomId, setMessages);
    return () => {
      unsubP();
      unsubM();
      leaveLiveRoom(roomId).catch(() => undefined);
    };
  }, [roomId, user]);

  const handleSend = async (e: FormEvent) => {
    e.preventDefault();
    if (!draftMsg.trim()) return;
    try {
      await sendLiveMessage(roomId, draftMsg);
      setDraftMsg('');
    } catch {
      showToast('Falha ao enviar mensagem.');
    }
  };

  return (
    <div style={{ display: 'grid', gap: 14 }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
        <button type="button" className="icon-btn-uniform" onClick={onBack} aria-label="Sair da sala">
          <ArrowLeft size={20} />
        </button>
        <div style={{ display: 'flex', alignItems: 'center', gap: 6, fontSize: 13, fontWeight: 700 }}>
          <Users size={16} /> {participants.length} na sala
        </div>
        {isHost && (
          <button
            type="button"
            className="btn-secondary"
            style={{ color: 'var(--live-red)' }}
            onClick={async () => {
              await endLiveRoom(roomId);
              onBack();
            }}
          >
            Encerrar
          </button>
        )}
      </div>

      {/* Participants */}
      <section className="card" style={{ display: 'grid', gap: 10 }}>
        <h2 className="section-title">Participantes</h2>
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(150px, 1fr))', gap: 8 }}>
          {participants.map((p) => (
            <div key={p.userId} style={{ border: '1px solid var(--outline)', borderRadius: 'var(--radius-sm)', padding: 10, display: 'grid', gap: 4 }}>
              <div style={{ fontSize: 13, fontWeight: 700 }} className="truncate-1">{p.displayName}</div>
              <div style={{ fontSize: 11, color: p.role === 'HOST' ? 'var(--primary)' : 'var(--text-secondary)' }}>
                {p.role} {p.handRaised ? '· Mão levantada' : ''} {p.muted ? '· Mudo' : ''}
              </div>
              {isHost && p.userId !== user?.uid && (
                <button
                  type="button"
                  className="chip"
                  style={{ minHeight: 36, fontSize: 11 }}
                  onClick={() =>
                    promoteParticipant(roomId, p.userId, p.role === 'SPEAKER' ? 'LISTENER' : 'SPEAKER')
                  }
                >
                  {p.role === 'SPEAKER' ? 'Tornar ouvinte' : 'Permitir falar'}
                </button>
              )}
            </div>
          ))}
        </div>

        <div style={{ display: 'flex', gap: 8 }}>
          <button
            type="button"
            className="btn-secondary"
            onClick={() => updateMyParticipant(roomId, { muted: !(me?.muted ?? true) })}
          >
            {me?.muted ? <><MicOff size={16} /> Ativar mic</> : <><Mic size={16} /> Silenciar</>}
          </button>
          <button
            type="button"
            className={`btn-secondary${me?.handRaised ? ' selected' : ''}`}
            onClick={() => updateMyParticipant(roomId, { handRaised: !(me?.handRaised ?? false) })}
          >
            <Hand size={16} /> {me?.handRaised ? 'Baixar mão' : 'Pedir palavra'}
          </button>
        </div>
      </section>

      {/* Real-time Chat */}
      <section className="card" style={{ display: 'grid', gap: 10 }}>
        <h2 className="section-title">Chat em Tempo Real</h2>
        <div style={{ display: 'grid', gap: 6, maxHeight: 280, overflowY: 'auto' }}>
          {messages.length === 0 ? (
            <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>Sem mensagens ainda.</div>
          ) : (
            messages.map((m) => (
              <div key={m.id} style={{ fontSize: 13, lineHeight: 1.4 }}>
                <strong style={{ color: 'var(--primary)' }}>{m.senderName}:</strong> {m.message}
              </div>
            ))
          )}
        </div>
        <form onSubmit={handleSend} style={{ display: 'flex', gap: 8 }}>
          <input className="input-field" value={draftMsg} onChange={(e) => setDraftMsg(e.target.value)} placeholder="Escrever mensagem..." />
          <button type="submit" className="btn-primary" aria-label="Enviar">
            <Send size={18} />
          </button>
        </form>
      </section>
    </div>
  );
}
