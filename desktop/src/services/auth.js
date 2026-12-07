/**
 * Harmonix Desktop Authentication & Session Management Service
 * Integrates directly with Firebase Auth (Project: harmonix-d7bf0)
 * Handles Device Linking (QR Code & 6-Digit Code) and Session Tracking
 */

import {
  auth,
  googleProvider,
  signInWithEmailAndPassword,
  createUserWithEmailAndPassword,
  sendPasswordResetEmail,
  signInWithPopup,
  firebaseSignOut,
  updateProfile,
  onAuthStateChanged,
} from './firebase';

const AUTH_STORAGE_KEY = 'harmonix_auth_user';
const SESSION_ID_KEY = 'harmonix_session_id';
const DEFAULT_BACKEND_URL = 'https://harmonix-api-mqsh.onrender.com';

function getBackendUrl() {
  try {
    const raw = localStorage.getItem('harmonix_settings');
    if (raw) {
      const parsed = JSON.parse(raw);
      if (parsed.syncBaseUrl && !parsed.syncBaseUrl.includes('localhost') && !parsed.syncBaseUrl.includes('127.0.0.1')) {
        return parsed.syncBaseUrl.replace(/\/+$/, '');
      }
    }
  } catch {}
  return DEFAULT_BACKEND_URL;
}

