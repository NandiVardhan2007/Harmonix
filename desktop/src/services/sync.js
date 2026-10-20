/**
 * Harmonix Desktop Cloud Sync Service
 * Bidirectional whole-document union merge against Harmonix Backend
 * Parity with com.nandu.harmonix.data.sync.SyncRepository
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

  scheduleAutoSync(delayMs = 1200) {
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

    // Auto-sync on auth change
    AuthService.subscribe((user) => {
      if (user) {
        this.sync();
      } else {
        this.updateStatus(SyncStatus.NOT_SIGNED_IN);
      }
    });

    // Auto-sync on local user library mutations (like/unlike, playlists, history)
    window.addEventListener('harmonix:storage-change', (e) => {
      const key = e.detail?.key;
      // Skip 'library' which is triggered by sync itself when applying merged remote data
      if (key === 'liked_songs' || key === 'playlists' || key === 'history') {
        this.scheduleAutoSync();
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

  /**
   * Deduplicating union merge for track arrays, keeping local item first to preserve order.
   */
  mergeTracks(local = [], remote = []) {
    const map = new Map();
    // Insert local tracks first
    for (const t of local) {
      if (t && t.id) {
        const key = String(t.id).trim();
        map.set(key, { ...t, id: key });
      }
    }
    // Union with remote tracks
    for (const t of remote) {
      if (t && t.id) {
        const key = String(t.id).trim();
        if (!map.has(key)) {
          map.set(key, { ...t, id: key });
        }
      }
    }
    return Array.from(map.values());
  },

  /**
   * Deduplicating union merge for playlists
   */
  mergePlaylists(local = [], remote = []) {
    const map = new Map();
    for (const pl of local) {
      if (pl && pl.id) map.set(pl.id, { ...pl, tracks: [...(pl.tracks || [])] });
    }
    for (const rPl of remote) {
      if (!rPl || !rPl.id) continue;
      if (map.has(rPl.id)) {
        const existing = map.get(rPl.id);
        existing.tracks = this.mergeTracks(existing.tracks, rPl.tracks || []);
      } else {
        map.set(rPl.id, rPl);
      }
    }
    return Array.from(map.values());
  },

  /**
   * Main Sync Workflow: Pull -> Union Merge -> Apply Locally -> Push to Cloud
   */
  async sync() {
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

    this.updateStatus(SyncStatus.SYNCING);

    try {
      const token = await AuthService.getIdToken();
      if (!token) {
        this.updateStatus(SyncStatus.NOT_SIGNED_IN);
        return { success: false, reason: 'no_token' };
      }

      const headers = {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`,
      };

      // 1. Pull remote library document
      let remoteDoc = null;
      let remoteUpdatedAt = 0;
      try {
        const res = await fetch(`${base}/library`, { headers });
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

      const remoteLiked = remoteDoc?.likedTracks || [];
      const remotePlaylists = remoteDoc?.playlists || [];
      const remoteHistory = remoteDoc?.history || [];

      // 2. Union with local state
      const localLiked = StorageService.getLikedSongs();
      const localPlaylists = StorageService.getPlaylists();
      const localHistory = StorageService.getHistory();

      const mergedLiked = this.mergeTracks(localLiked, remoteLiked);
      const mergedPlaylists = this.mergePlaylists(localPlaylists, remotePlaylists);
      const mergedHistory = this.mergeTracks(localHistory, remoteHistory).slice(0, 50);

      // 3. Apply merged state locally
      localStorage.setItem('harmonix_liked_songs', JSON.stringify(mergedLiked));
      localStorage.setItem('harmonix_playlists', JSON.stringify(mergedPlaylists));
      localStorage.setItem('harmonix_history', JSON.stringify(mergedHistory));
      StorageService.notifyChange('library', { mergedLiked, mergedPlaylists, mergedHistory });

      // 4. Push union back to cloud
      const newTimestamp = Math.max(Date.now(), remoteUpdatedAt + 1000);
      const pushBody = {
        doc: {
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

      this.updateStatus(SyncStatus.SYNCED);
      return {
        success: true,
        itemsCount: mergedLiked.length + mergedPlaylists.length + mergedHistory.length,
      };
    } catch (err) {
      console.error('Cloud sync failed:', err);
      this.updateStatus(SyncStatus.ERROR, err.message);
      return { success: false, error: err.message };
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
