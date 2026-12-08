import { describe, it, before, after } from 'node:test';
import assert from 'node:assert/strict';

process.env.ADMIN_API_KEY = 'test-admin-secret-key';
process.env.NODE_ENV = 'test';
process.env.MONGODB_URI = '';
process.env.R2_ACCESS_KEY_ID = '';
process.env.R2_SECRET_ACCESS_KEY = '';
process.env.BREVO_API_KEY = '';
process.env.SMTP_HOST = '';
process.env.GOOGLE_APPLICATION_CREDENTIALS = '';
process.env.FIREBASE_SERVICE_ACCOUNT_JSON = '';

const { createApp } = await import('../src/app.js');
const { connectDb, closeDb } = await import('../src/db.js');

let server;
let baseUrl;

const user1Headers = {
  Authorization: 'Bearer dev_user_one',
  'Content-Type': 'application/json',
};

const user2Headers = {
  Authorization: 'Bearer dev_user_two',
  'Content-Type': 'application/json',
};

const adminHeaders = {
  'X-Admin-Key': 'test-admin-secret-key',
  'Content-Type': 'application/json',
};

async function req(path, opts = {}) {
  const res = await fetch(`${baseUrl}${path}`, opts);
  const text = await res.text();
  let json = null;
  try {
    json = JSON.parse(text);
  } catch {
    json = text;
  }
  return { status: res.status, json, text };
}

