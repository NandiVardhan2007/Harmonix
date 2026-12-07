import test from 'node:test';
import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import http from 'node:http';
import { WebSocket } from 'ws';

process.env.NODE_ENV = 'test';

const { createApp } = await import('../src/app.js');
const { setupJamWebSocket } = await import('../src/jam/jamServer.js');
const { collections } = await import('../src/db.js');

function fakeJwt(uid, email = `${uid}@harmonix.test`, name = uid) {
  const b64 = (obj) => Buffer.from(JSON.stringify(obj)).toString('base64url');
  return `${b64({ alg: 'none', typ: 'JWT' })}.${b64({ sub: uid, uid, email, name })}.dev`;
}

async function apiJson(baseUrl, path, { method = 'GET', token = null, body = null } = {}) {
  const res = await fetch(`${baseUrl}${path}`, {
    method,
    headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(body ? { 'Content-Type': 'application/json' } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  });
  const data = await res.json().catch(() => ({}));
  return { status: res.status, data };
}

function nextWsMessage(ws, predicate, timeoutMs = 4000) {
  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => {
      cleanup();
      reject(new Error('Timed out waiting for WebSocket message'));
    }, timeoutMs);

    const onMessage = (raw) => {
      let msg;
      try {
        msg = JSON.parse(String(raw));
      } catch {
        return;
      }
      if (!predicate || predicate(msg)) {
        cleanup();
        resolve(msg);
      }
    };

    const cleanup = () => {
      clearTimeout(timer);
      ws.off('message', onMessage);
    };

    ws.on('message', onMessage);
  });
}

