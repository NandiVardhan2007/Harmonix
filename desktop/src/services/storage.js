const KEYS = {
  LIKED_SONGS: 'harmonix_liked_songs',
  PLAYLISTS: 'harmonix_playlists',
  HISTORY: 'harmonix_history',
  PLAY_STATS: 'harmonix_play_stats',
  SETTINGS: 'harmonix_settings',
  DOWNLOADS: 'harmonix_downloads',
};

const DEFAULT_SETTINGS = {
  userName: '',
  userCountry: 'India',
  fontStyle: 'default',
  appAccentIndex: 0, // 0: Red, 1: Spotify Green, 2: Cyan, 3: Emerald, 4: Amber, 5: Rose, 6: Violet
  appLogo: 'vermilion',
  streamingQuality: '320', // '320' | '160' | '96'
  downloadQuality: '320',
  audioNormalization: true,
  crossfadeDuration: 3,
  gaplessPlayback: true,
  autoplay: true,
  dataSaver: false,
  offlineMode: false,
  dynamicArtworkTheme: true,
  lyricsAlignment: 'center',
  lyricsLanguage: 'original',
  customDownloadPath: '',
  aiProvider: 'groq',
  groqKey: '',
  openRouterKey: '',
  nimKey: '',
  customAiEndpoint: '',
  customAiKey: '',
  customAiModel: '',
  scrobblingEnabled: false,
  listenBrainzToken: '',
  lastFmSession: '',
  termsAccepted: false,
  termsAcceptedAt: null,
  diagnosticsConsent: false,
  diagnosticsUpdatedAt: null,
  syncBaseUrl: 'https://harmonix-api-mqsh.onrender.com',
};

