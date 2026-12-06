const express = require('express');
const { verifySupabaseToken, createRequestScopedClient } = require('../supabase');

const MAX_CRASH_BYTES = 16 * 1024;
const SECRET_KEY = /(token|password|secret|cookie|authorization|credential|api.?key)/i;

function createOptionalSupportAuth({ verifyToken = verifySupabaseToken, createClient = createRequestScopedClient, checkSession } = {}) {
  return async function optionalSupportAuth(req, res, next) {
    const authorization = req.headers.authorization || '';
    if (!authorization) return next();
    const match = /^Bearer\s+(.+)$/i.exec(authorization);
    if (!match) return res.status(401).json({ error: 'unauthorized' });
    try {
      const { userId, sessionId } = await verifyToken(match[1]);
      const client = createClient(match[1], userId, sessionId);
      const session = checkSession ? await checkSession({ client, userId, sessionId }) : await client.getSession(userId, sessionId);
      const expiresAt = Date.parse(session?.expires_at || '');
      if (!session || session.status !== 'approved' || session.revoked_at || !Number.isFinite(expiresAt) || expiresAt <= Date.now()) {
        return res.status(403).json({ error: 'inactive_session' });
      }
      req.userId = userId;
      req.sessionId = sessionId;
      req.supabase = client;
      return next();
    } catch {
      return res.status(401).json({ error: 'unauthorized' });
    }
  };
}

function createSupportRouter({ support, optionalAuth, rateLimit = {} } = {}) {
  const router = express.Router();
  const windows = new Map();
  const limit = Number.isInteger(rateLimit.limit) ? rateLimit.limit : 5;
  const windowMs = Number.isFinite(rateLimit.windowMs) ? rateLimit.windowMs : 60 * 60 * 1000;

  const paths = new Set(['/feedback', '/contact', '/crash-reports']);
  router.use((req, res, next) => {
    if (!paths.has(req.path)) return next('router');
    return (optionalAuth || createOptionalSupportAuth())(req, res, next);
  });
  router.use((req, res, next) => {
    const key = `${req.ip || req.socket.remoteAddress || 'unknown'}:${req.path}`;
    const now = Date.now();
    let entry = windows.get(key);
    if (!entry || entry.resetAt <= now) entry = { count: 0, resetAt: now + windowMs };
    entry.count += 1;
    if (!windows.has(key) && windows.size >= 10_000) {
      for (const [oldKey, oldEntry] of windows) if (oldEntry.resetAt <= now) windows.delete(oldKey);
      if (windows.size >= 10_000) windows.delete(windows.keys().next().value);
    }
    windows.set(key, entry);
    if (entry.count > limit) return res.status(429).json({ error: 'rate_limited' });
    return next();
  });

  const submit = (kind, parse) => async (req, res) => {
    const parsed = parse(req.body || {});
    if (parsed.error) return res.status(parsed.status || 400).json({ error: parsed.error });
    try {
      const saved = await support.submit(kind, {
        userId: req.userId || null,
        sessionId: req.sessionId || null,
        ...parsed.value,
      });
      let notificationSent = false;
      try { notificationSent = Boolean(await support.notifySupport({ kind, id: saved.id, ...parsed.value })); } catch {}
      return res.status(201).json({ accepted: true, notificationSent });
    } catch {
      return res.status(503).json({ error: 'support_unavailable' });
    }
  };

  router.post('/feedback', submit('feedback', (body) => {
    const message = boundedString(body.message, 1, 4000);
    return message ? { value: { message } } : { error: 'invalid_feedback' };
  }));
  router.post('/contact', submit('contact', (body) => {
    const message = boundedString(body.message, 1, 10_000);
    const name = optionalString(body.name, 120);
    const email = optionalString(body.email, 254);
    if (!message || name === false || email === false || (email && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email))) return { error: 'invalid_contact' };
    return { value: { message, name: name || null, email: email || null } };
  }));
  router.post('/crash-reports', submit('crash', (body) => {
    if (body.diagnosticsSharingEnabled !== true) return { error: 'diagnostics_consent_required', status: 403 };
    if (!body.report || typeof body.report !== 'object' || Array.isArray(body.report)) return { error: 'invalid_crash_report' };
    if (JSON.stringify(body.report).length > MAX_CRASH_BYTES || containsSecretKey(body.report)) return { error: 'invalid_crash_report' };
    const report = scrubCrashReport(body.report);
    return { value: { report } };
  }));
  return router;
}

function boundedString(value, minLength, maxLength) {
  if (typeof value !== 'string') return null;
  const text = value.trim();
  return text.length >= minLength && text.length <= maxLength ? text : null;
}

function optionalString(value, maxLength) {
  if (value == null || value === '') return '';
  if (typeof value !== 'string') return false;
  const text = value.trim();
  return text.length <= maxLength ? text : false;
}

function containsSecretKey(value) {
  if (!value || typeof value !== 'object') return false;
  return Object.entries(value).some(([key, child]) => SECRET_KEY.test(key) || containsSecretKey(child));
}

function scrubCrashReport(value) {
  if (typeof value === 'string') {
    return value
      .replace(/Bearer\s+[A-Za-z0-9._~-]+/gi, 'Bearer [REDACTED]')
      .replace(/([?&](?:token|key|secret|password)=)[^&\s]+/gi, '$1[REDACTED]');
  }
  if (Array.isArray(value)) return value.map(scrubCrashReport);
  if (value && typeof value === 'object') return Object.fromEntries(Object.entries(value).map(([key, child]) => [key, scrubCrashReport(child)]));
  return value;
}

function createSupportService({ adminClient, brevo } = {}) {
  const tables = { feedback: 'feedback', contact: 'contact_messages', crash: 'crash_reports' };
  return {
    async submit(kind, record) {
      const table = tables[kind];
      if (!table || !adminClient) throw new Error('Support storage is not configured');
      const row = kind === 'feedback'
        ? { user_id: record.userId, session_id: record.sessionId, message: record.message }
        : kind === 'contact'
          ? { user_id: record.userId, name: record.name, email: record.email, message: record.message }
          : { user_id: record.userId, session_id: record.sessionId, report: record.report };
      const rows = await adminClient.request(table, { method: 'POST', headers: { Prefer: 'return=representation' }, body: JSON.stringify(row) });
      if (!rows?.[0]?.id) throw new Error('Support record was not persisted');
      return rows[0];
    },
    async notifySupport(record) { return brevo ? brevo.notifySupport(record) : false; },
  };
}

module.exports = { createOptionalSupportAuth, createSupportRouter, createSupportService, scrubCrashReport };
