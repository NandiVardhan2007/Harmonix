const KEYS = {
  LIKED_SONGS: 'harmonix_liked_songs',
  PLAYLISTS: 'harmonix_playlists',
  HISTORY: 'harmonix_history',
  PLAY_STATS: 'harmonix_play_stats',
  SETTINGS: 'harmonix_settings',
  DOWNLOADS: 'harmonix_downloads',
  SYNC_META: 'harmonix_sync_meta',
};

const DEFAULT_SETTINGS = {
  cloudSyncEnabled: false,
  userName: '',
  userCountry: 'India',
  fontStyle: 'default',
  appAccentIndex: 0, // 0: Red, 1: Spotify Green, 2: Cyan, 3: Emerald, 4: Amber, 5: Rose, 6: Violet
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
};

export const StorageService = {
  notifyChange(key = 'all', data = null) {
    try {
      window.dispatchEvent(new CustomEvent('harmonix:storage-change', { detail: { key, data } }));
    } catch {}
  },

  getSyncMetadata() {
    try { return JSON.parse(localStorage.getItem(KEYS.SYNC_META) || '{}'); }
    catch { return {}; }
  },

  setSyncMetadata(metadata) {
    localStorage.setItem(KEYS.SYNC_META, JSON.stringify(metadata || {}));
  },

  recordSyncChange({ type, id, source = '', playlistId = '', deleted = false }) {
    const metadata = this.getSyncMetadata();
    const key = `${id}|${source}`;
    const timestamp = new Date().toISOString();
    if (type === 'like') metadata.likeTimes = { ...(metadata.likeTimes || {}), [key]: timestamp };
    if (type === 'playlist') metadata.playlistTimes = { ...(metadata.playlistTimes || {}), [id]: timestamp };
    if (type === 'playlist_track') metadata.playlistTrackTimes = { ...(metadata.playlistTrackTimes || {}), [`${playlistId}|${key}`]: timestamp };
    if (deleted) {
      metadata.tombstones = (metadata.tombstones || []).filter((t) => !(t.type === type && t.id === id && t.source === source && t.playlistId === playlistId));
      metadata.tombstones.push({ type, id, source, playlistId, deletedAt: timestamp });
    }
    this.setSyncMetadata(metadata);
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
      this.recordSyncChange({ type: 'like', id: cleanId, source: track.source || 'saavn', deleted: true });
    } else {
      list.unshift(cleanTrack);
      this.recordSyncChange({ type: 'like', id: cleanId, source: cleanTrack.source });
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
      updatedAt: new Date().toISOString(),
      tracks: [],
    };
    list.unshift(newPl);
    this.recordSyncChange({ type: 'playlist', id: newPl.id });
    this.savePlaylists(list);
    return newPl;
  },

  deletePlaylist(playlistId) {
    const list = this.getPlaylists().filter((p) => p.id !== playlistId);
    this.recordSyncChange({ type: 'playlist', id: playlistId, deleted: true });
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
      pl.updatedAt = new Date().toISOString();
      this.recordSyncChange({ type: 'playlist', id: pl.id });
      this.recordSyncChange({ type: 'playlist_track', id: cleanTrack.id, source: cleanTrack.source, playlistId: pl.id });
      this.savePlaylists(list);
      return true;
    }
    return false;
  },

  removeTrackFromPlaylist(playlistId, trackId) {
    const list = this.getPlaylists();
    const pl = list.find((p) => p.id === playlistId);
    if (pl) {
      const removed = pl.tracks.find((t) => t.id === trackId);
      pl.tracks = pl.tracks.filter((t) => t.id !== trackId);
      pl.updatedAt = new Date().toISOString();
      if (removed) this.recordSyncChange({ type: 'playlist_track', id: removed.id, source: removed.source || 'saavn', playlistId: pl.id, deleted: true });
      this.recordSyncChange({ type: 'playlist', id: pl.id });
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
    const played = { ...track, playedAt: new Date().toISOString() };
    const history = this.getHistory().filter((t) => t.id !== track.id || (t.source || 'saavn') !== (track.source || 'saavn'));
    history.unshift(played);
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

      let modified = false;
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
    const previous = this.getSettings();
    const syncedKeys = ['userName', 'userCountry', 'fontStyle', 'appAccentIndex', 'streamingQuality', 'downloadQuality', 'audioNormalization', 'crossfadeDuration', 'gaplessPlayback', 'dataSaverMode', 'offlineMode', 'dynamicArtworkTheme', 'lyricsAlignment'];
    const metadata = this.getSyncMetadata();
    metadata.preferenceTimes = { ...(metadata.preferenceTimes || {}) };
    for (const key of syncedKeys) {
      if (JSON.stringify(previous[key]) !== JSON.stringify(settings[key])) metadata.preferenceTimes[key] = new Date().toISOString();
    }
    this.setSyncMetadata(metadata);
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
      version: '2.2.4',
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

  applySyncedLibrary(doc) {
    const settings = this.getSettings();
    for (const [key, entry] of Object.entries(doc.preferences || {})) {
      if (!entry || !Object.hasOwn(entry, 'value')) continue;
      if (key === 'dataSaverMode') settings.dataSaver = Boolean(entry.value);
      else if (['streamingQuality', 'downloadQuality'].includes(key)) settings[key] = String(entry.value);
      else if (Object.hasOwn(settings, key)) settings[key] = entry.value;
    }
    localStorage.setItem(KEYS.LIKED_SONGS, JSON.stringify((doc.likes || []).map((item) => item.track || item)));
    localStorage.setItem(KEYS.PLAYLISTS, JSON.stringify((doc.playlists || []).map((item) => ({
      ...item, createdAt: item.createdAt ? new Date(item.createdAt).getTime() : Date.now(),
      tracks: (item.tracks || []).map(({ addedAt, updatedAt, ...track }) => track),
    }))));
    localStorage.setItem(KEYS.HISTORY, JSON.stringify((doc.history || []).map(({ playedAt, ...track }) => ({ ...track, playedAt }))));
    this.saveSettings(settings);
    const metadata = this.getSyncMetadata();
    metadata.tombstones = doc.tombstones || [];
    metadata.preferenceTimes = { ...(metadata.preferenceTimes || {}) };
    for (const [key, entry] of Object.entries(doc.preferences || {})) metadata.preferenceTimes[key] = entry.updatedAt;
    metadata.likeTimes = Object.fromEntries((doc.likes || []).map((item) => [`${(item.track || item).id}|${(item.track || item).source || 'saavn'}`, item.updatedAt]));
    metadata.playlistTimes = Object.fromEntries((doc.playlists || []).map((item) => [item.id, item.updatedAt]));
    metadata.playlistTrackTimes = Object.fromEntries((doc.playlists || []).flatMap((playlist) =>
      (playlist.tracks || []).map((track) => [`${playlist.id}|${track.id}|${track.source || 'saavn'}`, track.addedAt || track.updatedAt]),
    ));
    this.setSyncMetadata(metadata);
    this.notifyChange('all', doc);
  },
};

