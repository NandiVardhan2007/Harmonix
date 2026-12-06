const crypto = require('node:crypto');

function decodeSegment(segment) {
  return JSON.parse(Buffer.from(segment, 'base64url').toString('utf8'));
}

function verifySignature(header, signingInput, signature, env, fetchImpl) {
  if (header.alg === 'HS256' && env.SUPABASE_JWT_SECRET) {
    const expected = crypto.createHmac('sha256', env.SUPABASE_JWT_SECRET).update(signingInput).digest();
    return expected.length === signature.length && crypto.timingSafeEqual(expected, signature);
  }
  if (!['ES256', 'RS256'].includes(header.alg) || !header.kid) return Promise.resolve(false);

  return fetchImpl(`${env.SUPABASE_URL.replace(/\/$/, '')}/auth/v1/.well-known/jwks.json`)
    .then(async (response) => {
      if (!response.ok) return false;
      const { keys = [] } = await response.json();
      const jwk = keys.find((key) => key.kid === header.kid && key.alg === header.alg);
      if (!jwk) return false;
      const key = crypto.createPublicKey({ key: jwk, format: 'jwk' });
      const options = header.alg === 'ES256' ? { key, dsaEncoding: 'ieee-p1363' } : key;
      return crypto.verify('sha256', Buffer.from(signingInput), options, signature);
    });
}

async function verifySupabaseToken(token, { env = process.env, fetchImpl = fetch } = {}) {
  if (!env.SUPABASE_URL || !env.SUPABASE_ANON_KEY) throw new Error('Supabase is not configured');
  const parts = token.split('.');
  if (parts.length !== 3) throw new Error('Invalid token');

  const header = decodeSegment(parts[0]);
  const claims = decodeSegment(parts[1]);
  const signatureValid = await verifySignature(header, `${parts[0]}.${parts[1]}`, Buffer.from(parts[2], 'base64url'), env, fetchImpl);
  const issuer = `${env.SUPABASE_URL.replace(/\/$/, '')}/auth/v1`;
  const audience = Array.isArray(claims.aud) ? claims.aud : [claims.aud];
  if (!signatureValid || claims.iss !== issuer || !audience.includes('authenticated') ||
      typeof claims.sub !== 'string' || typeof claims.session_id !== 'string' ||
      !Number.isFinite(claims.exp) || claims.exp <= Date.now() / 1000) {
    throw new Error('Invalid token');
  }

  const response = await fetchImpl(`${issuer}/user`, {
    headers: { apikey: env.SUPABASE_ANON_KEY, authorization: `Bearer ${token}` },
  });
  if (!response.ok) throw new Error('Invalid token');
  const user = await response.json();
  if (user.id !== claims.sub) throw new Error('Invalid token');
  return { userId: user.id, sessionId: claims.session_id, authMethods: Array.isArray(claims.amr) ? claims.amr : [] };
}

function createRequestScopedClient(token, { env = process.env, fetchImpl = fetch } = {}) {
  const baseUrl = `${env.SUPABASE_URL.replace(/\/$/, '')}/rest/v1`;
  async function request(path, options = {}) {
    const response = await fetchImpl(`${baseUrl}/${path}`, {
      ...options,
      headers: {
        ...options.headers,
        apikey: env.SUPABASE_ANON_KEY,
        authorization: `Bearer ${token}`,
        ...(options.body ? { 'content-type': 'application/json' } : {}),
      },
    });
    const body = response.status === 204 ? null : await response.json().catch(() => null);
    if (!response.ok) {
      const error = new Error(body?.message || 'Supabase request failed');
      error.status = response.status;
      throw error;
    }
    return body;
  }

  return {
    request,
    async getSession(userId, sessionId) {
      const params = new URLSearchParams({ select: 'status,revoked_at,expires_at,device_type', id: `eq.${sessionId}`, user_id: `eq.${userId}` });
      const rows = await request(`device_sessions?${params}`);
      return rows?.[0] || null;
    },
  };
}

function createServiceRoleClient({ env = process.env, fetchImpl = fetch } = {}) {
  if (!env.SUPABASE_URL || !env.SUPABASE_SERVICE_ROLE_KEY) throw new Error('Supabase service role is not configured');
  const baseUrl = `${env.SUPABASE_URL.replace(/\/$/, '')}/rest/v1`;
  return {
    async request(path, options = {}) {
      const response = await fetchImpl(`${baseUrl}/${path}`, {
        ...options,
        headers: {
          ...options.headers,
          apikey: env.SUPABASE_SERVICE_ROLE_KEY,
          authorization: `Bearer ${env.SUPABASE_SERVICE_ROLE_KEY}`,
          ...(options.body ? { 'content-type': 'application/json' } : {}),
        },
      });
      const body = response.status === 204 ? null : await response.json().catch(() => null);
      if (!response.ok) {
        const error = new Error(body?.message || 'Supabase request failed');
        error.status = response.status;
        throw error;
      }
      return body;
    },
    async deleteAuthUser(userId) {
      const response = await fetchImpl(`${env.SUPABASE_URL.replace(/\/$/, '')}/auth/v1/admin/users/${encodeURIComponent(userId)}`, {
        method: 'DELETE',
        headers: {
          apikey: env.SUPABASE_SERVICE_ROLE_KEY,
          authorization: `Bearer ${env.SUPABASE_SERVICE_ROLE_KEY}`,
        },
      });
      if (!response.ok) {
        const error = new Error('Supabase Auth user deletion failed');
        error.status = response.status;
        throw error;
      }
    },
  };
}

module.exports = { verifySupabaseToken, createRequestScopedClient, createServiceRoleClient };
