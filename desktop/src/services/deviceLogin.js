const API_BASE = (import.meta.env?.VITE_HARMONIX_API_URL || '').replace(/\/$/, '');

async function api(path, { method = 'GET', token, secret, body } = {}) {
  if (!API_BASE) throw new Error('Harmonix account services are not configured.');
  const headers = { accept: 'application/json' };
  if (body !== undefined) headers['content-type'] = 'application/json';
  if (token) headers.authorization = `Bearer ${token}`;
  if (secret) headers['x-request-secret'] = secret;
  const response = await fetch(`${API_BASE}/api/v1${path}`, {
    method, headers, body: body === undefined ? undefined : JSON.stringify(body),
    ...(typeof AbortSignal?.timeout === 'function' ? { signal: AbortSignal.timeout(15_000) } : {}),
  });
  if (!response.ok) {
    const detail = await response.json().catch(() => ({}));
    const error = new Error(detail.error || `Account request failed (${response.status}).`);
    error.status = response.status;
    error.details = detail;
    throw error;
  }
  return response.status === 204 ? null : response.json();
}

export function createDeviceLoginService({ apiRequest = api } = {}) {
  return {
    async start(email, deviceInfo = {}) {
      const result = await apiRequest('/device-login-requests/start', {
        method: 'POST', body: { email, device: { name: deviceInfo.name || `${navigator.userAgentData?.platform || navigator.platform || 'Desktop'} app`, type: 'desktop' } },
      });
      return result;
    },
    async status(request) {
      const result = await apiRequest(`/device-login-requests/${encodeURIComponent(request.request_id)}/status`, { secret: request.request_secret });
      return result.status;
    },
    complete(request, session) {
      return apiRequest('/device-login-requests/complete', { method: 'POST', token: session.access_token, body: { request_secret: request.request_secret } });
    },
    recover(request, session) {
      return apiRequest(`/device-login-requests/${encodeURIComponent(request.request_id)}/recover`, { method: 'POST', token: session.access_token, body: { request_secret: request.request_secret } });
    },
    cancel() { /* Requests expire automatically; the API intentionally has no unauthenticated cancel route. */ },
    revokeLocal(session) {
      if (!session?.access_token) return Promise.resolve();
      let id;
      try {
        const segment = session.access_token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
        id = JSON.parse(atob(segment.padEnd(Math.ceil(segment.length / 4) * 4, '='))).session_id;
      } catch { return Promise.resolve(); }
      return id ? apiRequest(`/me/sessions/${encodeURIComponent(id)}`, { method: 'DELETE', token: session.access_token }) : Promise.resolve();
    },
    list(session) { return apiRequest('/me/sessions', { token: session?.access_token }).then((result) => result.sessions || []); },
    revoke(session, sessionId) { return apiRequest(`/me/sessions/${encodeURIComponent(sessionId)}`, { method: 'DELETE', token: session?.access_token }); },
    revokeOthers(session) { return apiRequest('/me/sessions?scope=others', { method: 'DELETE', token: session?.access_token }); },
    heartbeat(session) { return apiRequest('/me/sessions/heartbeat', { method: 'POST', token: session?.access_token }); },
    getLibrary(session) { return apiRequest('/library', { token: session?.access_token }); },
    putLibrary(session, baseRevision, doc) { return apiRequest('/library', { method: 'PUT', token: session?.access_token, body: { baseRevision, doc } }); },
    exportAccount(session) { return apiRequest('/me/export', { token: session?.access_token }); },
    deleteAccount(session) { return apiRequest('/me', { method: 'DELETE', token: session?.access_token }); },
  };
}

export const deviceLogin = createDeviceLoginService();
