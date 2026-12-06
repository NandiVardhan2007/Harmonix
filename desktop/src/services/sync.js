import { deviceLogin } from './deviceLogin';
import { StorageService } from './storage';

const SYNCED_PREFERENCES = ['userName', 'userCountry', 'fontStyle', 'appAccentIndex', 'streamingQuality', 'downloadQuality', 'audioNormalization', 'crossfadeDuration', 'gaplessPlayback', 'dataSaverMode', 'offlineMode', 'dynamicArtworkTheme', 'lyricsAlignment'];
const iso = (value) => {
  if (!value) return '1970-01-01T00:00:00.000Z';
  if (typeof value === 'number') return new Date(value).toISOString();
  const parsed = new Date(value);
  return Number.isNaN(parsed.getTime()) ? '1970-01-01T00:00:00.000Z' : parsed.toISOString();
};
const time = (value) => new Date(value || 0).getTime() || 0;
const trackKey = (track) => `${String(track?.id || '').trim()}\u0000${String(track?.source || 'saavn').trim()}`;

export function localLibraryDocument() {
  const metadata = StorageService.getSyncMetadata();
  const settings = StorageService.getSettings();
  return {
    version: 1,
    likes: StorageService.getLikedSongs().map((track) => ({ track, updatedAt: iso(metadata.likeTimes?.[`${track.id}|${track.source || 'saavn'}`]) })),
    playlists: StorageService.getPlaylists().map((playlist) => ({
      ...playlist,
      updatedAt: iso(metadata.playlistTimes?.[playlist.id] || playlist.updatedAt || playlist.createdAt),
      createdAt: iso(playlist.createdAt),
      tracks: (playlist.tracks || []).map((track) => ({ ...track, addedAt: iso(metadata.playlistTrackTimes?.[`${playlist.id}|${track.id}|${track.source || 'saavn'}`] || playlist.createdAt) })),
    })),
    history: StorageService.getHistory().map((track) => ({ ...track, playedAt: iso(track.playedAt) })),
    preferences: Object.fromEntries(SYNCED_PREFERENCES.map((key) => [key, { value: key === 'dataSaverMode' ? settings.dataSaver : settings[key], updatedAt: iso(metadata.preferenceTimes?.[key]) }])),
    tombstones: metadata.tombstones || [],
  };
}

export function mergeLocalAndCloud(local, cloud, maxHistory = 500) {
  const tombstoneKey = (item) => `${item.type}\u0000${item.playlistId || ''}\u0000${item.id}\u0000${item.source || ''}`;
  const tombstones = new Map();
  for (const item of [...(local.tombstones || []), ...(cloud.tombstones || [])]) {
    const key = tombstoneKey(item);
    if (!tombstones.has(key) || time(item.deletedAt) > time(tombstones.get(key).deletedAt)) tombstones.set(key, item);
  }
  const tombstoneList = [...tombstones.values()];
  const deleted = new Map(tombstoneList.map((item) => [tombstoneKey(item), time(item.deletedAt)]));
  const latestMap = (items, keyOf, stampOf) => {
    const map = new Map();
    for (const item of items) {
      const key = keyOf(item);
      if (!key) continue;
      const previous = map.get(key);
      if (!previous || time(stampOf(item)) >= time(stampOf(previous))) map.set(key, item);
    }
    return map;
  };
  const likesById = latestMap([...(local.likes || []), ...(cloud.likes || [])], (item) => trackKey(item.track || item), (item) => item.updatedAt);
  const likes = [...likesById.entries()].filter(([key, item]) => {
    const [id, source] = key.split('\u0000');
    const removal = deleted.get(`like\u0000\u0000${id}\u0000${source}`);
    return !item.deletedAt && (removal === undefined || time(item.updatedAt) > removal);
  }).map(([, item]) => item).sort((a, b) => time(b.updatedAt) - time(a.updatedAt));

  const historyById = latestMap([...(local.history || []), ...(cloud.history || [])], (item) => `${trackKey(item)}\u0000${item.playedAt}`, (item) => item.playedAt);
  const history = [...historyById.values()].filter((item) => !item.deletedAt).sort((a, b) => time(b.playedAt) - time(a.playedAt)).slice(0, maxHistory);

  const playlistSources = [...(local.playlists || []), ...(cloud.playlists || [])];
  const playlistsById = latestMap(playlistSources, (item) => String(item.id || ''), (item) => item.updatedAt || item.createdAt);
  const playlists = [...playlistsById.entries()].flatMap(([id, metadata]) => {
    const removed = deleted.get(`playlist\u0000\u0000${id}\u0000`);
    if (metadata.deletedAt || (removed !== undefined && time(metadata.updatedAt || metadata.createdAt) <= removed)) return [];
    const tracksById = latestMap(playlistSources.filter((item) => String(item.id) === id).flatMap((item) => item.tracks || []), trackKey, (item) => item.addedAt || item.updatedAt);
    const tracks = [...tracksById.entries()].filter(([key, item]) => {
      const [trackId, source] = key.split('\u0000');
      const removal = deleted.get(`playlist_track\u0000${id}\u0000${trackId}\u0000${source}`);
      return !item.deletedAt && (removal === undefined || time(item.addedAt || item.updatedAt) > removal);
    }).map(([, item]) => item).sort((a, b) => time(a.addedAt) - time(b.addedAt));
    return [{ ...metadata, tracks }];
  }).sort((a, b) => time(b.updatedAt || b.createdAt) - time(a.updatedAt || a.createdAt));

  const preferences = {};
  for (const key of new Set([...Object.keys(local.preferences || {}), ...Object.keys(cloud.preferences || {})])) {
    const l = local.preferences?.[key], c = cloud.preferences?.[key];
    preferences[key] = !c || (l && time(l.updatedAt) > time(c.updatedAt)) ? l : c;
  }
  return { version: 1, likes, playlists, history, preferences, tombstones: tombstoneList };
}

export function createSyncService({ api = deviceLogin, storage = StorageService } = {}) {
  return {
    async preview(session) {
      const cloud = await api.getLibrary(session);
      const local = localLibraryDocument();
      return { revision: cloud.revision, cloud: cloud.doc, local, merged: mergeLocalAndCloud(local, cloud.doc) };
    },
    async apply(session, preview) {
      const result = await api.putLibrary(session, preview.revision, preview.merged);
      storage.applySyncedLibrary(result.doc);
      return result;
    },
    exportAccount: (session) => api.exportAccount(session),
    deleteAccount: (session) => api.deleteAccount(session),
  };
}

export const syncService = createSyncService();
