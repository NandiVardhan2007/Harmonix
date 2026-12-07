import { WebSocketServer, WebSocket } from 'ws';
import crypto from 'node:crypto';

/**
 * Harmonix Native Jam (Listen Together) Server
 *
 * Implements low-latency WebSocket synchronized listening rooms:
 * - Room creation & 6-character room codes
 * - Millisecond-accurate playback action broadcasting
 * - Collaborative queue management
 * - In-room live chat & participant role hierarchy (Host, Co-Host, Listener)
 * - Automatic heartbeat & clean disconnection handling
 */

function generateRoomCode() {
  const chars = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  let code = '';
  for (let i = 0; i < 6; i++) {
    code += chars.charAt(Math.floor(Math.random() * chars.length));
  }
  return code;
}

function sendEnvelope(ws, type, payload = {}) {
  if (ws.readyState === WebSocket.OPEN) {
    ws.send(JSON.stringify({ type, payload }));
  }
}

export function setupJamWebSocket(server) {
  const wss = new WebSocketServer({ server, path: '/ws' });

  // Map<roomCode, Room>
  const rooms = new Map();

  function broadcastToRoom(roomCode, type, payload, excludeWs = null) {
    const room = rooms.get(roomCode);
    if (!room) return;
    const msg = JSON.stringify({ type, payload });
    for (const p of room.participants.values()) {
      if (p.ws !== excludeWs && p.ws.readyState === WebSocket.OPEN) {
        p.ws.send(msg);
      }
    }
  }

  function getParticipantList(room) {
    return Array.from(room.participants.values()).map((p) => ({
      user_id: p.userId,
      name: p.name,
      is_host: p.isHost,
      is_cohost: p.isCoHost,
      joined_at: p.joinedAt,
    }));
  }

  function getSyncStatePayload(room, targetUserId) {
    const target = room.participants.get(targetUserId);
    return {
      room_code: room.code,
      user_id: targetUserId,
      name: target ? target.name : '',
      is_host: target ? target.isHost : false,
      host_id: room.hostId,
      cohost_id: room.coHostId || '',
      room_name: room.name,
      room_mode: room.mode,
      playback: room.playback,
      participants: getParticipantList(room),
      chat_history: room.chatHistory,
    };
  }

  wss.on('connection', (ws) => {
    let currentRoomCode = null;
    let currentUserId = null;
    let isAlive = true;

    ws.on('pong', () => {
      isAlive = true;
    });

    ws.on('message', (data) => {
      try {
        const text = data.toString();
        const envelope = JSON.parse(text);
        const { type, payload } = envelope;

        switch (type) {
          case 'ping': {
            sendEnvelope(ws, 'pong', {});
            break;
          }

          case 'create_room': {
            let code;
            do {
              code = generateRoomCode();
            } while (rooms.has(code));

            currentUserId = crypto.randomUUID();
            currentRoomCode = code;
            const userName = payload?.name?.trim() || 'Host';
            const roomMode = payload?.room_mode || 'collaborative';

            const room = {
              code,
              name: `${userName}'s Jam`,
              mode: roomMode,
              hostId: currentUserId,
              coHostId: null,
              createdAt: Date.now(),
              participants: new Map(),
              playback: {
                current_track: null,
                position_ms: 0,
                server_time_ms: Date.now(),
                is_playing: false,
                queue: [],
              },
              chatHistory: [],
            };

            room.participants.set(currentUserId, {
              userId: currentUserId,
              name: userName,
              isHost: true,
              isCoHost: false,
              joinedAt: Date.now(),
              ws,
            });

            rooms.set(code, room);

            sendEnvelope(ws, 'room_created', {
              room_code: code,
              user_id: currentUserId,
              name: userName,
              is_host: true,
              room_mode: roomMode,
            });

            sendEnvelope(ws, 'sync_state', getSyncStatePayload(room, currentUserId));
            break;
          }

          case 'join_room': {
            const rawCode = payload?.room_code?.trim()?.toUpperCase();
            const room = rooms.get(rawCode);
            if (!room) {
              sendEnvelope(ws, 'error', {
                code: 'ROOM_NOT_FOUND',
                message: `Room ${rawCode} not found or expired.`,
              });
              return;
            }

            currentUserId = crypto.randomUUID();
            currentRoomCode = room.code;
            const userName = payload?.name?.trim() || 'Listener';

            const participant = {
              userId: currentUserId,
              name: userName,
              isHost: false,
              isCoHost: false,
              joinedAt: Date.now(),
              ws,
            };

            room.participants.set(currentUserId, participant);

            // Notify others
            broadcastToRoom(
              room.code,
              'user_joined',
              {
                user_id: currentUserId,
                name: userName,
                is_host: false,
                is_cohost: false,
                joined_at: participant.joinedAt,
              },
              ws
            );

            // Send sync state to joiner
            sendEnvelope(ws, 'sync_state', getSyncStatePayload(room, currentUserId));
            break;
          }

          case 'playback_action': {
            if (!currentRoomCode) return;
            const room = rooms.get(currentRoomCode);
            if (!room) return;

            const p = room.participants.get(currentUserId);
            if (!p) return;

            // In host-only mode, only host and co-host can trigger actions
            if (room.mode === 'host_only' && !p.isHost && !p.isCoHost) {
              sendEnvelope(ws, 'error', {
                code: 'PERMISSION_DENIED',
                message: 'Only the host or co-host can control playback.',
              });
              return;
            }

            const now = Date.now();
            const action = payload.action;
            const track = payload.track || room.playback.current_track;
            const positionMs = Number(payload.position_ms) || 0;
            const isPlaying = payload.is_playing ?? room.playback.is_playing;

            room.playback = {
              ...room.playback,
              current_track: track,
              position_ms: positionMs,
              is_playing: isPlaying,
              server_time_ms: now,
            };

            // Broadcast to other room members
            broadcastToRoom(
              room.code,
              'playback_action',
              {
                action,
                from_user_id: currentUserId,
                track,
                position_ms: positionMs,
                server_time_ms: now,
                is_playing: isPlaying,
                queue: room.playback.queue,
              },
              ws
            );
            break;
          }

          case 'queue_update': {
            if (!currentRoomCode) return;
            const room = rooms.get(currentRoomCode);
            if (!room) return;

            const newQueue = Array.isArray(payload?.queue) ? payload.queue : [];
            room.playback.queue = newQueue;

            broadcastToRoom(room.code, 'queue_updated', {
              queue: newQueue,
              host_id: room.hostId,
            });
            break;
          }

          case 'send_chat': {
            if (!currentRoomCode) return;
            const room = rooms.get(currentRoomCode);
            if (!room) return;

            const p = room.participants.get(currentUserId);
            if (!p) return;

            const chatText = payload?.text?.trim();
            if (!chatText) return;

            const chatMsg = {
              id: crypto.randomUUID(),
              user_id: currentUserId,
              user_name: p.name,
              is_host: p.isHost,
              text: chatText,
              timestamp: Date.now(),
            };

            room.chatHistory.push(chatMsg);
            if (room.chatHistory.length > 100) {
              room.chatHistory.shift();
            }

            broadcastToRoom(room.code, 'chat_message', chatMsg);
            break;
          }

          case 'leave_room': {
            cleanupUser();
            break;
          }
        }
      } catch (err) {
        console.error('[jamServer] Message error:', err?.message || err);
      }
    });

    function cleanupUser() {
      if (!currentRoomCode || !currentUserId) return;
      const room = rooms.get(currentRoomCode);
      if (!room) return;

      const p = room.participants.get(currentUserId);
      room.participants.delete(currentUserId);

      if (room.participants.size === 0) {
        rooms.delete(currentRoomCode);
        currentRoomCode = null;
        currentUserId = null;
        return;
      }

      broadcastToRoom(room.code, 'user_left', {
        user_id: currentUserId,
        name: p ? p.name : '',
        is_host: p ? p.isHost : false,
        total_users: room.participants.size,
      });

      // If host left, elect new host
      if (p && p.isHost) {
        const nextHost = room.participants.values().next().value;
        if (nextHost) {
          nextHost.isHost = true;
          room.hostId = nextHost.userId;
          broadcastToRoom(room.code, 'host_changed', {
            host_id: nextHost.userId,
            host_name: nextHost.name,
          });
        }
      }

      currentRoomCode = null;
      currentUserId = null;
    }

    ws.on('close', () => {
      cleanupUser();
    });

    ws.on('error', () => {
      cleanupUser();
    });
  });

  // Heartbeat interval to prune dead sockets
  const interval = setInterval(() => {
    for (const ws of wss.clients) {
      if (ws.isAlive === false) {
        ws.terminate();
        continue;
      }
      ws.isAlive = false;
      ws.ping();
    }
  }, 30000);

  wss.on('close', () => {
    clearInterval(interval);
  });

  console.log('[jamServer] Harmonix Jam WebSocket server mounted on /ws');
  return wss;
}
