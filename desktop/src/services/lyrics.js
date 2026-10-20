import { decodeHtml } from './saavn';

const LRCLIB_BASE = 'https://lrclib.net/api';

/**
 * Parses raw LRC text format [mm:ss.xx] into structured line array.
 */
export function parseLrc(lrcText, offsetMs = 0) {
  if (!lrcText || typeof lrcText !== 'string') return [];
  const lines = lrcText.split('\n');
  const result = [];
  const timeRegex = /\[(\d{2}):(\d{2})\.?(\d{2,3})?\]/g;

  for (const line of lines) {
    const trimmed = line.trim();
    if (!trimmed) continue;

    timeRegex.lastIndex = 0;
    const matches = [...trimmed.matchAll(timeRegex)];
    if (matches.length > 0) {
      const text = trimmed.replace(timeRegex, '').trim();
      for (const match of matches) {
        const min = parseInt(match[1], 10);
        const sec = parseInt(match[2], 10);
        const msPart = match[3] ? (match[3].length === 2 ? parseInt(match[3], 10) * 10 : parseInt(match[3], 10)) : 0;
        const totalMs = min * 60000 + sec * 1000 + msPart + offsetMs;

        result.push({
          timeMs: Math.max(0, totalMs),
          text: decodeHtml(text),
        });
      }
    }
  }

  return result.sort((a, b) => a.timeMs - b.timeMs);
}

/**
 * Synthesizes dynamic timestamps for plain unsynced lyrics.
 */
export function synthesizeTimestamps(plainText, durationMs = 180000) {
  if (!plainText) return [];
  const rawLines = plainText.split(/\r?\n/).map((l) => l.trim()).filter(Boolean);
  if (rawLines.length === 0) return [];

  const effectiveDuration = durationMs || 180000;
  const introMs = Math.min(10000, effectiveDuration * 0.08);
  const outroMs = Math.min(15000, effectiveDuration * 0.1);
  const singingTime = Math.max(10000, effectiveDuration - introMs - outroMs);
  const step = singingTime / rawLines.length;

  return rawLines.map((text, idx) => ({
    timeMs: Math.round(introMs + idx * step),
    text: decodeHtml(text),
  }));
}

export const LyricsService = {
  cache: new Map(),
  userOffsets: new Map(),

  getOffset(artist, title) {
    const key = `${artist}::${title}`.toLowerCase();
    return this.userOffsets.get(key) || 0;
  },

  setOffset(artist, title, offsetMs) {
    const key = `${artist}::${title}`.toLowerCase();
    this.userOffsets.set(key, offsetMs);
  },

  async fetchLyrics(artist, title, durationMs = null) {
    if (!title) return null;
    const cleanT = title.replace(/\s*[([].*?[)\]]/g, '').trim();
    const cleanA = (artist || '').replace(/\s*[([].*?[)\]]/g, '').trim();
    const cacheKey = `${cleanA}::${cleanT}`.toLowerCase();

    if (this.cache.has(cacheKey)) {
      return this.cache.get(cacheKey);
    }

    const offset = this.getOffset(cleanA, cleanT);

    // 1. Race LRCLib queries
    try {
      const q = encodeURIComponent(`${cleanT} ${cleanA}`.trim());
      const res = await fetch(`${LRCLIB_BASE}/search?q=${q}`);
      if (res.ok) {
        const list = await res.json();
        if (Array.isArray(list) && list.length > 0) {
          // Look for synced lyrics first
          const syncedMatch = list.find((item) => item.syncedLyrics && item.syncedLyrics.trim().length > 0);
          if (syncedMatch) {
            const lines = parseLrc(syncedMatch.syncedLyrics, offset);
            const result = {
              isSynced: true,
              rawLrc: syncedMatch.syncedLyrics,
              lines,
              source: 'lrclib',
            };
            this.cache.set(cacheKey, result);
            return result;
          }

          // Plain lyrics fallback
          const plainMatch = list.find((item) => item.plainLyrics && item.plainLyrics.trim().length > 0);
          if (plainMatch) {
            const lines = synthesizeTimestamps(plainMatch.plainLyrics, durationMs);
            const result = {
              isSynced: false,
              rawLrc: plainMatch.plainLyrics,
              lines,
              source: 'lrclib',
            };
            this.cache.set(cacheKey, result);
            return result;
          }
        }
      }
    } catch (e) {}

    // 2. JioSaavn official lyrics fallback
    try {
      const sUrl = `https://www.jiosaavn.com/api.php?__call=search.getResults&q=${encodeURIComponent(cleanT)}&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=5&p=1`;
      const sRes = await fetch(sUrl);
      if (sRes.ok) {
        const data = await sRes.json();
        const songs = data.results || (data.data && data.data.results) || [];
        const songWithLyrics = songs.find((s) => s.has_lyrics === 'true' || s.more_info?.has_lyrics === 'true');
        if (songWithLyrics) {
          const lId = songWithLyrics.id;
          const lUrl = `https://www.jiosaavn.com/api.php?__call=lyrics.getLyrics&lyrics_id=${lId}&ctx=web6dot0&api_version=4&_format=json`;
          const lRes = await fetch(lUrl);
          if (lRes.ok) {
            const lData = await lRes.json();
            const rawLyrics = lData.lyrics;
            if (rawLyrics) {
              const cleaned = rawLyrics.replace(/<br\s*[\/]?>/gi, '\n');
              const lines = synthesizeTimestamps(cleaned, durationMs);
              const result = {
                isSynced: false,
                rawLrc: cleaned,
                lines,
                source: 'saavn',
              };
              this.cache.set(cacheKey, result);
              return result;
            }
          }
        }
      }
    } catch (e) {}

    return null;
  },
};
