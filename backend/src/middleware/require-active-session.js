function createRequireActiveSession({ checkSession } = {}) {
  return async function requireActiveSession(req, res, next) {
    try {
      const session = checkSession ? await checkSession(req) : await req.supabase.getSession(req.userId, req.sessionId);
      const expiry = session ? new Date(session.expires_at).getTime() : NaN;
      if (!session || session.status !== 'approved' || session.revoked_at || !Number.isFinite(expiry) || expiry <= Date.now()) {
        return res.status(403).json({ error: 'inactive_session' });
      }
      return next();
    } catch {
      return res.status(503).json({ error: 'session_check_unavailable' });
    }
  };
}

const requireActiveSession = createRequireActiveSession();

module.exports = { requireActiveSession, createRequireActiveSession };
