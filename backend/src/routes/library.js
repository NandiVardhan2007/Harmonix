const express = require('express');
const { SYNC_TITLE } = require('../services/library');

function asyncRoute(handler) {
  return (req, res) => Promise.resolve(handler(req, res)).catch(() => res.status(503).json({ error: 'service_unavailable' }));
}

function createLibraryRouter({ library } = {}) {
  const router = express.Router();

  router.get('/', asyncRoute(async (req, res) => {
    const result = await library.read(req.userId, req.supabase);
    return res.json(result);
  }));

  router.put('/', asyncRoute(async (req, res) => {
    const { baseRevision, doc } = req.body || {};
    if (!Number.isSafeInteger(baseRevision) || baseRevision < 0 || !doc || typeof doc !== 'object' || Array.isArray(doc)) {
      return res.status(400).json({ error: 'invalid_document' });
    }
    const bytes = Buffer.byteLength(JSON.stringify(doc));
    if (bytes > 512 * 1024) return res.status(413).json({ error: 'document_too_large' });
    const result = await library.write(req.userId, req.supabase, baseRevision, doc);
    if (result.conflict) return res.status(409).json({ revision: result.revision, doc: result.doc });
    return res.json({ revision: result.revision, doc: result.doc });
  }));

  return router;
}

module.exports = { createLibraryRouter, SYNC_TITLE };
