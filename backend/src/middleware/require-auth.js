const { verifySupabaseToken, createRequestScopedClient } = require('../supabase');

function createRequireAuth({ verifyToken = verifySupabaseToken, createClient = createRequestScopedClient } = {}) {
  return async function requireAuth(req, res, next) {
    const authorization = req.headers.authorization || '';
    const match = /^Bearer\s+(.+)$/i.exec(authorization);
    if (!match) return res.status(401).json({ error: 'unauthorized' });

    try {
      const { userId, sessionId, authMethods } = await verifyToken(match[1]);
      req.userId = userId;
      req.sessionId = sessionId;
      req.authMethods = authMethods || [];
      req.supabase = createClient(match[1], userId, sessionId);
      return next();
    } catch {
      return res.status(401).json({ error: 'unauthorized' });
    }
  };
}

const requireAuth = createRequireAuth();

module.exports = { requireAuth, createRequireAuth };
