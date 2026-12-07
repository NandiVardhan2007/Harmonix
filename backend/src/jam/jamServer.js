import { WebSocketServer, WebSocket } from 'ws';
import crypto from 'node:crypto';

/**
 * Harmonix Jam (Listen Together) WebSocket Server (/ws)
 *
 * Implements the full Listen Together JSON protocol:
 * - Room creation & 6-character room codes with session tokens for reconnection
 * - Host-controlled join approval (join_request / approve_join / reject_join)
 * - Real-time playback & queue synchronization (sync_playback / request_sync / sync_state)
 * - Buffer readiness coordination (buffer_ready / buffer_wait / buffer_complete)
 * - Track suggestions, in-room chat, host transfer, kick, and room permissions
 * - Fixed heartbeat ping/pong using ws.isAlive so healthy clients stay connected
 */

const SESSION_GRACE_MS = 10 * 60_000;
const MAX_PAYLOAD_BYTES = 1024 * 1024; // 1MB

function generateRoomCode() {
  const chars = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  const bytes = crypto.randomBytes(6);
  let code = '';
  for (let i = 0; i < 6; i++) {
    code += chars.charAt(bytes[i] % chars.length);
  }
  return code;
}

function sendEnvelope(ws, type, payload = null) {
  if (ws && ws.readyState === WebSocket.OPEN) {
    ws.send(JSON.stringify({ type, payload }));
  }
}

