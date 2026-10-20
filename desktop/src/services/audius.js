const APP_NAME = 'Harmonix';
const DISCOVERY_NODES = [
  'https://discoveryprovider.audius.co',
  'https://audius-discovery-1.cultur3stake.com',
  'https://audius-discovery-2.cultur3stake.com',
  'https://discoveryprovider2.audius.co',
];

let activeNodeIndex = 0;

function getActiveNode() {
  return DISCOVERY_NODES[activeNodeIndex % DISCOVERY_NODES.length];
}

export const AudiusService = {
  async search(query, limit = 20) {
    if (!query || !query.trim()) return [];
    const q = query.trim();

    for (let attempt = 0; attempt < DISCOVERY_NODES.length; attempt++) {
      const idx = (activeNodeIndex + attempt) % DISCOVERY_NODES.length;
      const node = DISCOVERY_NODES[idx];
      try {
        const res = await fetch(`${node}/v1/tracks/search?query=${encodeURIComponent(q)}&app_name=${APP_NAME}&limit=${limit}`);
        if (!res.ok) continue;
        const json = await res.json();
        if (json.data && Array.isArray(json.data)) {
          activeNodeIndex = idx;
          return json.data.map((item) => this.toTrack(item, node));
        }
      } catch (e) {}
    }
    return [];
  },

  async trending(limit = 20) {
    for (let attempt = 0; attempt < DISCOVERY_NODES.length; attempt++) {
      const idx = (activeNodeIndex + attempt) % DISCOVERY_NODES.length;
      const node = DISCOVERY_NODES[idx];
      try {
        const res = await fetch(`${node}/v1/tracks/trending?app_name=${APP_NAME}&limit=${limit}`);
        if (!res.ok) continue;
        const json = await res.json();
        if (json.data && Array.isArray(json.data)) {
          activeNodeIndex = idx;
          return json.data.map((item) => this.toTrack(item, node));
        }
      } catch (e) {}
    }
    return [];
  },

  toTrack(item, node) {
    const id = item.id || '';
    const title = (item.title || 'Unknown').trim();
    const artist = (item.user?.name || item.user?.handle || 'Audius Artist').trim();
    const artwork = item.artwork || {};
    const img = artwork['1000x1000'] || artwork['480x480'] || artwork['150x150'] || null;
    const durSec = item.duration || 0;
    const directStreamUrl = `${node}/v1/tracks/${id}/stream?app_name=${APP_NAME}`;

    return {
      id: `audius_${id}`,
      title,
      artist,
      album: item.genre || 'Audius Original',
      imageUrl: img,
      streamUrl: directStreamUrl,
      source: 'audius',
      durationMs: durSec > 0 ? durSec * 1000 : null,
    };
  },

  async resolve(track) {
    if (track.streamUrl && track.streamUrl.startsWith('http')) return track;
    const rawId = track.id.replace('audius_', '');
    const directStreamUrl = `${getActiveNode()}/v1/tracks/${rawId}/stream?app_name=${APP_NAME}`;
    return { ...track, streamUrl: directStreamUrl };
  },
};
