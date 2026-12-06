const express = require('express');

function asyncRoute(handler) {
  return (req, res) => Promise.resolve(handler(req, res)).catch(() => res.status(503).json({ error: 'service_unavailable' }));
}

function createAccountRouter({ account } = {}) {
  const router = express.Router();
  router.get('/export', asyncRoute(async (req, res) => res.json(await account.export(req.userId, req.supabase))));
  router.delete('/', asyncRoute(async (req, res) => {
    await account.delete(req.userId);
    return res.status(204).end();
  }));
  return router;
}

function createAccountService({ adminClient } = {}) {
  return {
    async export(userId, client) {
      const id = `eq.${userId}`;
      const [profiles, libraries, feedback, contacts, crashes] = await Promise.all([
        client.request(`profiles?${new URLSearchParams({ select: 'id,display_name,avatar_url,created_at,updated_at', id })}`),
        client.request(`libraries?${new URLSearchParams({ select: 'revision,data,updated_at', user_id: id, title: 'eq.harmonix-cloud-sync-v1', limit: '1' })}`),
        client.request(`feedback?${new URLSearchParams({ select: 'id,message,created_at', user_id: id, order: 'created_at.desc' })}`),
        client.request(`contact_messages?${new URLSearchParams({ select: 'id,name,email,message,created_at', user_id: id, order: 'created_at.desc' })}`),
        client.request(`crash_reports?${new URLSearchParams({ select: 'id,report,created_at', user_id: id, order: 'created_at.desc' })}`),
      ]);
      const library = libraries?.[0];
      return {
        exportedAt: new Date().toISOString(),
        profile: profiles?.[0] || null,
        library: { revision: Number(library?.revision || 0), doc: library?.data || { version: 1, likes: [], playlists: [], history: [], preferences: {}, tombstones: [] } },
        support: { feedback: feedback || [], contactMessages: contacts || [], crashReports: crashes || [] },
      };
    },

    async delete(userId) {
      if (!adminClient?.deleteAuthUser) throw new Error('Account deletion is not configured');
      await adminClient.deleteAuthUser(userId);
    },
  };
}

module.exports = { createAccountRouter, createAccountService };
