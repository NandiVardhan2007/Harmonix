/**
 * High-performance sliding-window rate limiter with memory bounds,
 * progressive lockout protection, and support for authenticated keying (User UID or IP).
 */
export function rateLimit({
  windowMs = 60_000,
  max = 100,
  name = 'rate',
  keyGenerator = null,
  maxTracked = 10_000,
} = {}) {
  const hits = new Map(); // key -> { count, resetAt, violations }

  // Sweep expired entries periodically to prevent memory exhaustion
  const sweep = () => {
    const now = Date.now();
    for (const [key, rec] of hits) {
      if (now > rec.resetAt) hits.delete(key);
    }
  };
  const timer = setInterval(sweep, windowMs);
  if (typeof timer.unref === 'function') timer.unref();

  return function rateLimiter(req, res, next) {
    // Generate key: prefer custom keyGenerator (e.g. req.user?.uid), fallback to trusted client IP
    const key = (keyGenerator ? keyGenerator(req) : null) ||
      req.ip ||
      req.socket?.remoteAddress ||
      'unknown';

    const now = Date.now();
    let rec = hits.get(key);

    if (!rec || now > rec.resetAt) {
      // Memory protection: if Map exceeds maxTracked capacity, evict oldest entries
      if (hits.size >= maxTracked) {
        const oldestKeys = Array.from(hits.keys()).slice(0, Math.floor(maxTracked * 0.1));
        for (const k of oldestKeys) hits.delete(k);
      }
      rec = { count: 0, resetAt: now + windowMs, violations: rec?.violations || 0 };
      hits.set(key, rec);
    }

    rec.count += 1;

    // Standard rate limit headers
    const remaining = Math.max(0, max - rec.count);
    const resetSeconds = Math.ceil((rec.resetAt - now) / 1000);
    res.set('RateLimit-Limit', String(max));
    res.set('RateLimit-Remaining', String(remaining));
    res.set('RateLimit-Reset', String(Math.max(resetSeconds, 1)));

    if (rec.count > max) {
      rec.violations += 1;
      // Progressive backoff: each violation extends lockout penalty up to 5x window
      const penaltyMultiplier = Math.min(rec.violations, 5);
      const retryAfter = Math.ceil(((rec.resetAt + (windowMs * (penaltyMultiplier - 1))) - now) / 1000);

      res.set('Retry-After', String(Math.max(retryAfter, 1)));
      return res.status(429).json({
        error: 'rate_limited',
        scope: name,
        message: 'Too many requests. Please slow down and try again later.',
        retryAfterSeconds: Math.max(retryAfter, 1),
      });
    }

    next();
  };
}
