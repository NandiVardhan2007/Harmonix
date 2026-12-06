import test from 'node:test';
import assert from 'node:assert/strict';
import { createAuthService } from './auth.js';

function harness({ status = 'approved', authError, email = 'owner@example.com', recoveryRace = false } = {}) {
  const calls = [];
  const supabase = {
    auth: {
      signInWithPassword: async () => { calls.push('password'); return authError ? { error: authError } : { data: { session: { user: { email } } }, error: null }; },
      signInWithOAuth: async () => { calls.push('oauth'); return { data: { url: 'https://accounts.google.test' }, error: null }; },
      signInWithOtp: async () => { calls.push('otp'); return { data: {}, error: null }; },
      verifyOtp: async () => { calls.push('verify-otp'); return { data: { session: { user: { email } } }, error: null }; },
      signUp: async () => { calls.push('signup'); return { data: {}, error: null }; },
      signOut: async () => { calls.push('supabase-signout'); return { error: null }; },
      setSession: async () => ({ data: {}, error: null }),
      getSession: async () => ({ data: { session: null } }),
      onAuthStateChange: () => ({ data: { subscription: { unsubscribe() {} } } }),
    },
  };
  const deviceLogin = {
    start: async (address) => { calls.push(`start:${address}`); return { request_id: 'request-1', request_secret: 'secret-1', status: 'pending' }; },
    status: async () => { calls.push('status'); return status; },
    complete: async () => { calls.push('complete'); },
      recover: async () => { calls.push('recover'); if (recoveryRace) { const error = new Error('request_not_recoverable'); error.status = 409; throw error; } },
    revokeLocal: async () => { calls.push('revoke-local'); },
  };
  return { service: createAuthService({ supabase, deviceLogin, pollInterval: 0 }), calls };
}

test('desktop login starts the approval request and waits before password auth', async () => {
  const { service, calls } = harness();
  await service.loginWithEmail('owner@example.com', 'secret');
  assert.deepEqual(calls, ['start:owner@example.com', 'status', 'password', 'complete']);
});

test('denied or expired device requests never create a Supabase session', async () => {
  for (const status of ['denied', 'expired']) {
    const { service, calls } = harness({ status });
    await assert.rejects(service.loginWithEmail('owner@example.com', 'secret'));
    assert.equal(calls.includes('password'), false);
    assert.equal(calls.includes('complete'), false);
  }
});

test('recovery OTP must be explicitly selected and verified before auth', async () => {
  const { service, calls } = harness({ status: 'pending' });
  const request = await service.startDesktopLogin('owner@example.com');
  await service.recoverDesktopLoginWithEmailOtp('owner@example.com', request, '123456');
  assert.deepEqual(calls, ['start:owner@example.com', 'otp', 'verify-otp', 'recover', 'complete']);
});

test('cancel clears pending approval without signing in', async () => {
  const { service, calls } = harness();
  const request = await service.startDesktopLogin('owner@example.com');
  await service.cancelDesktopLogin(request);
  assert.equal(service.getState().approval.status, 'cancelled');
  assert.equal(calls.includes('password'), false);
  assert.equal(calls.includes('complete'), false);
});

test('local sign-out revokes only this device session', async () => {
  const { service, calls } = harness();
  await service.signOut({ scope: 'local' });
  assert.deepEqual(calls, ['revoke-local', 'supabase-signout']);
});

test('a provider email mismatch clears Supabase state and refuses session binding', async () => {
  const { service, calls } = harness({ email: 'other@example.com' });
  await assert.rejects(service.loginWithEmail('owner@example.com', 'secret'));
  assert.equal(calls.includes('complete'), false);
  assert.equal(calls.includes('supabase-signout'), true);
});

test('an unbound Supabase auth event cannot unlock the desktop before approval completes', async () => {
  let authListener;
  const { service } = harness();
  const original = service;
  const supabase = {
    auth: {
      getSession: async () => ({ data: { session: null } }),
      onAuthStateChange: (listener) => { authListener = listener; return { data: { subscription: { unsubscribe() {} } } }; },
      signOut: async () => ({ error: null }),
    },
  };
  const guarded = createAuthService({ supabase, deviceLogin: { heartbeat: async () => {}, complete: async () => {} } });
  guarded.subscribe(() => {});
  await new Promise((resolve) => setImmediate(resolve));
  authListener('SIGNED_IN', { user: { email: 'owner@example.com' }, access_token: 'token' });
  assert.equal(guarded.getState().user, null);
  assert.equal(original.getState().user, null);
});

test('new email signup verifies the confirmation code before creating its first approved session', async () => {
  const { service, calls } = harness({ status: 'pending', email: 'new@example.com' });
  await service.signUpWithEmail('new@example.com', 'password-123');
  await service.verifySignupOtp('new@example.com', '123456');
  assert.deepEqual(calls, ['signup', 'verify-otp', 'start:new@example.com', 'recover', 'complete']);
});

test('auth subscription reconnects after React development mode remounts the provider', () => {
  let subscriptions = 0;
  const supabase = { auth: {
    onAuthStateChange: () => { subscriptions += 1; return { data: { subscription: { unsubscribe() {} } } }; },
    getSession: async () => ({ data: { session: null } }),
  } };
  const service = createAuthService({ supabase, deviceLogin: { heartbeat: async () => {} } });
  const unsubscribe = service.subscribe(() => {});
  unsubscribe();
  service.subscribe(() => {});
  assert.equal(subscriptions, 2);
});

