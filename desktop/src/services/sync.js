/**
 * Harmonix Desktop Cloud Sync Service
 * Bidirectional union merge + live-time SSE synchronization against Harmonix Backend.
 * Normalized with com.nandu.harmonix.data.backend.HarmonixCloudSyncRepository
 */

import { AuthService } from './auth';
import { StorageService } from './storage';

export const SyncStatus = {
  IDLE: 'idle',
  SYNCING: 'syncing',
  SYNCED: 'synced',
  ERROR: 'error',
  NOT_SIGNED_IN: 'not_signed_in',
  DISABLED: 'disabled',
};

const SYNC_STATE_KEY = 'harmonix_sync_state';

export const SyncService = {
  listeners: new Set(),
  currentStatus: SyncStatus.IDLE,
  lastSyncTime: null,
  lastError: null,
  autoSyncTimer: null,
  eventSource: null,
  reconnectTimer: null,
  reconnectDelayMs: 3000,
  isSyncing: false,
  pendingResync: false,
  applyingRemote: false,

  scheduleAutoSync(delayMs = 800) {
    if (this.applyingRemote) return;
    if (this.autoSyncTimer) clearTimeout(this.autoSyncTimer);
    this.autoSyncTimer = setTimeout(() => {
      const user = AuthService.getCurrentUser();
      if (user) {
        this.sync();
      }
    }, delayMs);
  },

  init() {
    try {
      const saved = localStorage.getItem(SYNC_STATE_KEY);
      if (saved) {
        const parsed = JSON.parse(saved);
        this.lastSyncTime = parsed.lastSyncTime;
      }
    } catch {}

    // Auto-sync + connect live SSE stream on auth change
    AuthService.subscribe((user) => {
      if (user) {
        this.sync();
        this.connectLiveSync();
      } else {
        this.disconnectLiveSync();
        this.updateStatus(SyncStatus.NOT_SIGNED_IN);
      }
    });

    // Auto-sync on local user library mutations (like/unlike, playlists, history)
    window.addEventListener('harmonix:storage-change', (e) => {
      if (this.applyingRemote) return;
      const key = e.detail?.key;
      if (key === 'liked_songs' || key === 'playlists' || key === 'history') {
        this.scheduleAutoSync();
      }
    });

    // Refresh when window regains focus
    window.addEventListener('focus', () => {
      if (AuthService.getCurrentUser()) {
        this.sync({ pullOnlyIfUnchanged: true });
      }
    });
  },

  subscribe(callback) {
    this.listeners.add(callback);
    callback({
      status: this.currentStatus,
      lastSyncTime: this.lastSyncTime,
      lastError: this.lastError,
    });
    return () => this.listeners.delete(callback);
  },

  updateStatus(status, error = null) {
    this.currentStatus = status;
    this.lastError = error;
    if (status === SyncStatus.SYNCED) {
      this.lastSyncTime = Date.now();
      localStorage.setItem(
        SYNC_STATE_KEY,
        JSON.stringify({ lastSyncTime: this.lastSyncTime })
      );
    }
    this.listeners.forEach((cb) => {
      try {
        cb({
          status: this.currentStatus,
          lastSyncTime: this.lastSyncTime,
          lastError: this.lastError,
        });
      } catch (e) {
        console.warn('Sync listener error:', e);
      }
    });
  },

  getBaseUrl() {
    const settings = StorageService.getSettings();
    return (settings.syncBaseUrl || 'https://harmonix-backend-uvh9.onrender.com').trim().replace(/\/+$/, '');
  },

  // ---------------------------------------------------------------------------
  // Live-Time Multi-Session SSE Connection
  // ---------------------------------------------------------------------------

  async connectLiveSync() {
    this.disconnectLiveSync();

    const base = this.getBaseUrl();
    const user = AuthService.getCurrentUser();
    if (!base || !user) return;

    const token = await AuthService.getIdToken();
    if (!token) return;

    const sessionId = AuthService.getSessionId();
    const url = `${base}/library/events?token=${encodeURIComponent(token)}&sessionId=${encodeURIComponent(sessionId)}`;

    try {
      const es = new EventSource(url);
      this.eventSource = es;

      es.addEventListener('connected', () => {
        this.reconnectDelayMs = 3000;
      });

      es.addEventListener('library_updated', () => {
        this.sync({ fromRemoteEvent: true });
      });

      es.addEventListener('profile_updated', (ev) => {
        try {
          const data = JSON.parse(ev.data || '{}');
          if (data.displayName) {
            const cur = AuthService.getCurrentUser();
            if (cur && cur.displayName !== data.displayName) {
              AuthService.setCurrentUser({ ...cur, displayName: data.displayName });
            }
          }
          if (data.prefs && typeof data.prefs === 'object') {
            const settings = StorageService.getSettings();
            const updated = { ...settings };
            if (data.prefs.accentIndex !== undefined) updated.appAccentIndex = data.prefs.accentIndex;
            if (data.prefs.streamingQuality) updated.streamingQuality = data.prefs.streamingQuality;
            if (data.prefs.downloadQuality) updated.downloadQuality = data.prefs.downloadQuality;
            if (typeof data.prefs.audioNormalization === 'boolean') {
              updated.audioNormalization = data.prefs.audioNormalization;
            }
            localStorage.setItem('harmonix_settings', JSON.stringify(updated));
            StorageService.notifyChange('settings', updated);
          }
        } catch {}
      });

      es.addEventListener('session_registered', () => {
        window.dispatchEvent(new CustomEvent('harmonix:sessions-changed'));
      });

      es.addEventListener('session_revoked', (ev) => {
        try {
          const data = JSON.parse(ev.data || '{}');
          const currentSid = AuthService.getSessionId();
          const revokedThis =
            (data.sessionId && data.sessionId === currentSid) ||
            (data.allExceptCurrent && data.exceptSessionId !== currentSid);
          if (revokedThis) {
            AuthService.handleRemoteRevocation();
          } else {
            window.dispatchEvent(new CustomEvent('harmonix:sessions-changed'));
          }
        } catch {}
      });

      es.onerror = () => {
        if (this.eventSource) {
          this.eventSource.close();
          this.eventSource = null;
        }
        if (!AuthService.getCurrentUser()) return;
        const delay = this.reconnectDelayMs;
        this.reconnectDelayMs = Math.min(this.reconnectDelayMs * 1.5, 20000);
        if (this.reconnectTimer) clearTimeout(this.reconnectTimer);
        this.reconnectTimer = setTimeout(() => {
          this.connectLiveSync();
        }, delay);
      };
    } catch (err) {
      console.warn('Live sync EventSource unavailable:', err.message);
    }
  },

  disconnectLiveSync() {
    if (this.reconnectTimer) {
      clearTimeout(this.reconnectTimer);
      this.reconnectTimer = null;
    }
    if (this.eventSource) {
      try {
        this.eventSource.close();
      } catch {}
      this.eventSource = null;
    }
  },

  // ---------------------------------------------------------------------------
  // Schema Normalization (Android <-> Desktop parity)
  // ---------------------------------------------------------------------------

  normalizeTrack(t) {
    if (!t || !t.id) return null;
    const id = String(t.id).trim();
    const artist = t.artist || (Array.isArray(t.artists) ? t.artists.map((a) => a.name || a).join(', ') : '') || 'Unknown Artist';
    const thumbnail = t.thumbnail || t.thumbnailUrl || '';
    const duration = Number(t.duration ?? t.durationSec ?? 0) || 0;
    return {
      ...t,
      id,
      source: t.source || 'youtube',
      title: t.title || 'Unknown Title',
      artist,
      thumbnail,
      thumbnailUrl: thumbnail,
      duration,
      durationSec: duration,
    };
  },

  normalizeTracks(list = []) {
    return (Array.isArray(list) ? list : []).map((t) => this.normalizeTrack(t)).filter(Boolean);
  },

  normalizePlaylists(list = []) {
    return (Array.isArray(list) ? list : [])
      .filter((pl) => pl && pl.id)
      .map((pl) => ({
        ...pl,
        id: String(pl.id),
        name: pl.name || 'Playlist',
        tracks: this.normalizeTracks(pl.tracks || []),
      }));
  },

  /**
   * Deduplicating union merge for track arrays, keeping local item first to preserve order.
   */
  mergeTracks(local = [], remote = []) {
    const map = new Map();
    for (const raw of local) {
      const t = this.normalizeTrack(raw);
      if (t) map.set(t.id, t);
    }
    for (const raw of remote) {
      const t = this.normalizeTrack(raw);
      if (t && !map.has(t.id)) {
        map.set(t.id, t);
      }
    }
    return Array.from(map.values());
  },

  /**
   * Deduplicating union merge for playlists
   */
  mergePlaylists(local = [], remote = []) {
    const map = new Map();
    for (const pl of this.normalizePlaylists(local)) {
      map.set(pl.id, { ...pl, tracks: [...pl.tracks] });
    }
    for (const rPl of this.normalizePlaylists(remote)) {
      if (map.has(rPl.id)) {
        const existing = map.get(rPl.id);
        existing.tracks = this.mergeTracks(existing.tracks, rPl.tracks);
      } else {
        map.set(rPl.id, rPl);
      }
    }
    return Array.from(map.values());
  },

  /**
   * Main Sync Workflow: Pull -> Union Merge -> Apply Locally -> Push to Cloud
   */
  async sync({ fromRemoteEvent = false, pullOnlyIfUnchanged = false } = {}) {
    if (this.isSyncing) {
      this.pendingResync = true;
      return { success: true, queued: true };
    }

    const base = this.getBaseUrl();
    if (!base) {
      this.updateStatus(SyncStatus.DISABLED);
      return { success: false, reason: 'disabled' };
    }

    const user = AuthService.getCurrentUser();
    if (!user) {
      this.updateStatus(SyncStatus.NOT_SIGNED_IN);
      return { success: false, reason: 'not_signed_in' };
    }

    this.isSyncing = true;
    this.updateStatus(SyncStatus.SYNCING);

    try {
      const token = await AuthService.getIdToken();
      if (!token) {
        this.updateStatus(SyncStatus.NOT_SIGNED_IN);
        return { success: false, reason: 'no_token' };
      }

      const sessionId = AuthService.getSessionId();
      const headers = {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`,
        'x-session-id': sessionId,
      };

      // 1. Pull remote library document
      let remoteDoc = null;
      let remoteUpdatedAt = 0;
      try {
        const res = await fetch(`${base}/library`, { headers });
        if (res.status === 401) {
          const errBody = await res.json().catch(() => ({}));
          if (errBody.error === 'session_revoked') {
            AuthService.handleRemoteRevocation();
            return { success: false, reason: 'session_revoked' };
          }
        }
        if (res.ok) {
          const data = await res.json();
          remoteDoc = data.doc || {};
          remoteUpdatedAt = data.updatedAt || 0;
        } else if (res.status !== 404) {
          console.warn('Remote library fetch status:', res.status);
        }
      } catch (pullErr) {
        console.warn('Network issue fetching remote library:', pullErr.message);
      }

      // Support both Android (`likes`) and Desktop (`likedTracks`) keys
      const remoteLiked = this.normalizeTracks(remoteDoc?.likes || remoteDoc?.likedTracks || []);
      const remotePlaylists = this.normalizePlaylists(remoteDoc?.playlists || []);
      const remoteHistory = this.normalizeTracks(remoteDoc?.history || []);

      // 2. Union with local state
      const localLiked = this.normalizeTracks(StorageService.getLikedSongs());
      const localPlaylists = this.normalizePlaylists(StorageService.getPlaylists());
      const localHistory = this.normalizeTracks(StorageService.getHistory());

      const mergedLiked = this.mergeTracks(localLiked, remoteLiked);
      const mergedPlaylists = this.mergePlaylists(localPlaylists, remotePlaylists);
      const mergedHistory = this.mergeTracks(localHistory, remoteHistory).slice(0, 100);

      // 3. Apply merged state locally without re-triggering autoSync
      this.applyingRemote = true;
      try {
        localStorage.setItem('harmonix_liked_songs', JSON.stringify(mergedLiked));
        localStorage.setItem('harmonix_playlists', JSON.stringify(mergedPlaylists));
        localStorage.setItem('harmonix_history', JSON.stringify(mergedHistory));
        StorageService.notifyChange('library', { mergedLiked, mergedPlaylists, mergedHistory });
      } finally {
        this.applyingRemote = false;
      }

      // 4. Push union back to cloud (skip redundant push if triggered by remote SSE and nothing new was added locally)
      const shouldPush =
        !fromRemoteEvent ||
        !pullOnlyIfUnchanged ||
        mergedLiked.length !== remoteLiked.length ||
        mergedPlaylists.length !== remotePlaylists.length ||
        mergedHistory.length !== remoteHistory.length;

      if (shouldPush && !fromRemoteEvent) {
        const newTimestamp = Math.max(Date.now(), remoteUpdatedAt + 1000);
        const pushBody = {
          doc: {
            version: 1,
            likes: mergedLiked,
            likedTracks: mergedLiked,
            playlists: mergedPlaylists,
            history: mergedHistory,
          },
          updatedAt: newTimestamp,
        };

        try {
          const pushRes = await fetch(`${base}/library`, {
            method: 'PUT',
            headers,
            body: JSON.stringify(pushBody),
          });
          if (!pushRes.ok) {
            console.warn('Library push returned non-OK status:', pushRes.status);
          }
        } catch (pushErr) {
          console.warn('Error pushing library to backend:', pushErr.message);
        }

        // 5. Push profile preferences
        try {
          const settings = StorageService.getSettings();
          await fetch(`${base}/me`, {
            method: 'PUT',
            headers,
            body: JSON.stringify({
              displayName: user.displayName || settings.userName || 'Harmonix User',
              prefs: {
                accentIndex: settings.appAccentIndex,
                streamingQuality: settings.streamingQuality,
                downloadQuality: settings.downloadQuality,
                audioNormalization: settings.audioNormalization,
              },
            }),
          });
        } catch (profErr) {
          console.warn('Error pushing profile:', profErr.message);
        }
      }

      this.updateStatus(SyncStatus.SYNCED);
      return {
        success: true,
        itemsCount: mergedLiked.length + mergedPlaylists.length + mergedHistory.length,
      };
    } catch (err) {
      console.error('Cloud sync failed:', err);
      this.updateStatus(SyncStatus.ERROR, err.message);
      return { success: false, error: err.message };
    } finally {
      this.isSyncing = false;
      if (this.pendingResync) {
        this.pendingResync = false;
        setTimeout(() => this.sync(), 250);
      }
    }
  },

  /**
   * Delete user's remote cloud data
   */
  async deleteRemote() {
    const base = this.getBaseUrl();
    const token = await AuthService.getIdToken();
    if (!base || !token) return false;

    try {
      const res = await fetch(`${base}/me`, {
        method: 'DELETE',
        headers: {
          Authorization: `Bearer ${token}`,
        },
      });
      return res.ok;
    } catch {
      return false;
    }
  },
};

// Auto-initialize sync on load
SyncService.init();
