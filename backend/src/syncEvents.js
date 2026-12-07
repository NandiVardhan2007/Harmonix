/**
 * In-process Server-Sent Events (SSE) hub for real-time multi-session sync.
 * Broadcasts library updates, profile/preference changes, and session
 * revocations immediately to all connected devices for the same Firebase UID.
 */

// Map<uid, Set<{ res, sessionId }>>
const userClients = new Map();

export function subscribeUserEvents(uid, sessionId, req, res) {
  res.setHeader('Content-Type', 'text/event-stream');
  res.setHeader('Cache-Control', 'no-cache, no-transform');
  res.setHeader('Connection', 'keep-alive');
  res.setHeader('X-Accel-Buffering', 'no');
  res.flushHeaders?.();

  const client = { res, sessionId: sessionId || null };
  if (!userClients.has(uid)) {
    userClients.set(uid, new Set());
  }
  userClients.get(uid).add(client);

  // Initial connected event
  res.write(`event: connected\ndata: ${JSON.stringify({ ok: true, sessionId: client.sessionId, ts: Date.now() })}\n\n`);

  const keepAlive = setInterval(() => {
    try {
      res.write(': ping\n\n');
    } catch {
      clearInterval(keepAlive);
    }
  }, 25_000);

  req.on('close', () => {
    clearInterval(keepAlive);
    const set = userClients.get(uid);
    if (set) {
      set.delete(client);
      if (set.size === 0) userClients.delete(uid);
    }
  });
}

export function hasUserClients(uid) {
  const set = userClients.get(uid);
  return Boolean(set && set.size > 0);
}

export function getActiveClientUids() {
  return [...userClients.keys()];
}

export function emitUserEvent(uid, eventName, payload = {}, excludeSessionId = null) {
  const set = userClients.get(uid);
  if (!set || set.size === 0) return;

  const frame = `event: ${eventName}\ndata: ${JSON.stringify({ ...payload, ts: Date.now() })}\n\n`;
  for (const client of set) {
    if (excludeSessionId && client.sessionId && client.sessionId === excludeSessionId) {
      continue;
    }
    try {
      client.res.write(frame);
    } catch {
      set.delete(client);
    }
  }
}
