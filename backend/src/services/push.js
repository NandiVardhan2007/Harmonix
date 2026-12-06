const crypto = require('node:crypto');

function base64url(value) {
  return Buffer.from(value).toString('base64url');
}

function parseServiceAccount(value) {
  if (!value) return null;
  try { return JSON.parse(value); } catch { throw new Error('FCM service account must be JSON'); }
}

function createPushService({ serviceAccount = parseServiceAccount(process.env.FCM_SERVICE_ACCOUNT_JSON), fetchImpl = fetch, adminClient } = {}) {
  let cachedToken;
  async function getAccessToken() {
    if (!serviceAccount?.client_email || !serviceAccount?.private_key || !serviceAccount?.project_id) return null;
    if (cachedToken && cachedToken.expiresAt > Date.now() + 60_000) return cachedToken.value;
    const issuedAt = Math.floor(Date.now() / 1000);
    const header = base64url(JSON.stringify({ alg: 'RS256', typ: 'JWT' }));
    const claims = base64url(JSON.stringify({
      iss: serviceAccount.client_email,
      scope: 'https://www.googleapis.com/auth/firebase.messaging',
      aud: 'https://oauth2.googleapis.com/token',
      iat: issuedAt,
      exp: issuedAt + 3600,
    }));
    const signingInput = `${header}.${claims}`;
    const signature = crypto.sign('RSA-SHA256', Buffer.from(signingInput), serviceAccount.private_key).toString('base64url');
    const response = await fetchImpl('https://oauth2.googleapis.com/token', {
      method: 'POST', headers: { 'content-type': 'application/x-www-form-urlencoded' },
      body: new URLSearchParams({ grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer', assertion: `${signingInput}.${signature}` }),
    });
    if (!response.ok) throw new Error('FCM authorization failed');
    const body = await response.json();
    cachedToken = { value: body.access_token, expiresAt: Date.now() + Number(body.expires_in || 3600) * 1000 };
    return cachedToken.value;
  }

  return {
    async notifyRequest(userId, requestId) {
      if (!adminClient || !serviceAccount?.project_id) return;
      const params = new URLSearchParams({ select: 'id,token', user_id: `eq.${userId}`, platform: 'eq.android' });
      const devices = await adminClient.request(`push_devices?${params}`);
      await Promise.allSettled((devices || []).map(async (device) => {
        try {
          await sendPushMessage({ token: device.token, requestId, projectId: serviceAccount.project_id, getAccessToken, fetchImpl });
        } catch (error) {
          if (error.invalidToken) {
            const remove = new URLSearchParams({ id: `eq.${device.id}` });
            await adminClient.request(`push_devices?${remove}`, { method: 'DELETE' }).catch(() => {});
          }
        }
      }));
    },
  };
}

async function sendPushMessage({ token, requestId = 'opaque-request', projectId = 'project', accessToken, getAccessToken, fetchImpl = fetch, onInvalidToken } = {}) {
  const bearer = accessToken || await getAccessToken?.();
  if (!bearer) return false;
  const response = await fetchImpl(`https://fcm.googleapis.com/v1/projects/${encodeURIComponent(projectId)}/messages:send`, {
    method: 'POST',
    headers: { authorization: `Bearer ${bearer}`, 'content-type': 'application/json' },
    body: JSON.stringify({ message: { token, data: { request_id: requestId } } }),
  });
  if (response.ok) return true;
  const body = await response.json().catch(() => ({}));
  const details = body?.error?.details || [];
  const invalidToken = body?.error?.status === 'UNREGISTERED' || details.some((item) => item.errorCode === 'UNREGISTERED');
  if (invalidToken) {
    await onInvalidToken?.(token);
    const error = new Error('FCM registration token is invalid'); error.invalidToken = true; throw error;
  }
  const error = new Error('FCM delivery failed'); error.status = response.status; throw error;
}

module.exports = { createPushService, sendPushMessage, parseServiceAccount };
