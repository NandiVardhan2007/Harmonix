function createSessions() {
  return {
    async register(_userId, sessionId, metadata, client) {
      const registered = await client.request('rpc/register_device_session', {
        method: 'POST', body: JSON.stringify({
          p_session_id: sessionId,
          p_device_name: metadata.device_name,
          p_device_type: metadata.device_type,
        }),
      });
      if (!registered) return null;
      return { id: sessionId, ...metadata, status: 'approved' };
    },
    async heartbeat(_userId, _sessionId, client) {
      return client.request('rpc/heartbeat_device_session', { method: 'POST', body: '{}' });
    },
    async list(_userId, client) {
      const params = new URLSearchParams({ select: 'id,device_name,device_type,status,last_seen_at,expires_at,created_at', status: 'eq.approved', revoked_at: 'is.null', expires_at: `gt.${new Date().toISOString()}`, order: 'last_seen_at.desc.nullslast' });
      return (await client.request(`device_sessions?${params}`)) || [];
    },
    async revoke(_userId, _currentSessionId, targetSessionId, client) {
      return client.request('rpc/revoke_device_session', {
        method: 'POST', body: JSON.stringify({ p_session_id: targetSessionId }),
      });
    },
    async revokeOthers(_userId, _currentSessionId, client) {
      return client.request('rpc/revoke_other_device_sessions', { method: 'POST', body: '{}' });
    },
  };
}

function createPushDevices() {
  return {
    async register(userId, sessionId, device, client) {
      const params = new URLSearchParams({ on_conflict: 'user_id,token' });
      await client.request(`push_devices?${params}`, {
        method: 'POST',
        headers: { prefer: 'resolution=merge-duplicates,return=minimal' },
        body: JSON.stringify({ user_id: userId, session_id: sessionId, token: device.token, platform: device.platform }),
      });
    },
    async remove(userId, sessionId, token, client) {
      const params = new URLSearchParams({ user_id: `eq.${userId}`, session_id: `eq.${sessionId}`, token: `eq.${token}` });
      await client.request(`push_devices?${params}`, { method: 'DELETE' });
    },
  };
}

module.exports = { createSessions, createPushDevices };
