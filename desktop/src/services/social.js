import { AuthService } from './auth';
import { StorageService } from './storage';

export const USERNAME_REGEX = /^[a-z0-9.@]{3,24}$/;
export const USERNAME_RULE = '3-24 characters using only a-z, 0-9, . and @.';

function getApiBase() {
  const settings = StorageService.getSettings();
  return String(settings.syncBaseUrl || 'https://harmonix-api-mqsh.onrender.com').replace(/\/+$/, '');
}

async function authedFetch(path, options = {}) {
  const token = await AuthService.getIdToken();
  if (!token) {
    return { ok: false, status: 401, data: { message: 'Sign in required' } };
  }
  try {
    const res = await fetch(`${getApiBase()}${path}`, {
      ...options,
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`,
        ...(options.headers || {}),
      },
    });
    const data = await res.json().catch(() => ({}));
    return { ok: res.ok, status: res.status, data };
  } catch (err) {
    return { ok: false, status: 0, data: { message: err?.message || 'Network error' } };
  }
}

function readFileAsDataUrl(file) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result || ''));
    reader.onerror = () => reject(new Error('Could not read selected file'));
    reader.readAsDataURL(file);
  });
}

export const SocialService = {
  normalizeUsername(raw) {
    return String(raw || '')
      .trim()
      .toLowerCase()
      .replace(/[^a-z0-9.@]/g, '')
      .slice(0, 24);
  },

  isValidUsername(raw) {
    return USERNAME_REGEX.test(String(raw || '').trim().toLowerCase());
  },

  async getProfileOverview() {
    const res = await authedFetch('/api/v1/me/profile');
    if (!res.ok) return { success: false, error: res.data?.message || 'Failed to load profile' };
    return { success: true, ...res.data };
  },

  async checkUsernameAvailable(username) {
    const clean = String(username || '').trim().toLowerCase();
    if (!USERNAME_REGEX.test(clean)) {
      return { available: false, reason: USERNAME_RULE };
    }
    const res = await authedFetch(`/api/v1/me/username-available?username=${encodeURIComponent(clean)}`);
    if (!res.ok) return { available: false, reason: res.data?.message || 'Could not check availability' };
    return res.data;
  },

  async updateProfile({ displayName, username }) {
    const payload = {};
    if (typeof displayName === 'string' && displayName.trim()) {
      payload.displayName = displayName.trim();
    }
    if (typeof username === 'string') {
      const clean = username.trim().toLowerCase();
      if (!USERNAME_REGEX.test(clean)) {
        return { success: false, error: USERNAME_RULE };
      }
      payload.username = clean;
    }

    const res = await authedFetch('/api/v1/me', {
      method: 'PUT',
      body: JSON.stringify(payload),
    });
    if (!res.ok) {
      return { success: false, error: res.data?.message || 'Failed to update profile' };
    }
    if (payload.displayName) {
      await AuthService.updateDisplayName(payload.displayName);
    }
    window.dispatchEvent(new CustomEvent('harmonix:profile-updated', { detail: res.data }));
    return { success: true, user: res.data };
  },

  async uploadAvatar(file) {
    if (!file) return { success: false, error: 'No image selected' };
    const allowed = ['image/png', 'image/jpeg', 'image/jpg', 'image/webp', 'image/gif'];
    if (!allowed.includes(String(file.type || '').toLowerCase())) {
      return { success: false, error: 'Choose a PNG, JPG, WebP, or GIF image.' };
    }
    if (file.size > 5 * 1024 * 1024) {
      return { success: false, error: 'Image must be 5 MB or smaller.' };
    }
    try {
      const dataUrl = await readFileAsDataUrl(file);
      const res = await authedFetch('/api/v1/files/avatar', {
        method: 'POST',
        body: JSON.stringify({ dataUrl, contentType: file.type }),
      });
      if (!res.ok) {
        return { success: false, error: res.data?.message || 'Failed to upload profile photo' };
      }
      const current = AuthService.getCurrentUser();
      if (current && res.data?.avatarUrl) {
        AuthService.setCurrentUser({ ...current, photoUrl: res.data.avatarUrl });
      }
      window.dispatchEvent(new CustomEvent('harmonix:profile-updated', { detail: res.data }));
      return { success: true, avatarUrl: res.data?.avatarUrl };
    } catch (err) {
      return { success: false, error: err?.message || 'Upload failed' };
    }
  },

  async updateListeningPresence({ isListening, track }) {
    if (!AuthService.getCurrentUser()) return;
    const payload =
      isListening && track?.title
        ? {
            isListening: true,
            trackId: track.id ? String(track.id) : null,
            title: track.title,
            artist: track.artist || '',
            album: track.album || '',
            artworkUrl: track.imageUrl || '',
            durationMs: Math.max(0, Number(track.durationMs) || 0),
          }
        : { isListening: false };

    await authedFetch('/api/v1/me/presence', {
      method: 'PUT',
      body: JSON.stringify(payload),
    });
  },

  async getFriendsOverview() {
    const res = await authedFetch('/api/v1/friends');
    if (!res.ok) {
      return { success: false, error: res.data?.message || 'Failed to load friends', friends: [], incomingRequests: [], outgoingRequests: [] };
    }
    return {
      success: true,
      friends: res.data?.friends || [],
      incomingRequests: res.data?.incomingRequests || [],
      outgoingRequests: res.data?.outgoingRequests || [],
    };
  },

  async searchUsers(query) {
    const clean = String(query || '').trim();
    if (clean.replace(/^@/, '').length < 2) return [];
    const res = await authedFetch(`/api/v1/friends/search?q=${encodeURIComponent(clean)}`);
    return res.ok ? res.data?.users || [] : [];
  },

  async sendFriendRequest({ toUid, username } = {}) {
    const res = await authedFetch('/api/v1/friends/request', {
      method: 'POST',
      body: JSON.stringify({ toUid, username }),
    });
    if (!res.ok) return { success: false, error: res.data?.message || 'Could not send request' };
    return { success: true, status: res.data?.status };
  },

  async respondFriendRequest(requestId, action) {
    const res = await authedFetch('/api/v1/friends/respond', {
      method: 'POST',
      body: JSON.stringify({ requestId, action }),
    });
    return { success: res.ok, error: res.data?.message };
  },

  async removeFriend(friendUid) {
    const res = await authedFetch(`/api/v1/friends/${encodeURIComponent(friendUid)}`, {
      method: 'DELETE',
    });
    return { success: res.ok };
  },
};
