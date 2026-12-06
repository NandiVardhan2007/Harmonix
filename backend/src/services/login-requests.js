const crypto = require('node:crypto');

function createLoginRequests({ adminClient, push, now = () => Date.now(), randomBytes = crypto.randomBytes } = {}) {
  if (!adminClient) throw new Error('A service-role Supabase client is required');
  const attempts = new Map();
  const secretHash = (secret) => crypto.createHash('sha256').update(secret).digest('hex');
  const ipHash = (ip) => crypto.createHmac('sha256', process.env.SUPABASE_SERVICE_ROLE_KEY || 'local').update(ip || 'unknown').digest('hex');
  function limited(key, max) {
    const at = now();
    if (!attempts.has(key) && attempts.size >= 5000) {
      for (const [entry, stamps] of attempts) {
        const fresh = stamps.filter((stamp) => stamp > at - 15 * 60 * 1000);
        if (fresh.length) attempts.set(entry, fresh); else attempts.delete(entry);
      }
      if (!attempts.has(key) && attempts.size >= 5000) return true;
    }
    const recent = (attempts.get(key) || []).filter((stamp) => stamp > at - 15 * 60 * 1000);
    if (recent.length >= max) { attempts.set(key, recent); return true; }
    recent.push(at); attempts.set(key, recent);
    return false;
  }

  return {
    async start(email, device, ip) {
      const canonicalEmail = email.trim().toLowerCase();
      if (limited(`ip:${ip || 'unknown'}`, 20)) {
        const error = new Error('Rate limited'); error.code = 'RATE_LIMITED'; throw error;
      }
      const secret = randomBytes(32).toString('base64url');
      const hash = secretHash(secret);
      const result = await adminClient.request('rpc/start_device_login_request', {
        method: 'POST',
        body: JSON.stringify({
          p_email: canonicalEmail,
          p_secret_hash: hash,
          p_device_name: device.name,
          p_device_type: device.type,
          p_request_ip_hash: ipHash(ip),
        }),
      });
      const row = Array.isArray(result) ? result[0] : result;
      if (row?.rate_limited) { const error = new Error('Rate limited'); error.code = 'RATE_LIMITED'; throw error; }
      const id = row?.created ? row.request_id : crypto.randomUUID();
      const expiresAt = row?.expires_at || new Date(now() + 10 * 60 * 1000).toISOString();
      if (row?.created && push) {
        const params = new URLSearchParams({ select: 'user_id', id: `eq.${id}` });
        const requests = await adminClient.request(`device_login_requests?${params}`);
        const userId = requests?.[0]?.user_id;
        if (userId) {
          Promise.resolve(push.notifyRequest(userId, id)).catch(() => {});
        }
      }
      return { id, secret, expiresAt };
    },

    async status(id, secret) {
      const params = new URLSearchParams({ select: 'status,expires_at', id: `eq.${id}`, secret_hash: `eq.${secretHash(secret)}` });
      const rows = await adminClient.request(`device_login_requests?${params}`);
      const row = rows?.[0];
      if (!row) return null;
      if (new Date(row.expires_at).getTime() <= now()) return 'expired';
      return row.status;
    },

    async complete(secret, userId, sessionId) {
      if (!/^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(sessionId || '')) return false;
      const result = await adminClient.request('rpc/complete_device_login_request', {
        method: 'POST', body: JSON.stringify({ p_secret_hash: secretHash(secret), p_user_id: userId, p_session_id: sessionId }),
      });
      return result === true;
    },

    async recover(id, secret, userId, sessionId) {
      if (!id || !secret || !userId || !sessionId) return false;
      const result = await adminClient.request('rpc/recover_device_login_request', {
        method: 'POST',
        body: JSON.stringify({
          p_request_id: id,
          p_secret_hash: secretHash(secret),
          p_user_id: userId,
          p_session_id: sessionId,
        }),
      });
      return result === true;
    },

    async listPending(userId, sessionId, client) {
      const session = await client.getSession(userId, sessionId);
      if (!session || session.device_type !== 'android') { const error = new Error('Android session required'); error.code = 'FORBIDDEN'; throw error; }
      const params = new URLSearchParams({ select: 'id,device_name,device_type,created_at', status: 'eq.pending', expires_at: `gt.${new Date(now()).toISOString()}`, order: 'created_at.desc' });
      return (await client.request(`device_login_requests?${params}`)) || [];
    },

    async transition(id, _userId, sessionId, action, client) {
      if (!['approve', 'deny', 'approved', 'denied'].includes(action)) return false;
      const session = await client.getSession(_userId, sessionId);
      if (!session || session.device_type !== 'android') { const error = new Error('Android session required'); error.code = 'FORBIDDEN'; throw error; }
      return client.request('rpc/transition_device_login_request', {
        method: 'POST', body: JSON.stringify({ p_request_id: id, p_action: action === 'approve' ? 'approved' : action === 'deny' ? 'denied' : action }),
      });
    },
  };
}

module.exports = { createLoginRequests };
