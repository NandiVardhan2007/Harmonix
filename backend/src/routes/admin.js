import crypto from 'node:crypto';
import { Router } from 'express';
import { collections, isMongoConnected } from '../db.js';
import { requireAdmin } from '../middleware/adminAuth.js';
import { getAuth, isFirebaseReady } from '../firebase.js';
import { getEmailProviderStatus, sendEmail } from '../mailer.js';
import { deleteFromR2, isR2Configured, listR2Objects } from '../r2.js';
import { emitUserEvent } from '../syncEvents.js';
import { invalidateAuthCaches } from '../middleware/auth.js';

export const adminRouter = Router();

// Verify admin credentials for the Admin Panel UI
adminRouter.post('/login', requireAdmin, (req, res) => {
  res.json({ ok: true, admin: req.admin });
});

adminRouter.use(requireAdmin);

// ---------------------------------------------------------------------------
// Overview & Usage Analytics
// ---------------------------------------------------------------------------

adminRouter.get('/overview', async (_req, res, next) => {
  try {
    const now = Date.now();
    const dayMs = 24 * 60 * 60 * 1000;

    if (isMongoConnected()) {
      const [
        usersTotal,
        activeUsers24h,
        activeUsers7d,
        activeUsers30d,
        sessionsTotal,
        activeSessionsCount,
        playlistsCount,
        likedCount,
        downloadsCount,
        feedbackTotal,
        feedbackOpen,
        bugsOpen,
        statsAgg,
        platformAgg,
        filesAgg,
        recentStats,
      ] = await Promise.all([
        collections.users().countDocuments({}),
        collections.users().countDocuments({ lastActiveAt: { $gte: now - dayMs } }),
        collections.users().countDocuments({ lastActiveAt: { $gte: now - 7 * dayMs } }),
        collections.users().countDocuments({ lastActiveAt: { $gte: now - 30 * dayMs } }),
        collections.sessions().countDocuments({}),
        collections.sessions().countDocuments({ revoked: { $ne: true } }),
        collections.playlists().countDocuments({}),
        collections.likedSongs().countDocuments({}),
        collections.userDownloads().countDocuments({}),
        collections.feedback().countDocuments({}),
        collections.feedback().countDocuments({ status: { $in: ['open', 'in_progress'] } }),
        collections.feedback().countDocuments({ type: 'bug', status: { $in: ['open', 'in_progress'] } }),
        collections.userStats().aggregate([
          { $group: { _id: null, totalPlays: { $sum: '$totalPlays' }, totalListeningMs: { $sum: '$totalListeningMs' } } },
        ]).toArray(),
        collections.sessions().aggregate([
          { $match: { revoked: { $ne: true } } },
          { $group: { _id: { $toLower: { $ifNull: ['$platform', 'unknown'] } }, count: { $sum: 1 } } },
        ]).toArray(),
        collections.files().aggregate([
          { $group: { _id: null, count: { $sum: 1 }, sizeBytes: { $sum: '$sizeBytes' } } },
        ]).toArray(),
        collections.userStats().find({}, { projection: { dailyUsage: 1 } }).limit(500).toArray(),
      ]);

      const dailyMap = new Map();
      for (const st of recentStats) {
        if (st.dailyUsage && typeof st.dailyUsage === 'object') {
          for (const [day, entry] of Object.entries(st.dailyUsage)) {
            const cur = dailyMap.get(day) || { date: day, plays: 0, listeningMs: 0 };
            cur.plays += Number(entry?.plays) || 0;
            cur.listeningMs += Number(entry?.listeningMs) || 0;
            dailyMap.set(day, cur);
          }
        }
      }
      const dailyUsage = [...dailyMap.values()].sort((a, b) => a.date.localeCompare(b.date)).slice(-14);
      const platforms = Object.fromEntries(platformAgg.map((p) => [p._id || 'unknown', p.count]));
      const totalPlays = Number(statsAgg[0]?.totalPlays) || 0;
      const totalListeningMs = Number(statsAgg[0]?.totalListeningMs) || 0;

      return res.json({
        totals: {
          users: usersTotal,
          activeUsers24h,
          activeUsers7d,
          activeUsers30d,
          sessions: sessionsTotal,
          activeSessions: activeSessionsCount,
          playlists: playlistsCount,
          likedCollections: likedCount,
          downloads: downloadsCount,
          totalPlays,
          totalListeningHours: Number((totalListeningMs / 3_600_000).toFixed(2)),
          feedbackTotal,
          feedbackOpen,
          bugsOpen,
          filesCount: Number(filesAgg[0]?.count) || 0,
          filesSizeBytes: Number(filesAgg[0]?.sizeBytes) || 0,
        },
        platforms,
        dailyUsage,
        integrations: {
          mongodb: 'connected',
          firebase: isFirebaseReady() ? 'connected' : 'dev-mode',
          email: getEmailProviderStatus(),
          r2: isR2Configured() ? 'configured' : 'not-configured',
        },
      });
    }

    const [
      users,
      statsList,
      sessions,
      playlistsCount,
      likedCount,
      downloadsCount,
      feedbackList,
      filesList,
    ] = await Promise.all([
      collections.users().find({}).toArray(),
      collections.userStats().find({}).toArray(),
      collections.sessions().find({}).toArray(),
      collections.playlists().countDocuments({}),
      collections.likedSongs().countDocuments({}),
      collections.userDownloads().countDocuments({}),
      collections.feedback().find({}).toArray(),
      collections.files().find({}).toArray(),
    ]);

    const activeUsers24h = users.filter((u) => u.lastActiveAt && now - u.lastActiveAt <= dayMs).length;
    const activeUsers7d = users.filter((u) => u.lastActiveAt && now - u.lastActiveAt <= 7 * dayMs).length;
    const activeUsers30d = users.filter((u) => u.lastActiveAt && now - u.lastActiveAt <= 30 * dayMs).length;

    let totalPlays = 0;
    let totalListeningMs = 0;
    const dailyMap = new Map();

    for (const st of statsList) {
      totalPlays += Number(st.totalPlays) || 0;
      totalListeningMs += Number(st.totalListeningMs) || 0;
      if (st.dailyUsage && typeof st.dailyUsage === 'object') {
        for (const [day, entry] of Object.entries(st.dailyUsage)) {
          const cur = dailyMap.get(day) || { date: day, plays: 0, listeningMs: 0 };
          cur.plays += Number(entry?.plays) || 0;
          cur.listeningMs += Number(entry?.listeningMs) || 0;
          dailyMap.set(day, cur);
        }
      }
    }

    const dailyUsage = [...dailyMap.values()]
      .sort((a, b) => a.date.localeCompare(b.date))
      .slice(-14);

    const activeSessions = sessions.filter((s) => !s.revoked);
    const platforms = {};
    for (const s of activeSessions) {
      const p = String(s.platform || 'unknown').toLowerCase();
      platforms[p] = (platforms[p] || 0) + 1;
    }

    const feedbackOpen = feedbackList.filter((f) => f.status === 'open' || f.status === 'in_progress').length;
    const bugsOpen = feedbackList.filter((f) => f.type === 'bug' && (f.status === 'open' || f.status === 'in_progress')).length;
    const filesSizeBytes = filesList.reduce((acc, f) => acc + (Number(f.sizeBytes) || 0), 0);

    res.json({
      totals: {
        users: users.length,
        activeUsers24h,
        activeUsers7d,
        activeUsers30d,
        sessions: sessions.length,
        activeSessions: activeSessions.length,
        playlists: playlistsCount,
        likedCollections: likedCount,
        downloads: downloadsCount,
        totalPlays,
        totalListeningHours: Number((totalListeningMs / 3_600_000).toFixed(2)),
        feedbackTotal: feedbackList.length,
        feedbackOpen,
        bugsOpen,
        filesCount: filesList.length,
        filesSizeBytes,
      },
      platforms,
      dailyUsage,
      integrations: {
        mongodb: isMongoConnected() ? 'connected' : 'in-memory-fallback',
        firebase: isFirebaseReady() ? 'connected' : 'dev-mode',
        email: getEmailProviderStatus(),
        r2: isR2Configured() ? 'configured' : 'not-configured',
      },
    });
  } catch (err) {
    next(err);
  }
});

