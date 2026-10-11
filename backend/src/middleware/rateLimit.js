/**
 * Minimal in-memory fixed-window rate limiter. Dependency-free on purpose: the free
 * single-instance deployment doesn't need a shared store, and adding a package would
 * mean regenerating the committed lockfile. Keyed by the framework-resolved client IP
 * (`req.ip`), which — with `app.set('trust proxy', 1)` — is the real client address from
 * the trusted right-most proxy hop, NOT the spoofable left-most X-Forwarded-For token.
 * Counters are process-local and reset on restart — acceptable for basic abuse/DoS
 * protection, not for billing-grade quotas.
 */
export function rateLimit({ windowMs, max, name = 'rate' } = {}) {
  const hits = new Map(); // ip -> { count, resetAt }

  // Opportunistic sweep so the Map can't grow without bound under many distinct IPs.
  const sweep = () => {
    const now = Date.now();
    for (const [ip, rec] of hits) {
      if (now > rec.resetAt) hits.delete(ip);
    }
  };
  const timer = setInterval(sweep, windowMs);
  if (typeof timer.unref === 'function') timer.unref();

  return function rateLimiter(req, res, next) {
    // req.ip is the trusted client IP (Express honours `trust proxy`); never parse
    // X-Forwarded-For by hand — its left-most entry is attacker-controlled.
    const ip = req.ip || req.socket?.remoteAddress || 'unknown';
    const now = Date.now();
    let rec = hits.get(ip);
    if (!rec || now > rec.resetAt) {
      rec = { count: 0, resetAt: now + windowMs };
      hits.set(ip, rec);
    }
    rec.count += 1;
    if (rec.count > max) {
      const retryAfter = Math.ceil((rec.resetAt - now) / 1000);
      res.set('Retry-After', String(Math.max(retryAfter, 1)));
      return res.status(429).json({ error: 'rate_limited', scope: name });
    }
    next();
  };
}
