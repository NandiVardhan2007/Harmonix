import crypto from 'node:crypto';
import { Router } from 'express';
import { collections } from '../db.js';
import { requireAuth } from '../middleware/auth.js';

export const feedbackRouter = Router();

feedbackRouter.post('/', requireAuth, async (req, res, next) => {
  try {
    const { uid, email } = req.user;
    const {
      type = 'feedback',
      title = '',
      description = '',
      category = 'general',
      severity = 'medium',
      appVersion = '',
      platform = '',
      deviceInfo = {},
      attachments = [],
    } = req.body || {};

    const cleanDesc = String(description || '').trim();
    const cleanTitle = String(title || '').trim();
    if (!cleanDesc && !cleanTitle) {
      return res.status(400).json({
        error: 'missing_content',
        message: 'Title or description is required.',
      });
    }

    const userDoc = await collections.users().findOne({ _id: uid });
    const now = Date.now();
    const id = `fb_${now}_${crypto.randomBytes(4).toString('hex')}`;
    const doc = {
      _id: id,
      uid,
      email: email || userDoc?.email || '',
      username: userDoc?.username || '',
      type: type === 'bug' ? 'bug' : 'feedback',
      title: cleanTitle.slice(0, 160) || (type === 'bug' ? 'Bug Report' : 'Feedback'),
      description: cleanDesc.slice(0, 5000),
      category: String(category || 'general').slice(0, 60),
      severity: ['low', 'medium', 'high', 'critical'].includes(severity) ? severity : 'medium',
      appVersion: String(appVersion || '').slice(0, 40),
      platform: String(platform || '').slice(0, 40),
      deviceInfo: deviceInfo && typeof deviceInfo === 'object' ? deviceInfo : {},
      attachments: Array.isArray(attachments) ? attachments.slice(0, 10) : [],
      status: 'open',
      adminNotes: '',
      createdAt: now,
      updatedAt: now,
    };

    await collections.feedback().insertOne(doc);
    res.status(201).json({ ok: true, feedback: doc });
  } catch (err) {
    next(err);
  }
});

feedbackRouter.get('/mine', requireAuth, async (req, res, next) => {
  try {
    const items = await collections
      .feedback()
      .find({ uid: req.user.uid })
      .sort({ createdAt: -1 })
      .limit(50)
      .toArray();
    res.json({ items });
  } catch (err) {
    next(err);
  }
});
