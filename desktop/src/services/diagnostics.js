import { AuthService } from './auth';
import { StorageService } from './storage';

const CRASH_QUEUE_KEY = 'harmonix_crash_logs';
const MAX_QUEUED_REPORTS = 10;

function readQueue() {
  try {
    const raw = localStorage.getItem(CRASH_QUEUE_KEY);
    const parsed = raw ? JSON.parse(raw) : [];
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

function writeQueue(items) {
  try {
    localStorage.setItem(CRASH_QUEUE_KEY, JSON.stringify(items.slice(-MAX_QUEUED_REPORTS)));
  } catch {}
}

function sanitizeText(value, maxLen = 1200) {
  return String(value || '')
    .replace(/Bearer\s+[A-Za-z0-9._-]+/gi, 'Bearer [redacted]')
    .replace(/[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}/gi, '[email]')
    .trim()
    .slice(0, maxLen);
}

let handlersInstalled = false;

export const DiagnosticsService = {
  isEnabled() {
    return Boolean(StorageService.getSettings().diagnosticsConsent);
  },

  getQueuedReports() {
    return readQueue();
  },

  clearQueuedReports() {
    localStorage.removeItem(CRASH_QUEUE_KEY);
  },

  recordEvent({ component = 'desktop', message = '', stack = '', severity = 'medium' } = {}) {
    if (!this.isEnabled()) return false;
    const cleanMessage = sanitizeText(message, 600);
    if (!cleanMessage) return false;

    const entry = {
      component: sanitizeText(component, 60),
      message: cleanMessage,
      stack: sanitizeText(stack, 1400),
      severity: ['low', 'medium', 'high', 'critical'].includes(severity) ? severity : 'medium',
      appVersion: '3.0.0',
      platform: 'desktop',
      userAgent: sanitizeText(typeof navigator !== 'undefined' ? navigator.userAgent : '', 160),
      createdAt: Date.now(),
    };

    const queue = readQueue();
    queue.push(entry);
    writeQueue(queue);
    this.flushQueuedReports();
    return true;
  },

  async flushQueuedReports() {
    if (!this.isEnabled()) return { sent: 0, remaining: readQueue().length };
    const queue = readQueue();
    if (queue.length === 0) return { sent: 0, remaining: 0 };

    const token = await AuthService.getIdToken();
    if (!token) return { sent: 0, remaining: queue.length };

    const settings = StorageService.getSettings();
    const baseUrl = String(settings.syncBaseUrl || 'https://harmonix-api-mqsh.onrender.com').replace(/\/+$/, '');
    const remaining = [];
    let sent = 0;

    for (const report of queue) {
      try {
        const res = await fetch(`${baseUrl}/api/v1/feedback`, {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            Authorization: `Bearer ${token}`,
          },
          body: JSON.stringify({
            type: 'bug',
            title: `[Crash/Diagnostic] ${report.component}: ${report.message}`.slice(0, 160),
            description: [
              `Message: ${report.message}`,
              report.stack ? `Stack:\n${report.stack}` : '',
            ]
              .filter(Boolean)
              .join('\n\n')
              .slice(0, 5000),
            category: 'diagnostics',
            severity: report.severity,
            appVersion: report.appVersion,
            platform: report.platform,
            deviceInfo: { userAgent: report.userAgent, createdAt: report.createdAt },
          }),
        });
        if (res.ok) {
          sent += 1;
        } else {
          remaining.push(report);
        }
      } catch {
        remaining.push(report);
      }
    }

    writeQueue(remaining);
    return { sent, remaining: remaining.length };
  },

  installGlobalHandlers() {
    if (handlersInstalled || typeof window === 'undefined') return;
    handlersInstalled = true;

    window.addEventListener('error', (event) => {
      this.recordEvent({
        component: event?.filename ? event.filename.split('/').pop() : 'window',
        message: event?.message || 'Unhandled runtime error',
        stack: event?.error?.stack || '',
        severity: 'high',
      });
    });

    window.addEventListener('unhandledrejection', (event) => {
      const reason = event?.reason;
      this.recordEvent({
        component: 'promise',
        message: reason?.message || String(reason || 'Unhandled promise rejection'),
        stack: reason?.stack || '',
        severity: 'medium',
      });
    });
  },
};