export function setupJamWebSocket(server) {
  const wss = new WebSocketServer({ server, path: '/ws', maxPayload: MAX_PAYLOAD_BYTES });

  // Map<roomCode, Room>
  const rooms = new Map();
  // Map<sessionToken, { roomCode, userId }>
  const sessionsByToken = new Map();

  function broadcastToRoom(room, type, payload, excludeUserId = null) {
    const msg = JSON.stringify({ type, payload });
    for (const p of room.participants.values()) {
      if (p.userId !== excludeUserId && p.ws && p.ws.readyState === WebSocket.OPEN) {
        p.ws.send(msg);
      }
    }
  }

  function effectivePosition(room) {
    if (!room.isPlaying) return room.position;
    const elapsed = Math.max(0, Date.now() - (room.lastUpdate || Date.now()));
    return room.position + elapsed;
  }

  function serializeRoomState(room) {
    return {
      room_code: room.code,
      host_id: room.hostId,
      users: Array.from(room.participants.values()).map((p) => ({
        user_id: p.userId,
        username: p.username,
        is_host: p.userId === room.hostId,
        is_connected: Boolean(p.isConnected),
      })),
      current_track: room.currentTrack || null,
      is_playing: Boolean(room.isPlaying),
      position: effectivePosition(room),
      last_update: Date.now(),
      volume: room.volume ?? 1.0,
      queue: room.queue || [],
      allow_participant_control: Boolean(room.allowParticipantControl),
    };
  }

  function serializeSyncState(room) {
    return {
      current_track: room.currentTrack || null,
      is_playing: Boolean(room.isPlaying),
      position: effectivePosition(room),
      last_update: Date.now(),
      queue: room.queue || [],
      volume: room.volume ?? 1.0,
    };
  }

  function cleanupGraceExpired(room) {
    const now = Date.now();
    for (const [uid, p] of room.participants.entries()) {
      if (!p.isConnected && p.disconnectedAt && now - p.disconnectedAt > SESSION_GRACE_MS) {
        room.participants.delete(uid);
        if (p.sessionToken) sessionsByToken.delete(p.sessionToken);
      }
    }
    if (room.participants.size === 0) {
      for (const pending of room.pendingJoins.values()) {
        sendEnvelope(pending.ws, 'join_rejected', { reason: 'Room closed.' });
      }
      rooms.delete(room.code);
      return true;
    }
    return false;
  }

  function electNextHost(room) {
    const nextHost =
      Array.from(room.participants.values()).find((p) => p.isConnected) ||
      room.participants.values().next().value;
    if (!nextHost) return null;
    room.hostId = nextHost.userId;
    broadcastToRoom(room, 'host_changed', {
      new_host_id: nextHost.userId,
      new_host_name: nextHost.username,
    });
    return nextHost;
  }

  wss.on('connection', (ws) => {
    let currentRoomCode = null;
    let currentUserId = null;
    ws.isAlive = true;

    ws.on('pong', () => {
      ws.isAlive = true;
    });

    function removeParticipantExplicitly(room, userId) {
      const p = room.participants.get(userId);
      if (!p) return;
      room.participants.delete(userId);
      if (p.sessionToken) sessionsByToken.delete(p.sessionToken);

      if (room.participants.size === 0) {
        for (const pending of room.pendingJoins.values()) {
          sendEnvelope(pending.ws, 'join_rejected', { reason: 'Host closed the room.' });
        }
        rooms.delete(room.code);
        return;
      }

      broadcastToRoom(room, 'user_left', {
        user_id: userId,
        username: p.username,
      });

      if (room.hostId === userId) {
        electNextHost(room);
      }
    }

    ws.on('message', (data) => {
      try {
        const text = data.toString();
        const envelope = JSON.parse(text);
        const type = envelope?.type;
        const payload = envelope?.payload || {};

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
            const sessionToken = crypto.randomBytes(24).toString('hex');
            const username = String(payload.username || payload.name || 'Host').trim().slice(0, 40) || 'Host';

            const room = {
              code,
              hostId: currentUserId,
              createdAt: Date.now(),
              currentTrack: null,
              isPlaying: false,
              position: 0,
              lastUpdate: Date.now(),
              volume: 1.0,
              queue: [],
              allowParticipantControl: false,
              participants: new Map(),
              pendingJoins: new Map(),
              suggestions: new Map(),
              buffering: new Set(),
            };

            room.participants.set(currentUserId, {
              userId: currentUserId,
              username,
              sessionToken,
              isConnected: true,
              disconnectedAt: null,
              ws,
            });

            rooms.set(code, room);
            sessionsByToken.set(sessionToken, { roomCode: code, userId: currentUserId });

            sendEnvelope(ws, 'room_created', {
              room_code: code,
              user_id: currentUserId,
              session_token: sessionToken,
            });
            break;
          }

          case 'join_room': {
            const rawCode = String(payload.room_code || '').trim().toUpperCase();
            const room = rooms.get(rawCode);
            if (!room || cleanupGraceExpired(room)) {
              sendEnvelope(ws, 'error', {
                code: 'room_not_found',
                message: `Room ${rawCode} not found or expired.`,
              });
              return;
            }

            const username = String(payload.username || payload.name || 'Listener').trim().slice(0, 40) || 'Listener';
            const pendingUserId = crypto.randomUUID();

            room.pendingJoins.set(pendingUserId, {
              userId: pendingUserId,
              username,
              ws,
              requestedAt: Date.now(),
            });

            // Tag socket so if requester disconnects before approval we clean up pendingJoin
            ws._pendingRoomCode = rawCode;
            ws._pendingUserId = pendingUserId;

            const host = room.participants.get(room.hostId);
            if (host && host.ws && host.ws.readyState === WebSocket.OPEN) {
              sendEnvelope(host.ws, 'join_request', {
                user_id: pendingUserId,
                username,
              });
            } else {
              room.pendingJoins.delete(pendingUserId);
              sendEnvelope(ws, 'join_rejected', { reason: 'Host is currently unavailable.' });
            }
            break;
          }

          case 'approve_join': {
            if (!currentRoomCode) return;
            const room = rooms.get(currentRoomCode);
            if (!room || room.hostId !== currentUserId) return;

            const targetId = String(payload.user_id || '');
            const pending = room.pendingJoins.get(targetId);
            if (!pending) return;
            room.pendingJoins.delete(targetId);

            const sessionToken = crypto.randomBytes(24).toString('hex');
            room.participants.set(targetId, {
              userId: targetId,
              username: pending.username,
              sessionToken,
              isConnected: true,
              disconnectedAt: null,
              ws: pending.ws,
            });
            sessionsByToken.set(sessionToken, { roomCode: room.code, userId: targetId });

            if (pending.ws) {
              pending.ws._boundRoomCode = room.code;
              pending.ws._boundUserId = targetId;
              delete pending.ws._pendingRoomCode;
              delete pending.ws._pendingUserId;
            }

            sendEnvelope(pending.ws, 'join_approved', {
              room_code: room.code,
              user_id: targetId,
              session_token: sessionToken,
              state: serializeRoomState(room),
            });

            broadcastToRoom(
              room,
              'user_joined',
              { user_id: targetId, username: pending.username },
              targetId,
            );
            break;
          }

          case 'reject_join': {
            if (!currentRoomCode) return;
            const room = rooms.get(currentRoomCode);
            if (!room || room.hostId !== currentUserId) return;

            const targetId = String(payload.user_id || '');
            const pending = room.pendingJoins.get(targetId);
            if (!pending) return;
            room.pendingJoins.delete(targetId);
            sendEnvelope(pending.ws, 'join_rejected', {
              reason: String(payload.reason || 'Join request declined by host.'),
            });
            break;
          }

          case 'reconnect': {
            const token = String(payload.session_token || '').trim();
            const sess = sessionsByToken.get(token);
            const room = sess ? rooms.get(sess.roomCode) : null;
            const participant = room ? room.participants.get(sess.userId) : null;
            if (!room || !participant) {
              sendEnvelope(ws, 'error', {
                code: 'session_not_found',
                message: 'Session expired or room no longer exists.',
              });
              return;
            }

            currentRoomCode = room.code;
            currentUserId = participant.userId;
            participant.ws = ws;
            participant.isConnected = true;
            participant.disconnectedAt = null;

            sendEnvelope(ws, 'reconnected', {
              room_code: room.code,
              user_id: participant.userId,
              state: serializeRoomState(room),
              is_host: room.hostId === participant.userId,
            });

            broadcastToRoom(
              room,
              'user_reconnected',
              { user_id: participant.userId, username: participant.username },
              participant.userId,
            );
            break;
          }

          case 'playback_action': {
            const rCode = currentRoomCode || ws._boundRoomCode;
            const uId = currentUserId || ws._boundUserId;
            if (!rCode || !uId) return;
            const room = rooms.get(rCode);
            if (!room) return;
            currentRoomCode = rCode;
            currentUserId = uId;

            if (room.hostId !== uId && !room.allowParticipantControl) {
              sendEnvelope(ws, 'error', {
                code: 'permission_denied',
                message: 'Only the host can control playback.',
              });
              return;
            }

            const now = Date.now();
            const action = String(payload.action || '');
            const pos = typeof payload.position === 'number' ? payload.position : room.position;

            switch (action) {
              case 'play':
                room.isPlaying = true;
                room.position = pos;
                break;
              case 'pause':
                room.isPlaying = false;
                room.position = pos;
                break;
              case 'seek':
                room.position = pos;
                break;
              case 'change_track':
              case 'skip_next':
              case 'skip_prev':
                if (payload.track_info) room.currentTrack = payload.track_info;
                room.position = typeof payload.position === 'number' ? payload.position : 0;
                room.isPlaying = false;
                if (Array.isArray(payload.queue)) room.queue = payload.queue;
                break;
              case 'queue_add':
                if (payload.track_info) {
                  room.queue = payload.insert_next
                    ? [payload.track_info, ...room.queue]
                    : [...room.queue, payload.track_info];
                }
                break;
              case 'queue_remove':
                if (payload.track_id) {
                  room.queue = room.queue.filter((t) => t.id !== payload.track_id);
                }
                break;
              case 'queue_clear':
                room.queue = [];
                break;
              case 'sync_queue':
                if (Array.isArray(payload.queue)) {
                  room.queue = payload.queue;
                }
                break;
              case 'set_volume':
                if (typeof payload.volume === 'number') {
                  room.volume = Math.min(1, Math.max(0, payload.volume));
                }
                break;
            }
            room.lastUpdate = now;

            broadcastToRoom(
              room,
              'sync_playback',
              {
                ...payload,
                server_time: now,
              },
              uId,
            );
            break;
          }

          case 'buffer_ready': {
            const rCode = currentRoomCode || ws._boundRoomCode;
            const uId = currentUserId || ws._boundUserId;
            if (!rCode || !uId) return;
            const room = rooms.get(rCode);
            if (!room) return;
            room.buffering.delete(uId);
            if (room.buffering.size === 0) {
              broadcastToRoom(room, 'buffer_complete', {
                track_id: String(payload.track_id || room.currentTrack?.id || ''),
              });
            }
            break;
          }

          case 'request_sync': {
            const rCode = currentRoomCode || ws._boundRoomCode;
            if (!rCode) return;
            const room = rooms.get(rCode);
            if (!room) return;
            sendEnvelope(ws, 'sync_state', serializeSyncState(room));
            break;
          }

          case 'chat':
          case 'send_chat': {
            const rCode = currentRoomCode || ws._boundRoomCode;
            const uId = currentUserId || ws._boundUserId;
            if (!rCode || !uId) return;
            const room = rooms.get(rCode);
            const p = room?.participants.get(uId);
            if (!room || !p) return;

            const message = String(payload.message ?? payload.text ?? '').trim().slice(0, 1000);
            if (!message) return;

            broadcastToRoom(room, 'chat', {
              user_id: uId,
              username: p.username,
              message,
              timestamp: Date.now(),
              reply_to: payload.reply_to || null,
            });
            break;
          }

          case 'suggest_track': {
            const rCode = currentRoomCode || ws._boundRoomCode;
            const uId = currentUserId || ws._boundUserId;
            if (!rCode || !uId) return;
            const room = rooms.get(rCode);
            const p = room?.participants.get(uId);
            if (!room || !p || !payload.track_info) return;

            const suggestionId = crypto.randomUUID();
            room.suggestions.set(suggestionId, {
              suggestionId,
              fromUserId: uId,
              fromUsername: p.username,
              trackInfo: payload.track_info,
            });
            const host = room.participants.get(room.hostId);
            if (host?.ws) {
              sendEnvelope(host.ws, 'suggestion_received', {
                suggestion_id: suggestionId,
                from_user_id: uId,
                from_username: p.username,
                track_info: payload.track_info,
              });
            }
            break;
          }

          case 'approve_suggestion': {
            const rCode = currentRoomCode || ws._boundRoomCode;
            const uId = currentUserId || ws._boundUserId;
            if (!rCode || !uId) return;
            const room = rooms.get(rCode);
            if (!room || room.hostId !== uId) return;

            const suggestionId = String(payload.suggestion_id || '');
            const suggestion = room.suggestions.get(suggestionId);
            if (!suggestion) return;
            room.suggestions.delete(suggestionId);

            room.queue = [...room.queue, suggestion.trackInfo];
            broadcastToRoom(room, 'suggestion_approved', {
              suggestion_id: suggestionId,
              track_info: suggestion.trackInfo,
            });
            broadcastToRoom(room, 'sync_playback', {
              action: 'queue_add',
              track_info: suggestion.trackInfo,
              server_time: Date.now(),
            });
            break;
          }

          case 'reject_suggestion': {
            const rCode = currentRoomCode || ws._boundRoomCode;
            const uId = currentUserId || ws._boundUserId;
            if (!rCode || !uId) return;
            const room = rooms.get(rCode);
            if (!room || room.hostId !== uId) return;

            const suggestionId = String(payload.suggestion_id || '');
            const suggestion = room.suggestions.get(suggestionId);
            if (!suggestion) return;
            room.suggestions.delete(suggestionId);

            const fromUser = room.participants.get(suggestion.fromUserId);
            if (fromUser?.ws) {
              sendEnvelope(fromUser.ws, 'suggestion_rejected', {
                suggestion_id: suggestionId,
                reason: payload.reason || null,
              });
            }
            break;
          }

          case 'kick_user': {
            const rCode = currentRoomCode || ws._boundRoomCode;
            const uId = currentUserId || ws._boundUserId;
            if (!rCode || !uId) return;
            const room = rooms.get(rCode);
            if (!room || room.hostId !== uId) return;

            const targetId = String(payload.user_id || '');
            const target = room.participants.get(targetId);
            if (!target || targetId === uId) return;

            sendEnvelope(target.ws, 'kicked', {
              reason: String(payload.reason || 'Removed by host'),
            });
            removeParticipantExplicitly(room, targetId);
            break;
          }

          case 'transfer_host': {
            const rCode = currentRoomCode || ws._boundRoomCode;
            const uId = currentUserId || ws._boundUserId;
            if (!rCode || !uId) return;
            const room = rooms.get(rCode);
            if (!room || room.hostId !== uId) return;

            const newHostId = String(payload.new_host_id || '');
            const target = room.participants.get(newHostId);
            if (!target) return;
            room.hostId = newHostId;
            broadcastToRoom(room, 'host_changed', {
              new_host_id: newHostId,
              new_host_name: target.username,
            });
            break;
          }

          case 'update_room_settings': {
            const rCode = currentRoomCode || ws._boundRoomCode;
            const uId = currentUserId || ws._boundUserId;
            if (!rCode || !uId) return;
            const room = rooms.get(rCode);
            if (!room || room.hostId !== uId) return;

            room.allowParticipantControl = Boolean(payload.allow_participant_control);
            broadcastToRoom(room, 'room_settings_changed', {
              allow_participant_control: room.allowParticipantControl,
            });
            break;
          }

          case 'leave_room': {
            const rCode = currentRoomCode || ws._boundRoomCode;
            const uId = currentUserId || ws._boundUserId;
            if (rCode && uId) {
              const room = rooms.get(rCode);
              if (room) removeParticipantExplicitly(room, uId);
            }
            currentRoomCode = null;
            currentUserId = null;
            delete ws._boundRoomCode;
            delete ws._boundUserId;
            break;
          }
        }
      } catch (err) {
        console.error('[jamServer] Message error:', err?.message || err);
      }
    });

    function handleSocketDisconnect() {
      if (ws._pendingRoomCode && ws._pendingUserId) {
        const pRoom = rooms.get(ws._pendingRoomCode);
        pRoom?.pendingJoins.delete(ws._pendingUserId);
      }
      const rCode = currentRoomCode || ws._boundRoomCode;
      const uId = currentUserId || ws._boundUserId;
      if (!rCode || !uId) return;
      const room = rooms.get(rCode);
      if (!room) return;

      const p = room.participants.get(uId);
      if (!p || p.ws !== ws) return;

      p.isConnected = false;
      p.disconnectedAt = Date.now();
      p.ws = null;

      broadcastToRoom(
        room,
        'user_disconnected',
        { user_id: uId, username: p.username },
        uId,
      );

      // Schedule grace-period expiry check
      setTimeout(() => {
        const r = rooms.get(rCode);
        if (r) {
          const wasHost = r.hostId === uId;
          const empty = cleanupGraceExpired(r);
          if (!empty && wasHost && !r.participants.has(uId)) {
            electNextHost(r);
          }
        }
      }, SESSION_GRACE_MS + 1000).unref();
    }

    ws.on('close', handleSocketDisconnect);
    ws.on('error', handleSocketDisconnect);
  });

  // Fixed heartbeat interval using ws.isAlive
  const interval = setInterval(() => {
    for (const ws of wss.clients) {
      if (ws.isAlive === false) {
        ws.terminate();
        continue;
      }
      ws.isAlive = false;
      ws.ping();
    }
  }, 30_000);
  interval.unref();

  wss.on('close', () => {
    clearInterval(interval);
  });

  console.log('[jamServer] Harmonix Jam WebSocket server mounted on /ws');
  return wss;
}
