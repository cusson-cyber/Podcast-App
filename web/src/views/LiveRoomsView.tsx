import { useEffect, useState, type FormEvent } from 'react';
import {
  ArrowLeft,
  Hand,
  Link2,
  Mic,
  MicOff,
  Play,
  Plus,
  Radio,
  Send,
  Users,
} from 'lucide-react';
import { useAppState } from '../services/appState';
import { useAudioEngine } from '../services/audioEngine';
import { isFirebaseConfigured, signInWithGoogle } from '../services/firebaseClient';
import {
  createLiveRoom,
  endLiveRoom,
  joinLiveRoom,
  leaveLiveRoom,
  promoteParticipant,
  sendLiveMessage,
  subscribeActiveLiveRooms,
  subscribeLiveRoom,
  subscribeLiveRoomMessages,
  subscribeLiveRoomParticipants,
  updateLiveRoomContentUrl,
  updateMyParticipant,
} from '../services/liveRoomsService';
import { isSafeHttpUrl } from '../services/rssAndProxy';
import type { LiveMessageDoc, LiveParticipantDoc, LiveRoomDoc } from '../types/models';

export function LiveRoomsHubView({ onOpenRoom }: { onOpenRoom: (roomId: string) => void }) {
  const { user, showToast } = useAppState();
  const [rooms, setRooms] = useState<LiveRoomDoc[]>([]);
  const [title, setTitle] = useState('');
  const [category, setCategory] = useState('Notícias');
  const [contentType, setContentType] = useState<'voice' | 'radio' | 'podcast'>('voice');
  const [streamUrl, setStreamUrl] = useState('');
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
    if (streamUrl.trim() && !isSafeHttpUrl(streamUrl.trim())) {
      showToast('Indique um URL HTTP/HTTPS válido para o stream.');
      return;
    }
    setCreating(true);
    try {
      const id = await createLiveRoom({
        title,
        category,
        contentType,
        currentContentUrl: streamUrl.trim() || null,
      });
      setTitle('');
      setStreamUrl('');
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
          <select
            className="input-field"
            style={{ width: 125 }}
            value={contentType}
            onChange={(e) => setContentType(e.target.value as 'voice' | 'radio' | 'podcast')}
            aria-label="Tipo de sala"
          >
            <option value="voice">Voz / Debate</option>
            <option value="podcast">Episódio</option>
            <option value="radio">Rádio</option>
          </select>
        </div>
        <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
          <input
            className="input-field"
            style={{ flex: 1, minWidth: 200 }}
            type="url"
            value={streamUrl}
            onChange={(e) => setStreamUrl(e.target.value)}
            placeholder="URL opcional de áudio/stream para ouvir em grupo (https://...)"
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
              style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', cursor: 'pointer', gap: 10 }}
              onClick={() => onOpenRoom(room.id)}
            >
              <div style={{ minWidth: 0 }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: 6, fontSize: 11, fontWeight: 800, color: 'var(--live-red)' }}>
                  <span className="live-dot" aria-hidden="true" /> {room.category}
                  {room.currentContentUrl ? ' · Com áudio sincronizado' : ''}
                </div>
                <div style={{ fontSize: 16, fontWeight: 800, marginTop: 2 }} className="truncate-1">{room.title}</div>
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
  const { playRadio, playEpisode } = useAudioEngine();
  const [room, setRoom] = useState<LiveRoomDoc | null>(null);
  const [participants, setParticipants] = useState<LiveParticipantDoc[]>([]);
  const [messages, setMessages] = useState<LiveMessageDoc[]>([]);
  const [draftMsg, setDraftMsg] = useState('');
  const [draftStreamUrl, setDraftStreamUrl] = useState('');

  const me = participants.find((p) => p.userId === user?.uid);
  const isHost = me?.role === 'HOST' || (room !== null && room.hostId === user?.uid);

  useEffect(() => {
    if (!user) return undefined;
    joinLiveRoom(roomId, false).catch(() => undefined);
    const unsubR = subscribeLiveRoom(roomId, (next) => {
      setRoom(next);
      if (next?.currentContentUrl) setDraftStreamUrl(next.currentContentUrl);
    });
    const unsubP = subscribeLiveRoomParticipants(roomId, setParticipants);
    const unsubM = subscribeLiveRoomMessages(roomId, setMessages);
    return () => {
      unsubR();
      unsubP();
      unsubM();
      leaveLiveRoom(roomId).catch(() => undefined);
    };
  }, [roomId, user]);

  const handleListenSyncedStream = () => {
    const url = room?.currentContentUrl;
    if (!url || !isSafeHttpUrl(url)) {
      showToast('URL de áudio inválida nesta sala.');
      return;
    }
    if (room?.contentType === 'podcast') {
      playEpisode(
        {
          id: `live_${room.id}`,
          title: room.title,
          description: `Em direto com ${room.hostName}`,
          creatorName: room.hostName,
          creatorAvatar: '/lydracast-icon.jpg',
          channelId: `live_${room.id}`,
          feedUrl: '',
          topic: room.category,
          language: 'PT',
          country: 'Global',
          audioUrl: url,
          fullDuration: 'Ao vivo',
          fullDurationMs: 0,
        },
        0
      ).catch(() => showToast('Stream indisponível neste browser.'));
    } else {
      playRadio({
        id: `live_radio_${room.id}`,
        name: room.title,
        region: room.hostName,
        streamUrl: url,
        imageUrl: '/lydracast-icon.jpg',
        category: room.category,
      });
    }
  };

  const handleUpdateStreamUrl = async (e: FormEvent) => {
    e.preventDefault();
    const clean = draftStreamUrl.trim();
    if (clean && !isSafeHttpUrl(clean)) {
      showToast('URL HTTP/HTTPS inválida.');
      return;
    }
    try {
      await updateLiveRoomContentUrl(roomId, clean || null);
      showToast(clean ? 'Stream da sala atualizado.' : 'Stream removido da sala.');
    } catch {
      showToast('Não foi possível atualizar o stream.');
    }
  };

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
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8 }}>
        <button type="button" className="icon-btn-uniform" onClick={onBack} aria-label="Sair da sala">
          <ArrowLeft size={20} />
        </button>
        <div style={{ textAlign: 'center', minWidth: 0, flex: 1 }}>
          <div style={{ fontSize: 15, fontWeight: 800 }} className="truncate-1">
            {room?.title || 'Sala ao Vivo'}
          </div>
          <div style={{ display: 'inline-flex', alignItems: 'center', gap: 5, fontSize: 12, color: 'var(--text-secondary)' }}>
            <Users size={14} /> {participants.length} na sala
          </div>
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

      {/* Synced Audio Card */}
      {(room?.currentContentUrl || isHost) && (
        <section className="card" style={{ display: 'grid', gap: 10, borderColor: room?.currentContentUrl ? 'var(--primary)' : undefined }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: 8, minWidth: 0 }}>
              <Radio size={18} color="var(--primary)" />
              <div style={{ minWidth: 0 }}>
                <div style={{ fontSize: 13, fontWeight: 800 }}>Áudio Sincronizado da Sala</div>
                <div style={{ fontSize: 11.5, color: 'var(--text-secondary)' }} className="truncate-1">
                  {room?.currentContentUrl || 'Sem stream anexado'}
                </div>
              </div>
            </div>
            {room?.currentContentUrl && (
              <button type="button" className="btn-primary" onClick={handleListenSyncedStream} data-testid="live_room_sync_play_btn">
                <Play size={16} /> Ouvir em Grupo
              </button>
            )}
          </div>
          {isHost && (
            <form onSubmit={handleUpdateStreamUrl} style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
              <input
                className="input-field"
                style={{ flex: 1, minWidth: 180 }}
                type="url"
                value={draftStreamUrl}
                onChange={(e) => setDraftStreamUrl(e.target.value)}
                placeholder="URL de MP3 ou stream para sincronizar..."
              />
              <button type="submit" className="btn-secondary">
                <Link2 size={15} /> Atualizar
              </button>
            </form>
          )}
        </section>
      )}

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
