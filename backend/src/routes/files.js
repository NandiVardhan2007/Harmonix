import crypto from 'node:crypto';
import { Router } from 'express';
import { collections } from '../db.js';
import { requireAuth } from '../middleware/auth.js';
import {
  isR2Configured,
  uploadBufferToR2,
  createPresignedUploadUrl,
  createPresignedDownloadUrl,
  deleteFromR2,
} from '../r2.js';

export const filesRouter = Router();

function parseBase64Payload(raw, fallbackMime = 'application/octet-stream') {
  if (!raw || typeof raw !== 'string') return null;
  const match = raw.match(/^data:([^;]+);base64,(.+)$/);
  if (match) {
    return {
      contentType: match[1],
      buffer: Buffer.from(match[2], 'base64'),
    };
  }
  return {
    contentType: fallbackMime,
    buffer: Buffer.from(raw, 'base64'),
  };
}

function extFromMime(mime) {
  const map = {
    'image/jpeg': 'jpg',
    'image/jpg': 'jpg',
    'image/png': 'png',
    'image/webp': 'webp',
    'image/gif': 'gif',
    'audio/mpeg': 'mp3',
    'audio/mp4': 'm4a',
    'audio/flac': 'flac',
    'application/json': 'json',
    'text/plain': 'txt',
  };
  return map[String(mime).toLowerCase()] || 'bin';
}

function sanitizeFilename(name) {
  return String(name || 'file')
    .replace(/[^a-zA-Z0-9._-]/g, '_')
    .slice(0, 80);
}

/**
 * POST /files/avatar
 * Uploads a profile picture to Cloudflare R2 and updates user's avatarUrl + avatarKey.
 * Accepts JSON { dataUrl | base64, contentType }.
 */
filesRouter.post('/avatar', requireAuth, async (req, res, next) => {
  try {
    if (!isR2Configured()) {
      return res.status(503).json({
        error: 'r2_not_configured',
        message: 'Cloudflare R2 storage is not configured on the server.',
      });
    }

    const parsed = parseBase64Payload(req.body?.dataUrl || req.body?.base64, req.body?.contentType || 'image/jpeg');
    if (!parsed || !parsed.buffer.length) {
      return res.status(400).json({ error: 'missing_file', message: 'Base64 image dataUrl is required.' });
    }
    if (!parsed.contentType.startsWith('image/')) {
      return res.status(400).json({ error: 'invalid_type', message: 'Profile picture must be an image.' });
    }
    if (parsed.buffer.length > 5 * 1024 * 1024) {
      return res.status(413).json({ error: 'file_too_large', message: 'Profile picture must be under 5MB.' });
    }

    const uid = req.user.uid;
    const ext = extFromMime(parsed.contentType);
    const key = `avatars/${uid}/${Date.now()}-${crypto.randomBytes(4).toString('hex')}.${ext}`;

    const uploaded = await uploadBufferToR2({
      key,
      buffer: parsed.buffer,
      contentType: parsed.contentType,
      metadata: { uid, purpose: 'avatar' },
    });

    const users = collections.users();
    const existing = await users.findOne({ _id: uid });
    if (existing?.avatarKey && existing.avatarKey !== uploaded.key) {
      deleteFromR2(existing.avatarKey).catch(() => {});
      collections.files().deleteOne({ _id: existing.avatarKey }).catch(() => {});
    }

    const now = Date.now();
    await users.updateOne(
      { _id: uid },
      { $set: { avatarUrl: uploaded.url, avatarKey: uploaded.key, updatedAt: now } },
      { upsert: true },
    );

    await collections.files().insertOne({
      _id: uploaded.key,
      uid,
      key: uploaded.key,
      url: uploaded.url,
      purpose: 'avatar',
      contentType: uploaded.contentType,
      sizeBytes: uploaded.size,
      createdAt: now,
    });

    res.status(201).json({ ok: true, avatarUrl: uploaded.url, key: uploaded.key });
  } catch (err) {
    next(err);
  }
});

/**
 * POST /files/upload
 * Uploads any remaining file (bug screenshot, playlist cover, export, etc.) to Cloudflare R2.
 */
