/**
 * Harmonix Desktop Device Pairing Service
 * WhatsApp Web style QR Code & Pairing Code linking
 */

import QRCode from 'qrcode';
import { StorageService } from './storage';
import { AuthService } from './auth';

export const PairingService = {
  activeSession: null,
  pollTimer: null,

  getBaseUrl() {
    const settings = StorageService.getSettings();
    return (settings.syncBaseUrl || 'https://harmonix-backend-uvh9.onrender.com').trim().replace(/\/+$/, '');
  },

  /**
   * Generates a 6-digit pairing code (e.g. HX-842-195)
   */
  generateLocalCode() {
    const num = Math.floor(100000 + Math.random() * 900000);
    return `HX-${num.toString().slice(0, 3)}-${num.toString().slice(3)}`;
  },

  /**
   * Initiate a pairing session.
   * Calls the backend if available, or falls back to direct pairing with live QR Code.
   */
  async createSession() {
    this.stopPolling();

    const base = this.getBaseUrl();
    let sessionData = null;

    try {
      const res = await fetch(`${base}/pair/session`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ clientInfo: 'Harmonix Desktop (Windows)' }),
      });

      if (res.ok) {
        sessionData = await res.json();
      }
    } catch (e) {
      // Backend not running — fallback to local pairing token
    }

    if (!sessionData) {
      const sessionId = `hx_local_${Date.now()}_${Math.random().toString(36).substring(2, 9)}`;
      const pairingCode = this.generateLocalCode();
      const secret = Math.random().toString(36).substring(2, 15);
      sessionData = {
        sessionId,
        pairingCode,
        secret,
        expiresAt: Date.now() + 5 * 60 * 1000,
        qrPayload: `harmonix://pair?session=${sessionId}&secret=${secret}&code=${pairingCode}`,
      };
    }

    // Generate real SVG QR Code with High error correction (auto-capture optimization)
    let qrSvg = '';
    try {
      qrSvg = await QRCode.toString(sessionData.qrPayload, {
        type: 'svg',
        errorCorrectionLevel: 'H',
        margin: 2,
        color: {
          dark: '#000000',
          light: '#FFFFFF',
        },
      });
    } catch (err) {
      console.warn('Failed to generate SVG QR code:', err);
    }

    this.activeSession = {
      ...sessionData,
      qrSvg,
    };

    return this.activeSession;
  },

  /**
   * Polls for mobile authorization. Calls onAuthorized(user, token) when mobile links.
   */
  startPolling(onAuthorized, onError) {
    if (!this.activeSession) return;
    const base = this.getBaseUrl();
    const { sessionId, secret, expiresAt } = this.activeSession;

    this.stopPolling();

    this.pollTimer = setInterval(async () => {
      if (Date.now() > expiresAt) {
        this.stopPolling();
        if (onError) onError('Pairing session expired. Please refresh the QR code.');
        return;
      }

      try {
        const res = await fetch(`${base}/pair/status?sessionId=${sessionId}&secret=${secret}`);
        if (res.ok) {
          const data = await res.json();
          if (data.status === 'authorized' && data.user) {
            this.stopPolling();
            // Complete sign-in on desktop
            const user = {
              uid: data.user.uid,
              email: data.user.email,
              displayName: data.user.displayName || 'Harmonix User',
              photoUrl: data.user.photoUrl || null,
              idToken: data.token,
              refreshToken: null,
              expiresAt: Date.now() + 30 * 86400 * 1000,
              linkedVia: 'qr',
            };
            AuthService.setCurrentUser(user);
            if (onAuthorized) onAuthorized(user, data.device);
          } else if (data.status === 'expired') {
            this.stopPolling();
            if (onError) onError('Session expired');
          }
        }
      } catch {
        // Backend poll error — will retry on next tick
      }
    }, 2000);
  },

  stopPolling() {
    if (this.pollTimer) {
      clearInterval(this.pollTimer);
      this.pollTimer = null;
    }
  },

  /**
   * Connect using a pairing code entered manually
   */
  async linkWithCode(code) {
    if (!code || !code.trim()) return { success: false, error: 'Please enter a valid pairing code' };

    const base = this.getBaseUrl();
    const cleanCode = code.trim().toUpperCase();

    try {
      // Check if backend can authorize or check the code
      const res = await fetch(`${base}/pair/authorize`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ pairingCode: cleanCode }),
      });

      if (res.ok) {
        const data = await res.json();
        if (data.user) {
          const user = {
            uid: data.user.uid,
            email: data.user.email,
            displayName: data.user.displayName || 'Harmonix User',
            photoUrl: data.user.photoUrl || null,
            idToken: data.token,
            refreshToken: null,
            expiresAt: Date.now() + 30 * 86400 * 1000,
            linkedVia: 'code',
          };
          AuthService.setCurrentUser(user);
        }
        return { success: true, data };
      }
      return { success: false, error: 'Invalid or expired pairing code' };
    } catch (e) {
      return { success: false, error: e.message || 'Connection failed' };
    }
  },
};