export const StorageService = {
  notifyChange(key = 'all', data = null) {
    try {
      window.dispatchEvent(new CustomEvent('harmonix:storage-change', { detail: { key, data } }));
    } catch {}
  },

  // Liked songs
  getLikedSongs() {
    try {
      const data = localStorage.getItem(KEYS.LIKED_SONGS);
      return data ? JSON.parse(data) : [];
    } catch {
      return [];
    }
  },

  isLiked(trackId) {
    if (!trackId) return false;
    const cleanId = String(trackId).trim();
    const list = this.getLikedSongs();
    return list.some((t) => String(t.id).trim() === cleanId);
  },

  toggleLike(track) {
    if (!track || !track.id) return false;
    const cleanId = String(track.id).trim();
    const cleanTrack = {
      id: cleanId,
      title: String(track.title || 'Unknown Title'),
      artist: String(track.artist || 'Unknown Artist'),
      album: track.album ? String(track.album) : '',
      imageUrl: track.imageUrl || null,
      streamUrl: track.streamUrl || null,
      source: track.source || 'saavn',
      durationMs: track.durationMs ? Math.round(Number(track.durationMs)) : null,
      year: track.year ? String(track.year) : null,
      singers: track.singers ? String(track.singers) : null,
      composers: track.composers ? String(track.composers) : null,
      lyricists: track.lyricists ? String(track.lyricists) : null,
      label: track.label ? String(track.label) : null,
      copyright: track.copyright ? String(track.copyright) : null,
    };

    const list = this.getLikedSongs();
    const idx = list.findIndex((t) => String(t.id).trim() === cleanId);
    let isNowLiked = false;
    if (idx >= 0) {
      list.splice(idx, 1);
    } else {
      list.unshift(cleanTrack);
      isNowLiked = true;
    }
    localStorage.setItem(KEYS.LIKED_SONGS, JSON.stringify(list));
    this.notifyChange('liked_songs', list);
    return isNowLiked;
  },

  // Custom playlists
  getPlaylists() {
    try {
      const data = localStorage.getItem(KEYS.PLAYLISTS);
      return data ? JSON.parse(data) : [];
    } catch {
      return [];
    }
  },

  savePlaylists(playlists) {
    localStorage.setItem(KEYS.PLAYLISTS, JSON.stringify(playlists));
    this.notifyChange('playlists', playlists);
  },

  createPlaylist(name, description = '') {
    const list = this.getPlaylists();
    const newPl = {
      id: `pl_${Date.now()}`,
      name: name.trim() || 'My Playlist',
      description,
      createdAt: Date.now(),
      tracks: [],
    };
    list.unshift(newPl);
    this.savePlaylists(list);
    return newPl;
  },

  deletePlaylist(playlistId) {
    const list = this.getPlaylists().filter((p) => p.id !== playlistId);
    this.savePlaylists(list);
  },

  addTrackToPlaylist(playlistId, track) {
    const list = this.getPlaylists();
    const pl = list.find((p) => p.id === playlistId);
    if (!pl || !track || !track.id) return false;
    const cleanId = String(track.id).trim();
    if (!pl.tracks.some((t) => String(t.id).trim() === cleanId)) {
      const cleanTrack = {
        id: cleanId,
        title: String(track.title || 'Unknown Title'),
        artist: String(track.artist || 'Unknown Artist'),
        album: track.album ? String(track.album) : '',
        imageUrl: track.imageUrl || null,
        streamUrl: track.streamUrl || null,
        source: track.source || 'saavn',
        durationMs: track.durationMs ? Math.round(Number(track.durationMs)) : null,
        year: track.year ? String(track.year) : null,
        singers: track.singers ? String(track.singers) : null,
        composers: track.composers ? String(track.composers) : null,
        lyricists: track.lyricists ? String(track.lyricists) : null,
        label: track.label ? String(track.label) : null,
        copyright: track.copyright ? String(track.copyright) : null,
      };
      pl.tracks.push(cleanTrack);
      this.savePlaylists(list);
      return true;
    }
    return false;
  },

  removeTrackFromPlaylist(playlistId, trackId) {
    const list = this.getPlaylists();
    const pl = list.find((p) => p.id === playlistId);
    if (pl) {
      pl.tracks = pl.tracks.filter((t) => t.id !== trackId);
      this.savePlaylists(list);
    }
  },

  // Play history
  getHistory() {
    try {
      const data = localStorage.getItem(KEYS.HISTORY);
      return data ? JSON.parse(data) : [];
    } catch {
      return [];
    }
  },

  addToHistory(track) {
    if (!track || !track.id) return;
    const history = this.getHistory().filter((t) => t.id !== track.id);
    history.unshift(track);
    localStorage.setItem(KEYS.HISTORY, JSON.stringify(history.slice(0, 50)));
    this.notifyChange('history', history);

    // Also update lifetime play stats
    this.recordPlayStat(track);
  },

  // Play stats (Harmonix Wrapped)
  getPlayStats() {
    try {
      const data = localStorage.getItem(KEYS.PLAY_STATS);
      return data ? JSON.parse(data) : [];
    } catch {
      return [];
    }
  },

  recordPlayStat(track) {
    if (!track || !track.id) return;
    const stats = this.getPlayStats();
    const idx = stats.findIndex((s) => s.track.id === track.id);
    if (idx >= 0) {
      stats[idx].count += 1;
      stats[idx].lastPlayed = Date.now();
      stats[idx].track = track;
    } else {
      stats.push({
        track,
        count: 1,
        lastPlayed: Date.now(),
      });
    }
    stats.sort((a, b) => b.count - a.count);
    localStorage.setItem(KEYS.PLAY_STATS, JSON.stringify(stats.slice(0, 500)));
  },

  // Settings
  getSettings() {
    try {
      const data = localStorage.getItem(KEYS.SETTINGS);
      const parsed = data ? JSON.parse(data) : {};
      const settings = { ...DEFAULT_SETTINGS, ...parsed };

      // Migrate legacy localhost backend URL to production cloud backend
      let modified = false;
      if (
        !settings.syncBaseUrl ||
        String(settings.syncBaseUrl).trim().replace(/\/+$/, '') === 'https://harmonix-backend-uvh9.onrender.com' ||
        settings.syncBaseUrl.includes('localhost') ||
        settings.syncBaseUrl.includes('127.0.0.1')
      ) {
        settings.syncBaseUrl = DEFAULT_SETTINGS.syncBaseUrl;
        modified = true;
      }

      // Migrate legacy hardcoded user name if present
      if (settings.userName === 'Nandi') {
        settings.userName = '';
        modified = true;
      }

      // Migrate country if it contains emoji
      if (settings.userCountry && settings.userCountry.includes('🇮🇳')) {
        settings.userCountry = 'India';
        modified = true;
      }

      if (modified) {
        this.saveSettings(settings);
      }

      return settings;
    } catch {
      return DEFAULT_SETTINGS;
    }
  },

  saveSettings(settings) {
    localStorage.setItem(KEYS.SETTINGS, JSON.stringify(settings));
    this.notifyChange('settings', settings);
  },

  // Downloads manifest
  getDownloads() {
    try {
      const data = localStorage.getItem(KEYS.DOWNLOADS);
      return data ? JSON.parse(data) : [];
    } catch {
      return [];
    }
  },

  recordDownload(track, localPath) {
    const downloads = this.getDownloads().filter((d) => d.id !== track.id);
    downloads.unshift({ ...track, localPath, downloadedAt: Date.now() });
    localStorage.setItem(KEYS.DOWNLOADS, JSON.stringify(downloads));
    this.notifyChange('downloads', downloads);
  },

  clearDownloads() {
    localStorage.removeItem(KEYS.DOWNLOADS);
    this.notifyChange('downloads', []);
  },

  clearCache() {
    try {
      sessionStorage.clear();
      if ('caches' in window) {
        caches.keys().then((names) => {
          names.forEach((name) => caches.delete(name));
        });
      }
      return true;
    } catch {
      return false;
    }
  },

  // Backup & Restore
  exportBackup() {
    const backup = {
      version: '3.0.0',
      exportedAt: new Date().toISOString(),
      likedSongs: this.getLikedSongs(),
      playlists: this.getPlaylists(),
      history: this.getHistory(),
      playStats: this.getPlayStats(),
      settings: this.getSettings(),
    };
    return JSON.stringify(backup, null, 2);
  },

  importBackup(jsonString) {
    try {
      const data = typeof jsonString === 'string' ? JSON.parse(jsonString) : jsonString;
      if (data.likedSongs && Array.isArray(data.likedSongs)) {
        localStorage.setItem(KEYS.LIKED_SONGS, JSON.stringify(data.likedSongs));
      }
      if (data.playlists && Array.isArray(data.playlists)) {
        localStorage.setItem(KEYS.PLAYLISTS, JSON.stringify(data.playlists));
      }
      if (data.history && Array.isArray(data.history)) {
        localStorage.setItem(KEYS.HISTORY, JSON.stringify(data.history));
      }
      if (data.playStats && Array.isArray(data.playStats)) {
        localStorage.setItem(KEYS.PLAY_STATS, JSON.stringify(data.playStats));
      }
      if (data.settings && typeof data.settings === 'object') {
        localStorage.setItem(KEYS.SETTINGS, JSON.stringify({ ...DEFAULT_SETTINGS, ...data.settings }));
      }
      this.notifyChange('all', data);
      return { success: true };
    } catch (err) {
      return { success: false, error: err.message };
    }
  },
};