describe('Harmonix Backend API & Admin Panel', () => {
  before(async () => {
    await connectDb();
    const app = createApp();
    await new Promise((resolve) => {
      server = app.listen(0, '127.0.0.1', () => {
        const addr = server.address();
        baseUrl = `http://127.0.0.1:${addr.port}`;
        resolve();
      });
    });
  });

  after(async () => {
    if (server) await new Promise((r) => server.close(r));
    await closeDb();
  });

  it('GET /health returns healthy', async () => {
    const r = await req('/health');
    assert.equal(r.status, 200);
    assert.equal(r.json.ok, true);
  });

  it('User profile, username, and settings CRUD', async () => {
    const me1 = await req('/me', { headers: user1Headers });
    assert.equal(me1.status, 200);
    assert.equal(me1.json._id, 'dev_user_one');

    const me2 = await req('/me', { headers: user2Headers });
    assert.equal(me2.status, 200);

    const badAvail = await req('/me/username-available?username=nandu_music', { headers: user1Headers });
    assert.equal(badAvail.json.available, false);

    const avail = await req('/me/username-available?username=@nandu.07', { headers: user1Headers });
    assert.equal(avail.json.available, true);

    const upd = await req('/me', {
      method: 'PUT',
      headers: user1Headers,
      body: JSON.stringify({ username: '@nandu.07', displayName: 'Nandu' }),
    });
    assert.equal(upd.status, 200);
    assert.equal(upd.json.username, '@nandu.07');

    const conflict = await req('/me', {
      method: 'PUT',
      headers: user2Headers,
      body: JSON.stringify({ username: '@nandu.07' }),
    });
    assert.equal(conflict.status, 409);

    const setRes = await req('/me/settings', {
      method: 'PUT',
      headers: user1Headers,
      body: JSON.stringify({ streamingQuality: '320', gaplessPlayback: true }),
    });
    assert.equal(setRes.status, 200);
    assert.equal(setRes.json.settings.streamingQuality, '320');
  });

  it('Playlists, liked songs, and library sync', async () => {
    const pl = await req('/me/playlists', {
      method: 'POST',
      headers: user1Headers,
      body: JSON.stringify({ name: 'Late Night Coding', tracks: [{ id: 't1', title: 'Track 1' }] }),
    });
    assert.equal(pl.status, 201);

    const liked = await req('/me/liked-songs/toggle', {
      method: 'POST',
      headers: user1Headers,
      body: JSON.stringify({ id: 't1', title: 'Track 1', artist: 'Artist A' }),
    });
    assert.equal(liked.status, 200);
    assert.equal(liked.json.liked, true);

    const libPut = await req('/library', {
      method: 'PUT',
      headers: user1Headers,
      body: JSON.stringify({
        doc: {
          playlists: [{ id: 'p2', name: 'Roadtrip', tracks: [] }],
          likedSongs: [{ id: 't2', title: 'Track 2' }],
          history: [],
        },
      }),
    });
    assert.equal(libPut.status, 200);
  });

  it('Stats, downloads, taste engine, and recommendations', async () => {
    const play = await req('/me/stats/play', {
      method: 'POST',
      headers: user1Headers,
      body: JSON.stringify({ trackId: 't1', title: 'Track 1', artist: 'Artist A', genre: 'Synthwave', durationMs: 180000 }),
    });
    assert.equal(play.status, 200);
    assert.equal(play.json.totalPlays, 1);

    const dl = await req('/me/downloads', {
      method: 'POST',
      headers: user1Headers,
      body: JSON.stringify({ trackId: 't1', title: 'Track 1', quality: '320', sizeBytes: 5120000 }),
    });
    assert.equal(dl.status, 201);

    const taste = await req('/me/taste/signal', {
      method: 'POST',
      headers: user1Headers,
      body: JSON.stringify({ action: 'like', trackId: 't1', artist: 'Artist A', genre: 'Synthwave' }),
    });
    assert.equal(taste.status, 200);
    assert.equal(taste.json.genres.Synthwave, 2);

    const recs = await req('/me/recommendations', {
      method: 'PUT',
      headers: user1Headers,
      body: JSON.stringify({ items: [{ id: 't9', title: 'Recommended Song' }] }),
    });
    assert.equal(recs.status, 200);
    assert.equal(recs.json.items.length, 1);
  });

  it('Friends search, request, accept, and list', async () => {
    const search = await req('/friends/search?q=nandu', { headers: user2Headers });
    assert.equal(search.status, 200);
    assert.equal(search.json.users.length, 1);

    const sendReq = await req('/friends/request', {
      method: 'POST',
      headers: user2Headers,
      body: JSON.stringify({ username: '@nandu.07' }),
    });
    assert.equal(sendReq.status, 201);

    const accept = await req('/friends/respond', {
      method: 'POST',
      headers: user1Headers,
      body: JSON.stringify({ requestId: sendReq.json.requestId, action: 'accept' }),
    });
    assert.equal(accept.status, 200);

    const list = await req('/friends', { headers: user1Headers });
    assert.equal(list.json.friends.length, 1);
  });

  it('Feedback & bug reports stored in DB', async () => {
    const fb = await req('/feedback', {
      method: 'POST',
      headers: user1Headers,
      body: JSON.stringify({
        type: 'bug',
        title: 'Equalizer preset reset',
        description: 'Preset resets after restart',
        severity: 'high',
        platform: 'windows',
      }),
    });
    assert.equal(fb.status, 201);
    assert.equal(fb.json.feedback.type, 'bug');

    const mine = await req('/feedback/mine', { headers: user1Headers });
    assert.equal(mine.json.items.length, 1);
  });

  it('OTP send & R2 graceful unconfigured response', async () => {
    const otp = await req('/auth/otp/send', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email: 'test@harmonix.app', purpose: 'signup' }),
    });
    assert.equal(otp.status, 200);

    const avatar = await req('/files/avatar', {
      method: 'POST',
      headers: user1Headers,
      body: JSON.stringify({ dataUrl: 'data:image/png;base64,iVBORw0KGgo=' }),
    });
    assert.equal(avatar.status, 503);
    assert.equal(avatar.json.error, 'r2_not_configured');
  });

  it('Admin panel UI and protected Admin API', async () => {
    const ui = await req('/admin');
    assert.equal(ui.status, 200);
    assert.ok(ui.text.includes('Harmonix Admin'));

    const unauth = await req('/admin/api/overview');
    assert.equal(unauth.status, 401);

    const overview = await req('/admin/api/overview', { headers: adminHeaders });
    assert.equal(overview.status, 200);
    assert.ok(overview.json.totals.users >= 2);
    assert.ok(overview.json.totals.totalPlays >= 1);
    assert.ok(overview.json.totals.feedbackTotal >= 1);

    const users = await req('/admin/api/users', { headers: adminHeaders });
    assert.equal(users.status, 200);
    assert.ok(users.json.users.length >= 2);

    const detail = await req('/admin/api/users/dev_user_one', { headers: adminHeaders });
    assert.equal(detail.status, 200);
    assert.equal(detail.json.profile.username, '@nandu.07');
    assert.ok(detail.json.tasteProfile);
    assert.ok(detail.json.recommendations);
    assert.ok(detail.json.stats);
  });

  it('Protects private R2 files, enforces library baseRevision, persists pairing, and blocks prod dev_ admin tokens', async () => {
    // 1. Private R2 object route requires auth and ownership
    const privUnauth = await req('/files/object/' + encodeURIComponent('uploads/dev_user_one/bug.png'));
    assert.equal(privUnauth.status, 401);

    const avatarUnauth = await req('/files/object/' + encodeURIComponent('avatars/dev_user_one/a.png'));
    assert.equal(avatarUnauth.status, 503); // passes auth gate, hits r2_not_configured in test env

    // 2. Atomic library baseRevision conflict detection
    const lib0 = await req('/library', { headers: user2Headers });
    const rev0 = lib0.json.revision || 0;
    const putOk = await req('/library', {
      method: 'PUT',
      headers: user2Headers,
      body: JSON.stringify({ baseRevision: rev0, doc: { playlists: [], likedSongs: [{ id: 's1' }], history: [] } }),
    });
    assert.equal(putOk.status, 200);
    const stalePut = await req('/library', {
      method: 'PUT',
      headers: user2Headers,
      body: JSON.stringify({ baseRevision: rev0, doc: { playlists: [], likedSongs: [], history: [] } }),
    });
    assert.equal(stalePut.status, 409);

    // 3. Pairing flow via DB-backed pairSessions
    const sess = await req('/pair/session', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ clientInfo: 'Harmonix Test' }),
    });
    assert.equal(sess.status, 200);
    assert.match(sess.json.pairingCode, /^HX-\d{3}-\d{3}$/);

    const authPair = await req('/pair/authorize', {
      method: 'POST',
      headers: user1Headers,
      body: JSON.stringify({ pairingCode: sess.json.pairingCode, deviceName: 'Pixel' }),
    });
    assert.equal(authPair.status, 200);

    const statusRes = await req(
      `/pair/status?sessionId=${encodeURIComponent(sess.json.sessionId)}&secret=${encodeURIComponent(sess.json.secret)}`,
    );
    assert.equal(statusRes.status, 200);
    assert.equal(statusRes.json.status, 'authorized');
    assert.equal(statusRes.json.user.uid, 'dev_user_one');

    // 4. Admin dev_ token blocked when config.nodeEnv === 'production'
    const { config } = await import('../src/config.js');
    const prevEnv = config.nodeEnv;
    config.nodeEnv = 'production';
    try {
      const blockedAdmin = await req('/admin/api/overview', {
        headers: { Authorization: 'Bearer dev_user_one' },
      });
      assert.equal(blockedAdmin.status, 401);
    } finally {
      config.nodeEnv = prevEnv;
    }
  });

  it('Admin UI ships switchable skins, broadcast endpoints send mails, and /sponsor exposes UPI config', async () => {
    const ui = await req('/admin');
    assert.equal(ui.status, 200);
    assert.ok(ui.text.includes('data-skin="daylight"'));
    assert.ok(ui.text.includes('data-skin="slate"'));
    assert.ok(ui.text.includes('data-skin="synth"'));
    assert.ok(ui.text.includes('sendBroadcastBtn'));

    // Broadcast recipient counts & send
    const pre = await req('/admin/api/broadcasts', { headers: adminHeaders });
    assert.equal(pre.status, 200);
    assert.ok(pre.json.audiences.all >= 1);

    const bad = await req('/admin/api/broadcast', {
      method: 'POST',
      headers: adminHeaders,
      body: JSON.stringify({ subject: '', message: 'Hi' }),
    });
    assert.equal(bad.status, 400);

    const sent = await req('/admin/api/broadcast', {
      method: 'POST',
      headers: adminHeaders,
      body: JSON.stringify({
        subject: 'Harmonix Release v3.0.0',
        message: 'Check out dedicated Profile & Friends screens.',
        audience: 'all',
      }),
    });
    assert.equal(sent.status, 200);
    assert.equal(sent.json.ok, true);
    assert.ok(sent.json.broadcast.sentCount >= 1);
    assert.equal(sent.json.broadcast.failedCount, 0);

    const after = await req('/admin/api/broadcasts', { headers: adminHeaders });
    assert.equal(after.status, 200);
    assert.ok(after.json.broadcasts.some((b) => b.subject === 'Harmonix Release v3.0.0'));

    // Sponsor UPI configuration endpoint
    const { config } = await import('../src/config.js');
    const prevUpi = config.sponsorUpiId;
    config.sponsorUpiId = 'harmonix@okicici';
    try {
      const sp = await req('/sponsor');
      assert.equal(sp.status, 200);
      assert.equal(sp.json.configured, true);
      assert.equal(sp.json.upiId, 'harmonix@okicici');
      assert.ok(sp.json.upiUri.startsWith('upi://pay?pa=harmonix%40okicici'));
    } finally {
      config.sponsorUpiId = prevUpi;
    }
  });
});