test('email OTP can finish when Android approval wins the request race', async () => {
  const { service, calls } = harness({ status: 'approved', recoveryRace: true });
  const request = await service.startDesktopLogin('owner@example.com');
  await service.recoverDesktopLoginWithEmailOtp('owner@example.com', request, '123456');
  assert.deepEqual(calls, ['start:owner@example.com', 'otp', 'verify-otp', 'recover', 'status', 'complete']);
});

test('a previously approved desktop keeps local access when the API is temporarily offline', async () => {
  const sessionId = '10000000-0000-0000-0000-000000000001';
  const payload = Buffer.from(JSON.stringify({ session_id: sessionId })).toString('base64url');
  const session = { user: { email: 'owner@example.com' }, access_token: `e30.${payload}.sig` };
  const values = new Map([['harmonix.desktop.approved-session', sessionId]]);
  const storage = { getItem: (key) => values.get(key) || null, setItem: (key, value) => values.set(key, value), removeItem: (key) => values.delete(key) };
  let signOuts = 0;
  const service = createAuthService({
    storage,
    supabase: { auth: {
      getSession: async () => ({ data: { session } }),
      onAuthStateChange: () => ({ data: { subscription: { unsubscribe() {} } } }),
      signOut: async () => { signOuts += 1; return { error: null }; },
    } },
    deviceLogin: { heartbeat: async () => { const error = new Error('Render unavailable'); error.status = 503; throw error; } },
  });
  service.subscribe(() => {});
  await new Promise((resolve) => setImmediate(resolve));
  assert.equal(service.getState().user.email, 'owner@example.com');
  assert.equal(service.getState().serverVerified, false);
  assert.equal(signOuts, 0);
});

test('password recovery clears its temporary Supabase session when updating the password fails', async () => {
  const calls = [];
  const service = createAuthService({
    supabase: { auth: {
      verifyOtp: async () => { calls.push('verify'); return { data: { session: { user: { email: 'owner@example.com' } } }, error: null }; },
      updateUser: async () => { calls.push('update'); return { data: {}, error: new Error('weak password') }; },
      signOut: async () => { calls.push('signout'); return { error: null }; },
    } },
    deviceLogin: {},
  });
  await assert.rejects(service.verifyPasswordRecoveryOtp('owner@example.com', '123456', 'weak'));
  assert.deepEqual(calls, ['verify', 'update', 'signout']);
  assert.equal(service.getState().session, null);
});

test('periodic validation locks a desktop after its server session is revoked', async () => {
  const sessionId = '10000000-0000-0000-0000-000000000002';
  const payload = Buffer.from(JSON.stringify({ session_id: sessionId })).toString('base64url');
  const session = { user: { email: 'owner@example.com' }, access_token: `e30.${payload}.sig` };
  let heartbeats = 0;
  let signOuts = 0;
  const service = createAuthService({
    storage: { getItem: () => sessionId, setItem() {}, removeItem() {} },
    supabase: { auth: {
      getSession: async () => ({ data: { session } }),
      onAuthStateChange: () => ({ data: { subscription: { unsubscribe() {} } } }),
      signOut: async () => { signOuts += 1; return { error: null }; },
    } },
    deviceLogin: { heartbeat: async () => { heartbeats += 1; if (heartbeats > 1) { const error = new Error('session_not_active'); error.status = 409; throw error; } } },
  });
  service.subscribe(() => {});
  await new Promise((resolve) => setImmediate(resolve));
  assert.equal(service.getState().user.email, 'owner@example.com');
  await service.validateSession();
  assert.equal(service.getState().user, null);
  assert.equal(signOuts, 1);
});

test('pending approval is restored after the app reopens for its OAuth deep-link callback', async () => {
  const values = new Map();
  const storage = { getItem: (key) => values.get(key) || null, setItem: (key, value) => values.set(key, value), removeItem: (key) => values.delete(key) };
  const supabase = { auth: { onAuthStateChange: () => ({ data: { subscription: { unsubscribe() {} } } }), getSession: async () => ({ data: { session: null } }) } };
  const deviceLogin = { start: async () => ({ request_id: 'request-1', request_secret: 'secret-1', status: 'pending', expires_at: new Date(Date.now() + 60_000).toISOString() }) };
  const firstRun = createAuthService({ supabase, deviceLogin, storage });
  await firstRun.startDesktopLogin('owner@example.com');
  const reopened = createAuthService({ supabase, deviceLogin, storage });
  assert.equal(reopened.getState().approval.request_id, 'request-1');
  assert.equal(reopened.getState().approval.request_secret, 'secret-1');
});

test('a different Supabase session event cannot replace the session already approved on this desktop', async () => {
  const makeSession = (id, email) => {
    const payload = Buffer.from(JSON.stringify({ session_id: id })).toString('base64url');
    return { user: { email }, access_token: `e30.${payload}.sig` };
  };
  const first = makeSession('10000000-0000-0000-0000-000000000011', 'owner@example.com');
  const second = makeSession('20000000-0000-0000-0000-000000000022', 'other@example.com');
  let authListener;
  const service = createAuthService({
    supabase: { auth: {
      getSession: async () => ({ data: { session: first } }),
      onAuthStateChange: (listener) => { authListener = listener; return { data: { subscription: { unsubscribe() {} } } }; },
      signOut: async () => ({ error: null }),
    } },
    deviceLogin: { heartbeat: async () => {} },
  });
  service.subscribe(() => {});
  await new Promise((resolve) => setImmediate(resolve));
  authListener('SIGNED_IN', second);
  assert.equal(service.getState().user.email, 'owner@example.com');
  assert.equal(service.getCurrentSessionId(), '10000000-0000-0000-0000-000000000011');
});