// ---------------------------------------------------------------------------
// Users Management & Per-User Usage
// ---------------------------------------------------------------------------

adminRouter.get('/users', async (req, res, next) => {
  try {
    const q = String(req.query?.q || '').trim().toLowerCase();
    const limit = Math.min(200, Math.max(1, Number(req.query?.limit) || 50));
    const offset = Math.max(0, Number(req.query?.offset) || 0);

    if (isMongoConnected()) {
      const regex = q ? new RegExp(q.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'), 'i') : null;
      const filter = regex
        ? { $or: [{ username: { $regex: regex } }, { displayName: { $regex: regex } }, { email: { $regex: regex } }, { _id: { $regex: regex } }] }
        : {};

      const [total, pagedUsers] = await Promise.all([
        collections.users().countDocuments(filter),
        collections.users().find(filter).sort({ lastActiveAt: -1 }).skip(offset).limit(limit).toArray(),
      ]);

      const pageUids = pagedUsers.map((u) => u._id);
      const [pageStats, sessCountsAgg, plCountsAgg, dlCountsAgg] = pageUids.length
        ? await Promise.all([
            collections.userStats().find({ _id: { $in: pageUids } }).toArray(),
            collections.sessions().aggregate([
              { $match: { uid: { $in: pageUids }, revoked: { $ne: true } } },
              { $group: { _id: '$uid', count: { $sum: 1 } } },
            ]).toArray(),
            collections.playlists().aggregate([
              { $match: { uid: { $in: pageUids } } },
              { $group: { _id: '$uid', count: { $sum: 1 } } },
            ]).toArray(),
            collections.userDownloads().aggregate([
              { $match: { uid: { $in: pageUids } } },
              { $group: { _id: '$uid', count: { $sum: 1 } } },
            ]).toArray(),
          ])
        : [[], [], [], []];

      const statsMap = new Map(pageStats.map((s) => [s._id, s]));
      const sessionCounts = new Map(sessCountsAgg.map((x) => [x._id, x.count]));
      const playlistCounts = new Map(plCountsAgg.map((x) => [x._id, x.count]));
      const downloadCounts = new Map(dlCountsAgg.map((x) => [x._id, x.count]));

      const items = pagedUsers.map((u) => {
        const st = statsMap.get(u._id);
        return {
          ...u,
          usage: {
            totalPlays: Number(st?.totalPlays) || 0,
            totalListeningMs: Number(st?.totalListeningMs) || 0,
            activeSessions: sessionCounts.get(u._id) || 0,
            playlistsCount: playlistCounts.get(u._id) || 0,
            downloadsCount: downloadCounts.get(u._id) || 0,
          },
        };
      });

      return res.json({ total, users: items });
    }

    const [allUsers, allStats, allSessions, allPlaylists, allDownloads] = await Promise.all([
      collections.users().find({}).sort({ lastActiveAt: -1 }).toArray(),
      collections.userStats().find({}).toArray(),
      collections.sessions().find({}).toArray(),
      collections.playlists().find({}).toArray(),
      collections.userDownloads().find({}).toArray(),
    ]);

    const statsMap = new Map(allStats.map((s) => [s._id, s]));
    const sessionCounts = new Map();
    for (const s of allSessions) {
      if (!s.revoked) sessionCounts.set(s.uid, (sessionCounts.get(s.uid) || 0) + 1);
    }
    const playlistCounts = new Map();
    for (const p of allPlaylists) {
      playlistCounts.set(p.uid, (playlistCounts.get(p.uid) || 0) + 1);
    }
    const downloadCounts = new Map();
    for (const d of allDownloads) {
      downloadCounts.set(d.uid, (downloadCounts.get(d.uid) || 0) + 1);
    }

    const filtered = q
      ? allUsers.filter(
          (u) =>
            String(u.username || '').toLowerCase().includes(q) ||
            String(u.displayName || '').toLowerCase().includes(q) ||
            String(u.email || '').toLowerCase().includes(q) ||
            String(u._id || '').toLowerCase().includes(q),
        )
      : allUsers;

    const items = filtered.slice(offset, offset + limit).map((u) => {
      const st = statsMap.get(u._id);
      return {
        ...u,
        usage: {
          totalPlays: Number(st?.totalPlays) || 0,
          totalListeningMs: Number(st?.totalListeningMs) || 0,
          activeSessions: sessionCounts.get(u._id) || 0,
          playlistsCount: playlistCounts.get(u._id) || 0,
          downloadsCount: downloadCounts.get(u._id) || 0,
        },
      };
    });

    res.json({ total: filtered.length, users: items });
  } catch (err) {
    next(err);
  }
});

adminRouter.get('/users/:uid', async (req, res, next) => {
  try {
    const uid = req.params.uid;
    const [profile, library, playlists, liked, stats, downloads, friends, taste, recs, sessions, feedback, files] =
      await Promise.all([
        collections.users().findOne({ _id: uid }),
        collections.libraries().findOne({ _id: uid }),
        collections.playlists().find({ uid }).toArray(),
        collections.likedSongs().findOne({ _id: uid }),
        collections.userStats().findOne({ _id: uid }),
        collections.userDownloads().find({ uid }).toArray(),
        collections.friends().find({ $or: [{ fromUid: uid }, { toUid: uid }] }).toArray(),
        collections.tasteProfiles().findOne({ _id: uid }),
        collections.recommendations().findOne({ _id: uid }),
        collections.sessions().find({ uid }).toArray(),
        collections.feedback().find({ uid }).toArray(),
        collections.files().find({ uid }).toArray(),
      ]);

    if (!profile) {
      return res.status(404).json({ error: 'user_not_found' });
    }

    res.json({
      profile,
      library: library?.doc || null,
      playlists,
      likedSongs: liked?.tracks || [],
      stats: stats || null,
      downloads,
      friends,
      tasteProfile: taste || null,
      recommendations: recs || null,
      sessions,
      feedback,
      files,
    });
  } catch (err) {
    next(err);
  }
});

adminRouter.patch('/users/:uid', async (req, res, next) => {
  try {
    const uid = req.params.uid;
    const { role, status, displayName, username } = req.body || {};
    const set = { updatedAt: Date.now() };
    if (role && ['user', 'admin'].includes(role)) set.role = role;
    if (status && ['active', 'suspended'].includes(status)) set.status = status;
    if (typeof displayName === 'string') set.displayName = displayName.trim();
    if (typeof username === 'string') set.username = username.trim().toLowerCase();

    await collections.users().updateOne({ _id: uid }, { $set: set });

    if (status === 'suspended') {
      await collections.sessions().updateMany({ uid }, { $set: { revoked: true, revokedAt: Date.now() } });
      emitUserEvent(uid, 'session_revoked', { allExceptCurrent: true, exceptSessionId: null });
    }
    invalidateAuthCaches({ uid });

    const updated = await collections.users().findOne({ _id: uid });
    res.json({ ok: true, user: updated });
  } catch (err) {
    next(err);
  }
});

adminRouter.delete('/users/:uid', async (req, res, next) => {
  try {
    const uid = req.params.uid;
    const profile = await collections.users().findOne({ _id: uid });
    if (profile?.avatarKey) {
      deleteFromR2(profile.avatarKey).catch(() => {});
    }
    await Promise.all([
      collections.users().deleteOne({ _id: uid }),
      collections.libraries().deleteOne({ _id: uid }),
      collections.playlists().deleteMany({ uid }),
      collections.likedSongs().deleteOne({ _id: uid }),
      collections.userStats().deleteOne({ _id: uid }),
      collections.userDownloads().deleteMany({ uid }),
      collections.tasteProfiles().deleteOne({ _id: uid }),
      collections.recommendations().deleteOne({ _id: uid }),
      collections.friends().deleteMany({ $or: [{ fromUid: uid }, { toUid: uid }] }),
      collections.sessions().deleteMany({ uid }),
    ]);

    if (isFirebaseReady() && getAuth()) {
      await getAuth().deleteUser(uid).catch(() => {});
    }
    res.json({ deleted: true });
  } catch (err) {
    next(err);
  }
});

// ---------------------------------------------------------------------------
// Sessions Management
// ---------------------------------------------------------------------------

adminRouter.get('/sessions', async (_req, res, next) => {
  try {
    const sessions = await collections.sessions().find({}).sort({ lastActive: -1 }).limit(200).toArray();
    res.json({ sessions });
  } catch (err) {
    next(err);
  }
});

adminRouter.delete('/sessions/:sessionId', async (req, res, next) => {
  try {
    const { sessionId } = req.params;
    const doc = await collections.sessions().findOne({ sessionId });
    if (!doc) return res.status(404).json({ error: 'session_not_found' });
    await collections.sessions().updateOne({ sessionId }, { $set: { revoked: true, revokedAt: Date.now() } });
    invalidateAuthCaches({ sessionId });
    emitUserEvent(doc.uid, 'session_revoked', { sessionId });
    res.json({ revoked: true, sessionId });
  } catch (err) {
    next(err);
  }
});

// ---------------------------------------------------------------------------
// Feedback & Bug Reports Management
// ---------------------------------------------------------------------------

adminRouter.get('/feedback', async (req, res, next) => {
  try {
    const { type, status } = req.query || {};
    const filter = {};
    if (type && ['feedback', 'bug'].includes(type)) filter.type = type;
    if (status && ['open', 'in_progress', 'resolved', 'closed'].includes(status)) filter.status = status;

    const items = await collections.feedback().find(filter).sort({ createdAt: -1 }).limit(200).toArray();
    res.json({ items });
  } catch (err) {
    next(err);
  }
});

adminRouter.patch('/feedback/:id', async (req, res, next) => {
  try {
    const { status, adminNotes, severity } = req.body || {};
    const set = { updatedAt: Date.now() };
    if (status && ['open', 'in_progress', 'resolved', 'closed'].includes(status)) set.status = status;
    if (typeof adminNotes === 'string') set.adminNotes = adminNotes.slice(0, 2000);
    if (severity && ['low', 'medium', 'high', 'critical'].includes(severity)) set.severity = severity;

    await collections.feedback().updateOne({ _id: req.params.id }, { $set: set });
    const updated = await collections.feedback().findOne({ _id: req.params.id });
    if (!updated) return res.status(404).json({ error: 'feedback_not_found' });
    res.json({ ok: true, feedback: updated });
  } catch (err) {
    next(err);
  }
});

adminRouter.delete('/feedback/:id', async (req, res, next) => {
  try {
    const result = await collections.feedback().deleteOne({ _id: req.params.id });
    res.json({ deleted: result.deletedCount > 0 });
  } catch (err) {
    next(err);
  }
});

// ---------------------------------------------------------------------------
// R2 Storage / Files Management
// ---------------------------------------------------------------------------

adminRouter.get('/files', async (_req, res, next) => {
  try {
    const dbFiles = await collections.files().find({}).sort({ createdAt: -1 }).limit(200).toArray();
    let r2Objects = [];
    if (isR2Configured()) {
      r2Objects = await listR2Objects({ maxKeys: 200 }).catch(() => []);
    }
    res.json({ files: dbFiles, r2Objects, r2Configured: isR2Configured() });
  } catch (err) {
    next(err);
  }
});

adminRouter.delete('/files', async (req, res, next) => {
  try {
    const key = String(req.body?.key || req.query?.key || '').trim();
    if (!key) return res.status(400).json({ error: 'missing_key' });
    await deleteFromR2(key).catch(() => {});
    await collections.files().deleteOne({ _id: key });
    res.json({ deleted: true, key });
  } catch (err) {
    next(err);
  }
});

// ---------------------------------------------------------------------------
// Broadcast Email Announcements
// ---------------------------------------------------------------------------

function escapeHtml(text) {
  return String(text ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

function isValidEmail(email) {
  return typeof email === 'string' && /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email);
}

async function collectBroadcastRecipients(audience) {
  const now = Date.now();
  const dayMs = 24 * 60 * 60 * 1000;
  const users = await collections.users().find({}).toArray();
  const emails = new Set();

  for (const u of users) {
    if (u.status === 'suspended') continue;
    const email = String(u.email || '').trim().toLowerCase();
    if (!isValidEmail(email)) continue;

    if (audience === 'active_7d' && (Number(u.lastActiveAt) || 0) < now - 7 * dayMs) continue;
    if (audience === 'active_30d' && (Number(u.lastActiveAt) || 0) < now - 30 * dayMs) continue;
    emails.add(email);
  }

  if (audience === 'all' && isFirebaseReady() && getAuth()) {
    try {
      let pageToken;
      do {
        const res = await getAuth().listUsers(1000, pageToken);
        for (const rec of res.users || []) {
          if (rec.disabled) continue;
          const em = String(rec.email || '').trim().toLowerCase();
          if (isValidEmail(em)) emails.add(em);
        }
        pageToken = res.pageToken;
      } while (pageToken);
    } catch {
      // Fallback to DB users only if Firebase listUsers is unavailable
    }
  }

  return [...emails];
}

function buildBroadcastHtml({ subject, message }) {
  const paragraphs = escapeHtml(message)
    .split(/\r?\n\r?\n/)
    .map((p) => `<p style="margin:0 0 14px; font-size:15px; line-height:1.65; color:#d4d4dc;">${p.replace(/\r?\n/g, '<br/>')}</p>`)
    .join('');

  return `
    <div style="font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif; max-width:560px; margin:0 auto; padding:28px; background:#0b0b0f; color:#f4f4f6; border-radius:16px; border:1px solid #22222c;">
      <div style="display:flex; align-items:center; gap:8px; margin-bottom:18px;">
        <span style="display:inline-block; width:10px; height:10px; border-radius:50%; background:#ff0033;"></span>
        <span style="font-weight:700; font-size:14px; letter-spacing:0.06em; text-transform:uppercase; color:#f4f4f6;">Harmonix</span>
      </div>
      <h2 style="margin:0 0 18px; font-size:22px; line-height:1.25; color:#ffffff;">${escapeHtml(subject)}</h2>
      ${paragraphs}
      <hr style="border:none; border-top:1px solid #22222c; margin:22px 0 16px;" />
      <p style="margin:0; font-size:12px; color:#868696;">Sent via Harmonix Admin Broadcast · Thank you for listening with Harmonix.</p>
    </div>
  `.trim();
}

adminRouter.get('/broadcasts', async (_req, res, next) => {
  try {
    const [history, all, active30d, active7d] = await Promise.all([
      collections.broadcasts().find({}).sort({ createdAt: -1 }).limit(50).toArray(),
      collectBroadcastRecipients('all'),
      collectBroadcastRecipients('active_30d'),
      collectBroadcastRecipients('active_7d'),
    ]);
    res.json({
      broadcasts: history,
      emailStatus: getEmailProviderStatus(),
      audiences: {
        all: all.length,
        active_30d: active30d.length,
        active_7d: active7d.length,
      },
    });
  } catch (err) {
    next(err);
  }
});

adminRouter.post('/broadcast', async (req, res, next) => {
  try {
    const subject = String(req.body?.subject || '').trim();
    const message = String(req.body?.message || '').trim();
    const audience = ['all', 'active_30d', 'active_7d', 'test'].includes(req.body?.audience)
      ? req.body.audience
      : 'all';
    const testEmail = String(req.body?.testEmail || '').trim().toLowerCase();

    if (!subject || subject.length > 200) {
      return res.status(400).json({ error: 'invalid_subject', message: 'Subject is required (max 200 chars)' });
    }
    if (!message || message.length > 20_000) {
      return res.status(400).json({ error: 'invalid_message', message: 'Message body is required (max 20000 chars)' });
    }

    let recipients = [];
    if (audience === 'test') {
      const target = isValidEmail(testEmail) ? testEmail : req.admin?.email;
      if (!isValidEmail(target)) {
        return res.status(400).json({ error: 'invalid_test_email', message: 'Provide a valid test email address' });
      }
      recipients = [target.toLowerCase()];
    } else {
      recipients = await collectBroadcastRecipients(audience);
    }

    const html = buildBroadcastHtml({ subject, message });
    let sentCount = 0;
    let failedCount = 0;
    let lastProvider = getEmailProviderStatus().provider;
    const failedSample = [];

    const batchSize = 5;
    for (let i = 0; i < recipients.length; i += batchSize) {
      const batch = recipients.slice(i, i + batchSize);
      const settled = await Promise.allSettled(
        batch.map((to) => sendEmail({ to, subject, text: message, html })),
      );
      settled.forEach((result, idx) => {
        if (result.status === 'fulfilled') {
          sentCount += 1;
          if (result.value?.provider) lastProvider = result.value.provider;
        } else {
          failedCount += 1;
          if (failedSample.length < 10) {
            failedSample.push({ email: batch[idx], error: result.reason?.message || 'Send failed' });
          }
        }
      });
    }

    const record = {
      _id: crypto.randomUUID(),
      subject,
      messagePreview: message.slice(0, 240),
      audience,
      recipientCount: recipients.length,
      sentCount,
      failedCount,
      provider: lastProvider,
      createdAt: Date.now(),
      createdBy: req.admin?.email || req.admin?.uid || 'admin',
    };
    await collections.broadcasts().insertOne(record);

    res.json({
      ok: true,
      broadcast: record,
      failedSample,
    });
  } catch (err) {
    next(err);
  }
});
