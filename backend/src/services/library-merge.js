const DEFAULT_HISTORY_CAP = 500;

function timestamp(value) {
  const parsed = Date.parse(value || '');
  return Number.isFinite(parsed) ? parsed : 0;
}

function trackKey(value) {
  return `${String(value?.id || '').trim()}\u0000${String(value?.source || '').trim()}`;
}

function putLatest(map, key, value, dateOf) {
  if (!key || key.startsWith('\u0000')) return;
  const previous = map.get(key);
  if (!previous || timestamp(dateOf(value)) >= timestamp(dateOf(previous))) map.set(key, value);
}

function mergeTombstones(...lists) {
  const map = new Map();
  for (const item of lists.flat()) {
    if (!item || typeof item !== 'object' || !item.type || !item.id || !item.deletedAt) continue;
    const key = `${item.type}\u0000${item.playlistId || ''}\u0000${item.id}\u0000${item.source || ''}`;
    putLatest(map, key, item, (entry) => entry.deletedAt);
  }
  return [...map.values()].sort((a, b) => timestamp(a.deletedAt) - timestamp(b.deletedAt));
}

function tombstoneMap(tombstones) {
  return new Map(tombstones.map((item) => [
    `${item.type}\u0000${item.playlistId || ''}\u0000${item.id}\u0000${item.source || ''}`,
    timestamp(item.deletedAt),
  ]));
}

function isDeleted(tombstones, type, id, source = '', playlistId = '') {
  const deletedAt = tombstones.get(`${type}\u0000${playlistId}\u0000${id}\u0000${source}`);
  return deletedAt !== undefined && deletedAt >= 0;
}

function mergeLibraries(local = {}, cloud = {}, { maxHistory = DEFAULT_HISTORY_CAP } = {}) {
  const tombstones = mergeTombstones(local.tombstones || [], cloud.tombstones || []);
  const deleted = tombstoneMap(tombstones);

  const likesByKey = new Map();
  for (const like of [...(local.likes || []), ...(cloud.likes || [])]) {
    const track = like?.track || like;
    const key = trackKey(track);
    putLatest(likesByKey, key, like, (item) => item.updatedAt || item.track?.updatedAt);
  }
  const likes = [...likesByKey.entries()]
    .filter(([key, like]) => {
      const [id, source] = key.split('\u0000');
      const removedAt = deleted.get(`like\u0000\u0000${id}\u0000${source}`);
      return !like.deletedAt && (removedAt === undefined || timestamp(like.updatedAt || like.track?.updatedAt) > removedAt);
    })
    .map(([, like]) => like)
    .sort((a, b) => timestamp(b.updatedAt) - timestamp(a.updatedAt));

  const historyByKey = new Map();
  for (const item of [...(local.history || []), ...(cloud.history || [])]) {
    const key = `${trackKey(item)}\u0000${item?.playedAt || ''}`;
    putLatest(historyByKey, key, item, (entry) => entry.playedAt);
  }
  const history = [...historyByKey.values()]
    .filter((item) => !item.deletedAt)
    .sort((a, b) => timestamp(b.playedAt) - timestamp(a.playedAt))
    .slice(0, Math.max(0, maxHistory));

  const playlistsById = new Map();
  for (const playlist of [...(local.playlists || []), ...(cloud.playlists || [])]) {
    putLatest(playlistsById, String(playlist?.id || ''), playlist, (item) => item.updatedAt || item.createdAt);
  }
  const playlists = [...playlistsById.entries()].flatMap(([playlistId, metadata]) => {
    const playlistTombstone = deleted.get(`playlist\u0000\u0000${playlistId}\u0000`);
    if (metadata.deletedAt || (playlistTombstone !== undefined && timestamp(metadata.updatedAt || metadata.createdAt) <= playlistTombstone)) return [];
    const tracksByKey = new Map();
    const candidates = [
      ...(local.playlists || []).find((item) => String(item.id) === playlistId)?.tracks || [],
      ...(cloud.playlists || []).find((item) => String(item.id) === playlistId)?.tracks || [],
    ];
    for (const item of candidates) putLatest(tracksByKey, trackKey(item), item, (entry) => entry.addedAt || entry.updatedAt);
    const tracks = [...tracksByKey.entries()].filter(([key, item]) => {
      const [id, source] = key.split('\u0000');
      const removedAt = deleted.get(`playlist_track\u0000${playlistId}\u0000${id}\u0000${source}`);
      return !item.deletedAt && (removedAt === undefined || timestamp(item.addedAt || item.updatedAt) > removedAt);
    }).map(([, item]) => item).sort((a, b) => timestamp(a.addedAt) - timestamp(b.addedAt));
    return [{ ...metadata, tracks }];
  }).sort((a, b) => timestamp(b.updatedAt || b.createdAt) - timestamp(a.updatedAt || a.createdAt));

  const preferences = {};
  for (const [key, setting] of Object.entries({ ...(cloud.preferences || {}), ...(local.preferences || {}) })) {
    const localSetting = local.preferences?.[key];
    const cloudSetting = cloud.preferences?.[key];
    preferences[key] = !cloudSetting || (localSetting && timestamp(localSetting.updatedAt) > timestamp(cloudSetting.updatedAt))
      ? localSetting
      : cloudSetting;
  }

  return { version: 1, likes, playlists, history, preferences, tombstones };
}

module.exports = { mergeLibraries, DEFAULT_HISTORY_CAP };