filesRouter.post('/upload', requireAuth, async (req, res, next) => {
  try {
    if (!isR2Configured()) {
      return res.status(503).json({
        error: 'r2_not_configured',
        message: 'Cloudflare R2 storage is not configured on the server.',
      });
    }

    const { dataUrl, base64, contentType = 'application/octet-stream', filename = 'upload', purpose = 'general' } =
      req.body || {};
    const parsed = parseBase64Payload(dataUrl || base64, contentType);
    if (!parsed || !parsed.buffer.length) {
      return res.status(400).json({ error: 'missing_file', message: 'Base64 file data is required.' });
    }

    const uid = req.user.uid;
    const cleanPurpose = sanitizeFilename(purpose || 'general');
    const cleanName = sanitizeFilename(filename);
    const key = `uploads/${uid}/${cleanPurpose}/${Date.now()}-${cleanName}`;

    const uploaded = await uploadBufferToR2({
      key,
      buffer: parsed.buffer,
      contentType: parsed.contentType,
      metadata: { uid, purpose: cleanPurpose },
    });

    const now = Date.now();
    await collections.files().insertOne({
      _id: uploaded.key,
      uid,
      key: uploaded.key,
      url: uploaded.url,
      purpose: cleanPurpose,
      contentType: uploaded.contentType,
      sizeBytes: uploaded.size,
      createdAt: now,
    });

    res.status(201).json({ ok: true, file: uploaded });
  } catch (err) {
    next(err);
  }
});

/**
 * POST /files/presign
 * Generates a presigned R2 PUT URL so clients can upload large files directly to Cloudflare R2.
 */
filesRouter.post('/presign', requireAuth, async (req, res, next) => {
  try {
    if (!isR2Configured()) {
      return res.status(503).json({
        error: 'r2_not_configured',
        message: 'Cloudflare R2 storage is not configured on the server.',
      });
    }

    const { filename = 'file.bin', contentType = 'application/octet-stream', purpose = 'general', sizeBytes = 0 } =
      req.body || {};
    const uid = req.user.uid;
    const cleanPurpose = sanitizeFilename(purpose);
    const cleanName = sanitizeFilename(filename);
    const key = `uploads/${uid}/${cleanPurpose}/${Date.now()}-${cleanName}`;

    const presigned = await createPresignedUploadUrl({ key, contentType });
    await collections.files().insertOne({
      _id: presigned.key,
      uid,
      key: presigned.key,
      url: presigned.publicUrl,
      purpose: cleanPurpose,
      contentType,
      sizeBytes: Number(sizeBytes) || 0,
      createdAt: Date.now(),
    });

    res.json({ ok: true, ...presigned });
  } catch (err) {
    next(err);
  }
});

filesRouter.get('/mine', requireAuth, async (req, res, next) => {
  try {
    const items = await collections
      .files()
      .find({ uid: req.user.uid })
      .sort({ createdAt: -1 })
      .limit(100)
      .toArray();
    res.json({ files: items });
  } catch (err) {
    next(err);
  }
});

filesRouter.get('/object/:key', async (req, res, next) => {
  try {
    const key = decodeURIComponent(req.params.key || '').replace(/^\/+/, '');
    if (!key) return res.status(400).json({ error: 'missing_key' });

    const sendSignedRedirect = async () => {
      if (!isR2Configured()) {
        return res.status(503).json({ error: 'r2_not_configured' });
      }
      const signedUrl = await createPresignedDownloadUrl({ key, expiresIn: 3600 });
      return res.redirect(302, signedUrl);
    };

    // Avatars are referenced directly from <img> tags across profiles and friends lists.
    if (key.startsWith('avatars/')) {
      return await sendSignedRedirect();
    }

    return requireAuth(req, res, async () => {
      try {
        const record = await collections.files().findOne({ _id: key });
        if (!record || record.uid !== req.user.uid) {
          return res.status(404).json({ error: 'file_not_found' });
        }
        return await sendSignedRedirect();
      } catch (err) {
        return next(err);
      }
    });
  } catch (err) {
    next(err);
  }
});

filesRouter.delete('/', requireAuth, async (req, res, next) => {
  try {
    const key = decodeURIComponent(String(req.query?.key || req.body?.key || '')).replace(/^\/+/, '');
    if (!key) return res.status(400).json({ error: 'missing_key' });
    const record = await collections.files().findOne({ _id: key });
    if (!record || record.uid !== req.user.uid) {
      return res.status(404).json({ error: 'file_not_found' });
    }
    await deleteFromR2(key).catch(() => {});
    await collections.files().deleteOne({ _id: key });
    res.json({ deleted: true });
  } catch (err) {
    next(err);
  }
});

filesRouter.delete('/:key', requireAuth, async (req, res, next) => {
  try {
    const key = decodeURIComponent(req.params.key || '');
    const record = await collections.files().findOne({ _id: key });
    if (!record || record.uid !== req.user.uid) {
      return res.status(404).json({ error: 'file_not_found' });
    }
    await deleteFromR2(key).catch(() => {});
    await collections.files().deleteOne({ _id: key });
    res.json({ deleted: true });
  } catch (err) {
    next(err);
  }
});