export const AuthService = {
  listeners: new Set(),
  heartbeatTimer: null,
  _pendingSignupEmail: null,
  _pendingSignupUser: null,

  init() {
    // Listen for reactive Firebase Auth changes
    onAuthStateChanged(auth, async (fbUser) => {
      if (fbUser) {
        if (this._pendingSignupEmail && fbUser.email?.toLowerCase() === this._pendingSignupEmail) {
          return;
        }
        try {
          const token = await fbUser.getIdToken();
          const userObj = {
            uid: fbUser.uid,
            email: fbUser.email,
            displayName: fbUser.displayName || (fbUser.email ? fbUser.email.split('@')[0] : 'Harmonix User'),
            photoUrl: fbUser.photoURL || null,
            idToken: token,
          };
          this.setCurrentUser(userObj);
          this.registerCurrentSession();
          this.startHeartbeat();
        } catch (err) {
          console.warn('Firebase state token error:', err);
        }
      } else {
        // If not in Firebase but in local storage (e.g. from mobile QR code link, code link, or saved session)
        const local = this.getCurrentUser();
        if (local && (local.linkedVia === 'qr' || local.linkedVia === 'code' || local.uid)) {
          // Keep linked session active
          this.registerCurrentSession();
          this.startHeartbeat();
        } else {
          this.setCurrentUser(null);
          this.stopHeartbeat();
        }
      }
    });

    // Start heartbeat if user is already saved
    if (this.getCurrentUser()) {
      this.startHeartbeat();
    }

    if (window.harmonixDesktop?.getPersistentSessionId) {
      window.harmonixDesktop.getPersistentSessionId().then((persistentSid) => {
        if (persistentSid) {
          localStorage.setItem(SESSION_ID_KEY, persistentSid);
        }
      }).catch(() => {});
    }
  },

  getSessionId() {
    let sid = localStorage.getItem(SESSION_ID_KEY);
    if (!sid) {
      sid = `hx_desk_${Math.random().toString(36).substring(2, 10)}_${Date.now().toString(36)}`;
      localStorage.setItem(SESSION_ID_KEY, sid);
    }
    return sid;
  },

  getCurrentUser() {
    try {
      const data = localStorage.getItem(AUTH_STORAGE_KEY);
      return data ? JSON.parse(data) : null;
    } catch {
      return null;
    }
  },

  setCurrentUser(user) {
    if (user) {
      localStorage.setItem(AUTH_STORAGE_KEY, JSON.stringify(user));
    } else {
      localStorage.removeItem(AUTH_STORAGE_KEY);
    }
    this.notify(user);
  },

  subscribe(callback) {
    this.listeners.add(callback);
    callback(this.getCurrentUser());
    return () => this.listeners.delete(callback);
  },

  notify(user) {
    this.listeners.forEach((cb) => {
      try {
        cb(user);
      } catch (e) {
        console.warn('Auth callback error:', e);
      }
    });
  },

  async getIdToken() {
    const user = this.getCurrentUser();
    if (!user) return null;

    if (auth.currentUser) {
      try {
        const token = await auth.currentUser.getIdToken(true);
        if (token && token !== user.idToken) {
          user.idToken = token;
          this.setCurrentUser(user);
        }
        return token;
      } catch (e) {
        console.warn('Get Firebase token error:', e);
      }
    }

    return user.idToken;
  },

  // ---------------------------------------------------------------------------
  // Firebase Authentication
  // ---------------------------------------------------------------------------

  async signInWithEmail(email, password) {
    try {
      const cred = await signInWithEmailAndPassword(auth, email.trim(), password);
      const token = await cred.user.getIdToken();
      const user = {
        uid: cred.user.uid,
        email: cred.user.email,
        displayName: cred.user.displayName || email.split('@')[0],
        photoUrl: cred.user.photoURL,
        idToken: token,
      };
      this.setCurrentUser(user);
      await this.registerCurrentSession();
      this.startHeartbeat();
      return { success: true, user };
    } catch (err) {
      return { success: false, error: this.formatAuthError(err) };
    }
  },

  async registerWithEmail(name, email, password) {
    try {
      const cleanEmail = email.trim();
      const cred = await createUserWithEmailAndPassword(auth, cleanEmail, password);
      const cleanName = name.trim();
      if (cleanName) {
        await updateProfile(cred.user, { displayName: cleanName });
      }
      const token = await cred.user.getIdToken();
      const user = {
        uid: cred.user.uid,
        email: cred.user.email,
        displayName: cleanName || cleanEmail.split('@')[0],
        photoUrl: cred.user.photoURL,
        idToken: token,
      };

      await this.resendSignupOtp(cleanEmail, { throwOnError: true });

      this._pendingSignupEmail = cleanEmail.toLowerCase();
      this._pendingSignupUser = user;
      return { success: true, needsOtp: true };
    } catch (err) {
      return { success: false, error: this.formatAuthError(err) };
    }
  },

  async resendSignupOtp(email, { throwOnError = false } = {}) {
    try {
      const cleanEmail = email.trim();
      const baseUrl = getBackendUrl();
      const otpRes = await fetch(`${baseUrl}/api/v1/auth/otp/send`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ email: cleanEmail, purpose: 'signup' }),
      });
      if (!otpRes.ok) {
        const errBody = await otpRes.json().catch(() => ({}));
        const message = errBody.message || 'Could not send verification email';
        if (throwOnError) throw new Error(message);
        return { success: false, error: message };
      }
      return { success: true };
    } catch (err) {
      if (throwOnError) throw err;
      return { success: false, error: this.formatAuthError(err) };
    }
  },

  async confirmSignupOtp(email, code) {
    try {
      const cleanEmail = email.trim();
      const baseUrl = getBackendUrl();
      const res = await fetch(`${baseUrl}/api/v1/auth/otp/verify`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          email: cleanEmail,
          code: String(code || '').trim(),
          purpose: 'signup',
        }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        return { success: false, error: data.message || 'Invalid verification code' };
      }

      const pending = this._pendingSignupUser;
      this._pendingSignupEmail = null;
      this._pendingSignupUser = null;

      if (pending) {
        this.setCurrentUser(pending);
        await this.registerCurrentSession();
        this.startHeartbeat();
        return { success: true, user: pending };
      }
      return { success: true, needsSignIn: true };
    } catch (err) {
      return { success: false, error: err?.message || 'Verification failed' };
    }
  },

  async signInWithGoogle() {
    try {
      const result = await signInWithPopup(auth, googleProvider);
      const token = await result.user.getIdToken();
      const user = {
        uid: result.user.uid,
        email: result.user.email,
        displayName: result.user.displayName || result.user.email?.split('@')[0],
        photoUrl: result.user.photoURL,
        idToken: token,
      };
      this.setCurrentUser(user);
      await this.registerCurrentSession();
      this.startHeartbeat();
      return { success: true, user };
    } catch (err) {
      return { success: false, error: this.formatAuthError(err) };
    }
  },

  async sendPasswordReset(email) {
    try {
      const cleanEmail = email.trim();
      const baseUrl = getBackendUrl();
      const res = await fetch(`${baseUrl}/api/v1/auth/password-reset/send`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ email: cleanEmail }),
      });
      if (!res.ok) {
        const data = await res.json().catch(() => ({}));
        return { success: false, error: data.message || 'Failed to send recovery code' };
      }
      return { success: true };
    } catch (err) {
      return { success: false, error: this.formatAuthError(err) };
    }
  },

  async confirmPasswordReset(email, code, newPassword) {
    try {
      const baseUrl = getBackendUrl();
      const res = await fetch(`${baseUrl}/api/v1/auth/password-reset/confirm`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          email: email.trim(),
          code: String(code || '').trim(),
          newPassword,
        }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        return { success: false, error: data.message || 'Failed to reset password' };
      }
      return { success: true };
    } catch (err) {
      return { success: false, error: err?.message || 'Password reset failed' };
    }
  },

  async updateDisplayName(name) {
    const cleanName = name.trim();
    if (!cleanName) return { success: false, error: 'Name cannot be empty' };

    try {
      if (auth.currentUser) {
        await updateProfile(auth.currentUser, { displayName: cleanName });
      }
      const user = this.getCurrentUser();
      if (user) {
        user.displayName = cleanName;
        this.setCurrentUser(user);
      }
      return { success: true };
    } catch (err) {
      return { success: false, error: this.formatAuthError(err) };
    }
  },

  async signOut() {
    this.stopHeartbeat();
    try {
      await firebaseSignOut(auth);
    } catch {}
    this.setCurrentUser(null);
    localStorage.removeItem(SESSION_ID_KEY);
    if (window.harmonixDesktop?.resetPersistentSessionId) {
      window.harmonixDesktop.resetPersistentSessionId().catch(() => {});
    }
  },

  // ---------------------------------------------------------------------------
  // Device Pairing (QR Code & 6-Digit Code)
  // ---------------------------------------------------------------------------

  async createPairingSession() {
    const baseUrl = getBackendUrl();
    try {
      const res = await fetch(`${baseUrl}/pair/session`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          clientInfo: 'Harmonix Desktop (Windows 11)',
        }),
      });

      if (!res.ok) {
        throw new Error(`Server returned ${res.status}`);
      }

      const data = await res.json();
      return {
        success: true,
        sessionId: data.sessionId,
        pairingCode: data.pairingCode,
        secret: data.secret,
        qrPayload: data.qrPayload,
        expiresAt: data.expiresAt,
      };
    } catch (err) {
      console.warn('Create pairing session failed:', err);
      // Generate standalone pairing mock for offline fallback
      const fakeSessionId = `hx_sess_${Math.random().toString(16).substring(2, 10)}`;
      const num = Math.floor(100000 + Math.random() * 900000);
      const fakeCode = `HX-${num.toString().slice(0, 3)}-${num.toString().slice(3)}`;
      return {
        success: true,
        sessionId: fakeSessionId,
        pairingCode: fakeCode,
        secret: 'local_secret',
        qrPayload: `harmonix://pair?session=${fakeSessionId}&code=${fakeCode}`,
        expiresAt: Date.now() + 300000,
        offlineFallback: true,
      };
    }
  },

  async checkPairingStatus(sessionId, secret) {
    const baseUrl = getBackendUrl();
    try {
      const res = await fetch(
        `${baseUrl}/pair/status?sessionId=${encodeURIComponent(sessionId)}&secret=${encodeURIComponent(secret)}`
      );

      if (!res.ok) return { status: 'pending' };
      const data = await res.json();

      if (data.status === 'authorized' && data.user) {
        const user = {
          ...data.user,
          idToken: data.token,
          linkedVia: 'qr',
          linkedAt: Date.now(),
        };
        this.setCurrentUser(user);
        await this.registerCurrentSession();
        this.startHeartbeat();
        return { status: 'authorized', user };
      }

      return data;
    } catch {
      return { status: 'pending' };
    }
  },

  // ---------------------------------------------------------------------------
  // Active Sessions Tracking & Control
  // ---------------------------------------------------------------------------

  async registerCurrentSession() {
    const token = await this.getIdToken();
    if (!token) return;

    if (window.harmonixDesktop?.getPersistentSessionId) {
      try {
        const persistentSid = await window.harmonixDesktop.getPersistentSessionId();
        if (persistentSid) {
          localStorage.setItem(SESSION_ID_KEY, persistentSid);
        }
      } catch {}
    }

    const baseUrl = getBackendUrl();
    const sessionId = this.getSessionId();

    try {
      await fetch(`${baseUrl}/me/sessions/register`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${token}`,
          'x-session-id': sessionId,
        },
        body: JSON.stringify({
          sessionId,
          deviceName: 'Harmonix Desktop (Windows)',
          platform: 'windows',
          clientVersion: '2.3.4',
        }),
      });
    } catch (e) {
      console.warn('Session registration notice:', e.message);
    }
  },

  async getActiveSessions() {
    const token = await this.getIdToken();
    if (!token) return [];

    const baseUrl = getBackendUrl();
    const sessionId = this.getSessionId();

    try {
      const res = await fetch(`${baseUrl}/me/sessions`, {
        headers: {
          Authorization: `Bearer ${token}`,
          'x-session-id': sessionId,
        },
      });

      if (!res.ok) {
        if (res.status === 401) {
          const errData = await res.json().catch(() => ({}));
          if (errData.error === 'session_revoked') {
            this.handleRemoteRevocation();
          }
        }
        return [];
      }

      const data = await res.json();
      return data.sessions || [];
    } catch {
      // Offline fallback: show current device
      return [
        {
          sessionId: this.getSessionId(),
          deviceName: 'Harmonix Desktop (Windows 11)',
          platform: 'windows',
          clientVersion: '2.2.1',
          ip: '127.0.0.1',
          createdAt: Date.now() - 3600000,
          lastActive: Date.now(),
          isCurrent: true,
        },
      ];
    }
  },

  async revokeSession(sessionId) {
    const token = await this.getIdToken();
    if (!token) return { success: false };

    const baseUrl = getBackendUrl();
    try {
      const res = await fetch(`${baseUrl}/me/sessions/${encodeURIComponent(sessionId)}`, {
        method: 'DELETE',
        headers: {
          Authorization: `Bearer ${token}`,
          'x-session-id': this.getSessionId(),
        },
      });
      return { success: res.ok };
    } catch {
      return { success: false };
    }
  },

  async revokeAllOtherSessions() {
    const token = await this.getIdToken();
    if (!token) return { success: false };

    const baseUrl = getBackendUrl();
    try {
      const res = await fetch(`${baseUrl}/me/sessions?allExceptCurrent=true`, {
        method: 'DELETE',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${token}`,
          'x-session-id': this.getSessionId(),
        },
        body: JSON.stringify({ currentSessionId: this.getSessionId() }),
      });
      return { success: res.ok };
    } catch {
      return { success: false };
    }
  },

  startHeartbeat() {
    this.stopHeartbeat();
    this.heartbeatTimer = setInterval(async () => {
      const token = await this.getIdToken();
      if (!token) return;

      const baseUrl = getBackendUrl();
      const sessionId = this.getSessionId();

      try {
        const res = await fetch(`${baseUrl}/me/sessions/heartbeat`, {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            Authorization: `Bearer ${token}`,
            'x-session-id': sessionId,
          },
          body: JSON.stringify({ sessionId }),
        });

        if (res.status === 401) {
          const body = await res.json().catch(() => ({}));
          if (body.error === 'session_revoked') {
            this.handleRemoteRevocation();
          }
        }
      } catch {}
    }, 10000); // Heartbeat every 10s for fast remote revocation response
  },

  stopHeartbeat() {
    if (this.heartbeatTimer) {
      clearInterval(this.heartbeatTimer);
      this.heartbeatTimer = null;
    }
  },

  handleRemoteRevocation() {
    this.stopHeartbeat();
    this.setCurrentUser(null);
    localStorage.removeItem(SESSION_ID_KEY);
    if (window.harmonixDesktop?.resetPersistentSessionId) {
      window.harmonixDesktop.resetPersistentSessionId().catch(() => {});
    }
    alert('This Harmonix Desktop session was signed out remotely from another device.');
  },

  formatAuthError(err) {
    const code = err?.code || '';
    if (code.includes('user-not-found') || code.includes('wrong-password') || code.includes('invalid-credential')) {
      return 'Invalid email or password.';
    }
    if (code.includes('email-already-in-use')) {
      return 'An account already exists with this email address.';
    }
    if (code.includes('weak-password')) {
      return 'Password must be at least 6 characters.';
    }
    if (code.includes('invalid-email')) {
      return 'Please enter a valid email address.';
    }
    if (code.includes('popup-closed-by-user')) {
      return 'Google sign-in was cancelled.';
    }
    return err?.message || 'Authentication failed. Please try again.';
  },
};

// Initialise auth listener on load
AuthService.init();
