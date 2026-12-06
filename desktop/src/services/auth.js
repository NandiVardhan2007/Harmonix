export const APPROVED_SESSION_MARKER_KEY = 'harmonix.desktop.approved-session';
const PENDING_LOGIN_REQUEST_KEY = 'harmonix.desktop.pending-login';

const initialState = () => ({ user: null, session: null, loading: true, approval: null, serverVerified: false });

function getSessionId(session) {
  try {
    const segment = session.access_token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
    return JSON.parse(atob(segment.padEnd(Math.ceil(segment.length / 4) * 4, '='))).session_id || null;
  } catch { return null; }
}

export function createAuthService({ supabase, deviceLogin, pollInterval = 1500, sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms)), storage = null }) {
  const sessionStorage = storage || (typeof window !== 'undefined' ? window.localStorage : null);
  const clearApprovedMarker = () => { try { sessionStorage?.removeItem(APPROVED_SESSION_MARKER_KEY); } catch {} };
  const markApprovedSession = (session) => { const id = getSessionId(session); if (id) { try { sessionStorage?.setItem(APPROVED_SESSION_MARKER_KEY, id); } catch {} } };
  const clearPendingRequest = () => { try { sessionStorage?.removeItem(PENDING_LOGIN_REQUEST_KEY); } catch {} };
  function restorePendingRequest() {
    try {
      const request = JSON.parse(sessionStorage?.getItem(PENDING_LOGIN_REQUEST_KEY) || 'null');
      if (!request?.request_id || !request?.request_secret || Date.parse(request.expires_at || '') <= Date.now()) {
        clearPendingRequest();
        return null;
      }
      return { ...request, status: 'pending' };
    } catch { return null; }
  }
  let pendingRequest = restorePendingRequest();
  let state = { ...initialState(), approval: pendingRequest };
  let subscription = null;
  const listeners = new Set();
  const publish = () => listeners.forEach((listener) => listener({ ...state }));
  const setApproval = (approval) => {
    state = { ...state, approval };
    if (approval?.request_secret && !['cancelled', 'expired', 'denied', 'complete'].includes(approval.status)) {
      try { sessionStorage?.setItem(PENDING_LOGIN_REQUEST_KEY, JSON.stringify(approval)); } catch {}
    } else if (approval?.status) clearPendingRequest();
    publish();
  };

  async function awaitApproval(request) {
    if (!request?.request_id || !request?.request_secret) throw new Error('Start device approval before signing in.');
    let delay = Math.max(0, pollInterval);
    const requestExpiry = Date.parse(request.expires_at || '');
    const deadline = Number.isFinite(requestExpiry) ? requestExpiry : Date.now() + 10 * 60 * 1000;
    while (true) {
      if (Date.now() >= deadline) {
        pendingRequest = null;
        setApproval({ ...request, status: 'expired' });
        throw new Error('This sign-in request expired. Please try again.');
      }
      const status = await deviceLogin.status(request);
      if (pendingRequest?.request_id !== request.request_id) throw new Error('This sign-in request was cancelled.');
      setApproval({ ...request, status });
      if (status === 'approved') return request;
      if (status === 'denied' || status === 'expired') {
        pendingRequest = null;
        throw new Error(status === 'denied' ? 'This sign-in request was denied.' : 'This sign-in request expired. Please try again.');
      }
      await sleep(delay);
      delay = Math.min(delay ? Math.ceil(delay * 1.7) : 0, 10_000);
    }
  }

  async function bindApprovedSession(session, request, { emailOtpRecovery = false } = {}) {
    if (!session?.user || !request?.request_secret) throw new Error('An approved sign-in request is required.');
    const expectedEmail = request.email?.trim().toLowerCase();
    const actualEmail = session.user.email?.trim().toLowerCase();
    if (expectedEmail && expectedEmail !== actualEmail) {
      await supabase.auth.signOut({ scope: 'local' });
      clearApprovedMarker();
      state = { ...state, user: null, session: null };
      publish();
      throw new Error('The signed-in account does not match the approved email address.');
    }
    try {
      if (emailOtpRecovery) {
        try {
          await deviceLogin.recover(request, session);
        } catch (error) {
          if (error.status !== 409 || await deviceLogin.status(request) !== 'approved') throw error;
        }
      }
      await deviceLogin.complete(request, session);
    } catch (error) {
      await supabase.auth.signOut({ scope: 'local' });
      state = { ...state, user: null, session: null, loading: false };
      publish();
      throw error;
    }
    pendingRequest = null;
    clearPendingRequest();
    markApprovedSession(session);
    state = { ...state, user: session.user, session, approval: { ...request, status: 'complete' }, loading: false, serverVerified: true };
    publish();
    return session;
  }

  async function ensureApproval(request) {
    const approved = request || pendingRequest;
    if (!approved) throw new Error('Start device approval before signing in.');
    if (approved.status !== 'approved') await awaitApproval(approved);
    return approved;
  }

  return {
    getState: () => ({ ...state }),
    async refreshApproval(request = pendingRequest) {
      if (!request) return null;
      const expiry = Date.parse(request.expires_at || '');
      if (Number.isFinite(expiry) && expiry <= Date.now()) {
        if (pendingRequest?.request_id === request.request_id) pendingRequest = null;
        setApproval({ ...request, status: 'expired' });
        return 'expired';
      }
      const status = await deviceLogin.status(request);
      if (pendingRequest?.request_id !== request.request_id) return null;
      setApproval({ ...request, status });
      if (status === 'denied' || status === 'expired') pendingRequest = null;
      return status;
    },
    subscribe(callback) {
      listeners.add(callback);
      callback({ ...state });
      if (!subscription) {
        subscription = supabase.auth.onAuthStateChange((_event, session) => {
          if (!session) {
            clearApprovedMarker();
            state = { ...state, user: null, session: null, loading: false, serverVerified: false };
          } else if (state.session && getSessionId(session) === getSessionId(state.session)) {
            state = { ...state, session, user: session.user, loading: false };
          }
          publish();
        }).data?.subscription;
        Promise.resolve(supabase.auth.getSession()).then(({ data, error }) => {
          if (error) throw error;
          const session = data.session || null;
          if (session) return deviceLogin.heartbeat(session).then(() => {
            markApprovedSession(session);
            state = { ...state, user: session.user, session, loading: false, serverVerified: true };
            publish();
          }).catch(async (error) => {
            let marker = null;
            try { marker = sessionStorage?.getItem(APPROVED_SESSION_MARKER_KEY); } catch {}
            const sessionId = getSessionId(session);
            if (![401, 403, 409].includes(error.status) && sessionId && marker === sessionId) {
              state = { ...state, user: session.user, session, loading: false, serverVerified: false };
              publish();
              return;
            }
            clearApprovedMarker();
            await supabase.auth.signOut({ scope: 'local' });
            state = { ...state, user: null, session: null, loading: false, serverVerified: false };
            publish();
          });
          state = { ...state, user: null, session: null, loading: false, serverVerified: false };
          publish();
        }).catch(() => { state = { ...state, loading: false }; publish(); });
      }
      return () => {
        listeners.delete(callback);
        if (listeners.size === 0) {
          subscription?.unsubscribe?.();
          subscription = null;
        }
      };
    },
    async startDesktopLogin(email, deviceInfo = {}) {
      const normalizedEmail = email?.trim().toLowerCase();
      if (!normalizedEmail) throw new Error('Enter your email address to continue.');
      const request = await deviceLogin.start(normalizedEmail, deviceInfo);
      pendingRequest = { ...request, email: normalizedEmail, status: request.status || 'pending' };
      setApproval(pendingRequest);
      return pendingRequest;
    },
    async loginWithEmail(email, password, approvedRequest) {
      const request = approvedRequest || pendingRequest || await this.startDesktopLogin(email);
      return this.signInWithEmail(email, password, request);
    },
    async signInWithEmail(email, password, approvedRequest) {
      const request = await ensureApproval(approvedRequest);
      const { data, error } = await supabase.auth.signInWithPassword({ email, password });
      if (error) throw error;
      await bindApprovedSession(data.session, request);
      return data;
    },
    async signUpWithEmail(email, password, approvedRequest) {
      const request = approvedRequest ? await ensureApproval(approvedRequest) : null;
      const { data, error } = await supabase.auth.signUp({ email, password, options: { emailRedirectTo: 'harmonix://auth/callback' } });
      if (error) throw error;
      if (data.session) {
        const signupRequest = request || await this.startDesktopLogin(email);
        await bindApprovedSession(data.session, signupRequest, { emailOtpRecovery: !request });
      }
      return data;
    },
    async verifySignupOtp(email, token, request = pendingRequest) {
      const { data, error } = await supabase.auth.verifyOtp({ email: email.trim().toLowerCase(), token, type: 'signup' });
      if (error) throw error;
      const signupRequest = request || await this.startDesktopLogin(email);
      await bindApprovedSession(data.session, signupRequest, { emailOtpRecovery: !request });
      return data;
    },
    async recoverDesktopLoginWithEmailOtp(email, request, token) {
      const approvedRequest = request || pendingRequest;
      if (!approvedRequest) throw new Error('Start device approval before using email recovery.');
      const normalizedEmail = email.trim().toLowerCase();
      const { error: sendError } = await supabase.auth.signInWithOtp({ email: normalizedEmail, options: { shouldCreateUser: false } });
      if (sendError) throw sendError;
      if (!token) return { sent: true };
      return this.verifyDesktopLoginEmailOtp(normalizedEmail, approvedRequest, token);
    },
    async requestDesktopLoginEmailOtp(email, request = pendingRequest) {
      if (!request) throw new Error('Start device approval before using email recovery.');
      const { error } = await supabase.auth.signInWithOtp({ email: email.trim().toLowerCase(), options: { shouldCreateUser: false } });
      if (error) throw error;
      return { sent: true };
    },
    async verifyDesktopLoginEmailOtp(email, request = pendingRequest, token) {
      const approvedRequest = request || pendingRequest;
      if (!approvedRequest) throw new Error('Start device approval before using email recovery.');
      const normalizedEmail = email.trim().toLowerCase();
      const { data, error } = await supabase.auth.verifyOtp({ email: normalizedEmail, token, type: 'email' });
      if (error) throw error;
      approvedRequest.email = normalizedEmail;
      await bindApprovedSession(data.session, approvedRequest, { emailOtpRecovery: true });
      return data;
    },
    async sendPasswordRecovery(email) {
      const { data, error } = await supabase.auth.resetPasswordForEmail(email, { redirectTo: 'harmonix://auth/callback' });
      if (error) throw error;
      return data;
    },
    async verifyPasswordRecoveryOtp(email, token, newPassword) {
      const { data, error } = await supabase.auth.verifyOtp({ email: email.trim().toLowerCase(), token, type: 'recovery' });
      if (error) throw error;
      let result;
      try {
        result = await supabase.auth.updateUser({ password: newPassword });
        if (result.error) throw result.error;
      } catch (updateError) {
        await supabase.auth.signOut({ scope: 'local' });
        clearApprovedMarker();
        state = { ...state, user: null, session: null, loading: false, serverVerified: false };
        publish();
        throw updateError;
      }
      await supabase.auth.signOut({ scope: 'local' });
      clearApprovedMarker();
      state = { ...state, user: null, session: null, loading: false, serverVerified: false };
      publish();
      return result.data;
    },
    async signInWithGoogle(email, approvedRequest) {
      const request = await ensureApproval(approvedRequest);
      pendingRequest = { ...request, email: email.trim().toLowerCase() };
      const { data, error } = await supabase.auth.signInWithOAuth({ provider: 'google', options: { redirectTo: 'harmonix://auth/callback', skipBrowserRedirect: true, queryParams: { access_type: 'offline', prompt: 'consent' } } });
      if (error) throw error;
      return data;
    },
    async handleOAuthCallback(url) {
      const callback = new URL(url);
      if (callback.protocol !== 'harmonix:' || callback.hostname !== 'auth' || callback.pathname !== '/callback') return false;
      const code = callback.searchParams.get('code');
      if (!code) throw new Error('The Google sign-in callback did not include an authorization code.');
      const request = await ensureApproval(pendingRequest);
      const { data, error } = await supabase.auth.exchangeCodeForSession(code);
      if (error) throw error;
      await bindApprovedSession(data.session, request);
      return true;
    },
    async cancelDesktopLogin(request = pendingRequest) {
      if (request) await deviceLogin.cancel?.(request);
      pendingRequest = null;
      setApproval({ ...(request || {}), status: 'cancelled' });
    },
    async signOut({ scope = 'local', revoke = true } = {}) {
      let revokeError = null;
      if (scope === 'local' && revoke) {
        try { await deviceLogin.revokeLocal?.(state.session); } catch (error) { revokeError = error; }
      }
      const { error } = await supabase.auth.signOut({ scope });
      clearApprovedMarker();
      state = { ...state, user: null, session: null, approval: null, loading: false, serverVerified: false };
      clearPendingRequest();
      publish();
      if (error) throw error;
      if (revokeError) throw revokeError;
    },
    listSessions: () => deviceLogin.list(state.session),
    revokeSession: (sessionId) => deviceLogin.revoke(state.session, sessionId),
    revokeOtherSessions: () => deviceLogin.revokeOthers(state.session),
    async validateSession() {
      const session = state.session;
      if (!session) return false;
      try {
        await deviceLogin.heartbeat(session);
        if (getSessionId(state.session) === getSessionId(session)) {
          markApprovedSession(session);
          state = { ...state, session, user: session.user, serverVerified: true };
          publish();
        }
        return true;
      } catch (error) {
        if ([401, 403, 409].includes(error.status)) {
          clearApprovedMarker();
          await supabase.auth.signOut({ scope: 'local' });
          state = { ...state, user: null, session: null, loading: false, serverVerified: false };
        } else {
          state = { ...state, serverVerified: false };
        }
        publish();
        return false;
      }
    },
    getCurrentSessionId() {
      return getSessionId(state.session);
    },
    dispose() { subscription?.unsubscribe?.(); subscription = null; listeners.clear(); },
  };
}