test('Profile, live presence visible to friends, and ML taste scoring endpoints', async () => {
  const app = createApp();
  const server = http.createServer(app);
  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
  const { port } = server.address();
  const baseUrl = `http://127.0.0.1:${port}`;

  try {
    const aliceToken = fakeJwt('alice_uid', 'alice@harmonix.test', 'Alice');
    const bobToken = fakeJwt('bob_uid', 'bob@harmonix.test', 'Bob');

    // Disallowed characters in username (_, -, space, !) must fail cleanly
    const badUsername = await apiJson(baseUrl, '/api/v1/me', {
      method: 'PUT',
      token: aliceToken,
      body: { username: 'alice_music!' },
    });
    assert.equal(badUsername.status, 400);

    // Update Alice & Bob usernames using only a-z, 0-9, ., @ + test GIF avatar data URL
    const tinyGifDataUrl = 'data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7';
    const alicePut = await apiJson(baseUrl, '/api/v1/me', {
      method: 'PUT',
      token: aliceToken,
      body: { username: '@alice.07', displayName: 'Alice', avatarUrl: tinyGifDataUrl },
    });
    assert.equal(alicePut.status, 200);
    assert.equal(alicePut.data.username, '@alice.07');
    assert.equal(alicePut.data.avatarUrl, tinyGifDataUrl);

    const dupAlice = await apiJson(baseUrl, '/api/v1/me', {
      method: 'PUT',
      token: bobToken,
      body: { username: '@alice.07' },
    });
    assert.equal(dupAlice.status, 409);

    const bobPut = await apiJson(baseUrl, '/api/v1/me', {
      method: 'PUT',
      token: bobToken,
      body: { username: 'bob.2026', displayName: 'Bob' },
    });
    assert.equal(bobPut.status, 200);
    assert.equal(bobPut.data.username, 'bob.2026');

    // Bob adds Alice by username; Alice accepts
    const reqRes = await apiJson(baseUrl, '/api/v1/friends/request', {
      method: 'POST',
      token: bobToken,
      body: { username: '@alice.07' },
    });
    assert.equal(reqRes.status, 201);

    const aliceFriendsBefore = await apiJson(baseUrl, '/api/v1/friends', { token: aliceToken });
    assert.equal(aliceFriendsBefore.data.incomingRequests.length, 1);
    const requestId = aliceFriendsBefore.data.incomingRequests[0].requestId;

    const acceptRes = await apiJson(baseUrl, '/api/v1/friends/respond', {
      method: 'POST',
      token: aliceToken,
      body: { requestId, action: 'accept' },
    });
    assert.equal(acceptRes.status, 200);
    assert.equal(acceptRes.data.status, 'accepted');

    // Alice broadcasts live listening status
    const presOn = await apiJson(baseUrl, '/api/v1/me/presence', {
      method: 'PUT',
      token: aliceToken,
      body: {
        isListening: true,
        trackId: 'vid_blinding',
        title: 'Blinding Lights',
        artist: 'The Weeknd',
        album: 'After Hours',
      },
    });
    assert.equal(presOn.status, 200);
    assert.equal(presOn.data.listeningStatus.isListening, true);
    assert.equal(presOn.data.listeningStatus.title, 'Blinding Lights');

    // Bob sees Alice listening live
    const bobFriends = await apiJson(baseUrl, '/api/v1/friends', { token: bobToken });
    assert.equal(bobFriends.data.friends.length, 1);
    assert.equal(bobFriends.data.friends[0].username, '@alice.07');
    assert.equal(bobFriends.data.friends[0].listeningStatus.isListening, true);
    assert.equal(bobFriends.data.friends[0].listeningStatus.title, 'Blinding Lights');

    // Alice clears live listening status -> Bob sees not listening
    const presOff = await apiJson(baseUrl, '/api/v1/me/presence', {
      method: 'PUT',
      token: aliceToken,
      body: { isListening: false },
    });
    assert.equal(presOff.status, 200);
    const bobFriendsAfter = await apiJson(baseUrl, '/api/v1/friends', { token: bobToken });
    assert.equal(bobFriendsAfter.data.friends[0].listeningStatus.isListening, false);

    // Profile summary endpoint
    const summaryRes = await apiJson(baseUrl, '/api/v1/me/profile', { token: aliceToken });
    assert.equal(summaryRes.status, 200);
    assert.equal(summaryRes.data.user.username, '@alice.07');
    assert.equal(summaryRes.data.friendsCount, 1);

    // Taste signals + backend ML recommendation scoring
    await apiJson(baseUrl, '/api/v1/me/taste/signal', {
      method: 'POST',
      token: aliceToken,
      body: { action: 'like', trackId: 't1', artist: 'The Weeknd', genre: 'synthwave', weight: 2 },
    });
    await apiJson(baseUrl, '/api/v1/me/taste/signal', {
      method: 'POST',
      token: aliceToken,
      body: { action: 'skip', trackId: 't2', artist: 'Polka Masters', genre: 'polka', weight: 2 },
    });
    const scoreRes = await apiJson(baseUrl, '/api/v1/me/recommendations/score', {
      method: 'POST',
      token: aliceToken,
      body: {
        timeOfDay: 'night',
        candidates: [
          { trackId: 'c2', title: 'Accordion March', artist: 'Polka Masters', genres: ['polka'] },
          { trackId: 'c1', title: 'Dawn FM', artist: 'The Weeknd', genres: ['synthwave'] },
        ],
      },
    });
    assert.equal(scoreRes.status, 200);
    assert.equal(scoreRes.data.items.length, 2);
    assert.equal(scoreRes.data.items[0].trackId, 'c1');
    assert.ok(scoreRes.data.items[0].score > scoreRes.data.items[1].score);
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
});

test('Password reset OTP issuance & verification in recovery store', async () => {
  const app = createApp();
  const server = http.createServer(app);
  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
  const { port } = server.address();
  const baseUrl = `http://127.0.0.1:${port}`;

  try {
    // Store hashed recovery OTP in DB and verify /auth/otp/verify checks it
    const codeHash = crypto.createHash('sha256').update('recovery:resetuser@harmonix.test:123456').digest('hex');
    await collections.emailOtps().updateOne(
      { _id: 'recovery:resetuser@harmonix.test' },
      {
        $set: {
          codeHash,
          purpose: 'recovery',
          attempts: 0,
          createdAt: Date.now(),
          expiresAt: Date.now() + 600_000,
        },
      },
      { upsert: true },
    );

    const badOtp = await apiJson(baseUrl, '/api/v1/auth/otp/verify', {
      method: 'POST',
      body: { email: 'resetuser@harmonix.test', code: '999999', purpose: 'recovery' },
    });
    assert.equal(badOtp.status, 400);

    const goodOtp = await apiJson(baseUrl, '/api/v1/auth/otp/verify', {
      method: 'POST',
      body: { email: 'resetuser@harmonix.test', code: '123456', purpose: 'recovery' },
    });
    assert.equal(goodOtp.status, 200);
    assert.equal(goodOtp.data.verified, true);
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
});

test('Harmonix Jam WebSocket room creation, join approval, playback sync, and chat', async () => {
  const app = createApp();
  const server = http.createServer(app);
  setupJamWebSocket(server);
  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
  const { port } = server.address();
  const wsUrl = `ws://127.0.0.1:${port}/ws`;

  const hostWs = new WebSocket(wsUrl);
  const guestWs = new WebSocket(wsUrl);

  try {
    await Promise.all([
      new Promise((resolve, reject) => {
        hostWs.once('open', resolve);
        hostWs.once('error', reject);
      }),
      new Promise((resolve, reject) => {
        guestWs.once('open', resolve);
        guestWs.once('error', reject);
      }),
    ]);

    const createdPromise = nextWsMessage(hostWs, (m) => m.type === 'room_created');
    hostWs.send(JSON.stringify({ type: 'create_room', payload: { username: 'HostAlice' } }));
    const created = await createdPromise;
    assert.ok(created.payload.room_code);
    assert.ok(created.payload.session_token);
    const roomCode = created.payload.room_code;

    const joinReqPromise = nextWsMessage(hostWs, (m) => m.type === 'join_request');
    guestWs.send(JSON.stringify({ type: 'join_room', payload: { room_code: roomCode, username: 'GuestBob' } }));
    const joinReq = await joinReqPromise;
    assert.equal(joinReq.payload.username, 'GuestBob');

    const approvedPromise = nextWsMessage(guestWs, (m) => m.type === 'join_approved');
    const joinedBroadcastPromise = nextWsMessage(hostWs, (m) => m.type === 'user_joined');
    hostWs.send(JSON.stringify({ type: 'approve_join', payload: { user_id: joinReq.payload.user_id } }));
    const [approved, joined] = await Promise.all([approvedPromise, joinedBroadcastPromise]);
    assert.equal(approved.payload.room_code, roomCode);
    assert.equal(joined.payload.username, 'GuestBob');

    const syncPromise = nextWsMessage(guestWs, (m) => m.type === 'sync_playback');
    hostWs.send(
      JSON.stringify({
        type: 'playback_action',
        payload: {
          action: 'change_track',
          position: 0,
          track_info: { id: 'song_1', title: 'Starboy', artist: 'The Weeknd', duration: 230000 },
        },
      }),
    );
    const syncMsg = await syncPromise;
    assert.equal(syncMsg.payload.action, 'change_track');
    assert.equal(syncMsg.payload.track_info.title, 'Starboy');

    const chatPromise = nextWsMessage(guestWs, (m) => m.type === 'chat');
    hostWs.send(JSON.stringify({ type: 'chat', payload: { message: 'Vibe check!' } }));
    const chatMsg = await chatPromise;
    assert.equal(chatMsg.payload.message, 'Vibe check!');
    assert.equal(chatMsg.payload.username, 'HostAlice');
  } finally {
    hostWs.close();
    guestWs.close();
    await new Promise((resolve) => server.close(resolve));
  }
});
