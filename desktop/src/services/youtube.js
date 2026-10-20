const PIPED_INSTANCES = [
  'https://pipedapi.kavin.rocks',
  'https://api.piped.privacydev.net',
  'https://pipedapi.tokhmi.xyz',
];

const TITLE_CLEANERS = [
  /\s*[([][Oo]fficial\s+([Mm]usic\s+)?[Vv]ideo[)\]]/g,
  /\s*[([][Oo]fficial\s+[Aa]udio[)\]]/g,
  /\s*[([][Ll]yrics?\s+[Vv]ideo[)\]]/g,
  /\s*[([][Ll]yrics?[)\]]/g,
  /\s*[([][Aa]udio[)\]]/g,
  /\s*[([][Hh][Dd][)\]]/g,
  /\s*[([]4[Kk][)\]]/g,
];

function cleanTitle(raw) {
  let cleaned = raw || '';
  for (const re of TITLE_CLEANERS) {
    cleaned = cleaned.replace(re, '');
  }
  return cleaned.trim() || raw;
}

export const YouTubeService = {
  async search(query, limit = 20) {
    if (!query) return [];
    const q = query.toLowerCase();
    const searchQuery = q.includes('audio') || q.includes('song') ? query : `${query} audio`;

    for (const base of PIPED_INSTANCES) {
      try {
        const res = await fetch(`${base}/search?q=${encodeURIComponent(searchQuery)}&filter=music_songs`);
        if (!res.ok) continue;
        const data = await res.json();
        const items = data.items || [];
        if (items.length > 0) {
          return items.slice(0, limit).map((v) => {
            const rawTitle = v.title || '';
            const id = (v.url || '').replace('/watch?v=', '');
            return {
              id: `yt_${id}`,
              title: cleanTitle(rawTitle),
              artist: (v.uploaderName || '').replace(' - Topic', '').replace('VEVO', '').trim(),
              album: 'YouTube Music',
              imageUrl: v.thumbnail || `https://i.ytimg.com/vi/${id}/hqdefault.jpg`,
              streamUrl: null,
              source: 'youtube',
              durationMs: v.duration > 0 ? v.duration * 1000 : null,
            };
          });
        }
      } catch (e) {}
    }
    return [];
  },

  async resolve(track) {
    if (track.streamUrl && track.streamUrl.startsWith('http')) return track;
    const rawId = track.id.replace('yt_', '');

    for (const base of PIPED_INSTANCES) {
      try {
        const res = await fetch(`${base}/streams/${rawId}`);
        if (!res.ok) continue;
        const data = await res.json();
        const audioStreams = data.audioStreams || [];
        if (audioStreams.length > 0) {
          // Sort by bitrate ascending (or best M4A)
          const sorted = audioStreams.sort((a, b) => (a.bitrate || 0) - (b.bitrate || 0));
          const best = sorted.find((s) => s.format === 'M4A' || (s.mimeType && s.mimeType.includes('audio/mp4'))) || sorted[0];
          if (best && best.url) {
            return { ...track, streamUrl: best.url };
          }
        }
      } catch (e) {}
    }

    return track;
  },

  async relatedTo(track, limit = 15) {
    return this.search(`${track.artist} similar songs`, limit);
  },
};
