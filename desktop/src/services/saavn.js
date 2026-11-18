import { DES, Utf8, Base64, ECB, NoPadding } from 'crypto-es';

// DES Secret Key
const DES_KEY_STRING = '38346591';
const CONTROL_CHARS = /[\x00-\x1F\x7F]/g;

// Decodes HTML entities like &quot;, &#039;, &amp;
export function decodeHtml(html) {
  if (!html) return '';
  const txt = document.createElement('textarea');
  txt.innerHTML = html;
  return txt.value;
}

// High-performance in-memory cache for decrypted streaming URLs
const decryptedUrlCache = new Map();

/**
 * Native C++ & Rust Accelerated DES-ECB decryptor for JioSaavn encrypted_media_url -> CDN URL.
 * Falls back seamlessly to in-memory JS DES engine when outside desktop runtime.
 */
export async function decryptSaavnUrlAsync(encryptedMediaUrl, bitrate = '320') {
  if (!encryptedMediaUrl || typeof encryptedMediaUrl !== 'string') return null;
  const cleanEnc = encryptedMediaUrl.trim();
  if (!cleanEnc || cleanEnc.startsWith('http')) return cleanEnc;

  if (decryptedUrlCache.has(cleanEnc)) {
    return rewriteBitrate(decryptedUrlCache.get(cleanEnc), bitrate);
  }

  // High-performance native Rust & C++ acceleration path (<0.1ms)
  if (typeof window !== 'undefined' && window.harmonixDesktop?.decryptSaavnUrl) {
    try {
      const nativeUrl = await window.harmonixDesktop.decryptSaavnUrl(cleanEnc, bitrate);
      if (nativeUrl) {
        decryptedUrlCache.set(cleanEnc, nativeUrl);
        return nativeUrl;
      }
    } catch {
      // Fallback to JS engine
    }
  }

  const jsDec = decryptSaavnUrl(cleanEnc, bitrate);
  if (jsDec) decryptedUrlCache.set(cleanEnc, jsDec);
  return jsDec;
}

/**
 * On-device DES-ECB decryptor for JioSaavn encrypted_media_url -> CDN URL.
 * Byte-for-byte matches SaavnDes.kt and SaavnDes in Dart.
 */
export function decryptSaavnUrl(encryptedMediaUrl, bitrate = '320') {
  if (!encryptedMediaUrl || typeof encryptedMediaUrl !== 'string') return null;
  const cleanEnc = encryptedMediaUrl.trim();
  if (!cleanEnc || cleanEnc.startsWith('http')) return cleanEnc;

  if (decryptedUrlCache.has(cleanEnc)) {
    return rewriteBitrate(decryptedUrlCache.get(cleanEnc), bitrate);
  }

  try {
    const key = Utf8.parse(DES_KEY_STRING);
    const decrypted = DES.decrypt(
      { ciphertext: Base64.parse(cleanEnc) },
      key,
      {
        mode: ECB,
        padding: NoPadding,
      }
    );

    let plain = decrypted.toString(Utf8);
    plain = plain.replace(CONTROL_CHARS, '').trim();

    if (!plain.startsWith('http')) return null;

    return rewriteBitrate(plain, bitrate);
  } catch (err) {
    return null;
  }
}

/**
 * Instant 0ms bitrate rewriting for JioSaavn CDN audio URLs.
 */
export function rewriteBitrate(url, bitrate = '320') {
  if (!url) return url;
  if (bitrate === '320') {
    return url
      .replace('_96.mp4', '_320.mp4')
      .replace('_160.mp4', '_320.mp4')
      .replace('_96.m4a', '_320.m4a')
      .replace('_160.m4a', '_320.m4a');
  } else if (bitrate === '160') {
    return url
      .replace('_320.mp4', '_160.mp4')
      .replace('_96.mp4', '_160.mp4')
      .replace('_320.m4a', '_160.m4a')
      .replace('_96.m4a', '_160.m4a');
  } else if (bitrate === '96') {
    return url
      .replace('_320.mp4', '_96.mp4')
      .replace('_160.mp4', '_96.mp4')
      .replace('_320.m4a', '_96.m4a')
      .replace('_160.m4a', '_96.m4a');
  }
  return url;
}

const SAAVN_BASE = 'https://www.jiosaavn.com/api.php';
const SHARED_PARAMS = '_format=json&_marker=0&api_version=4&ctx=web6dot0';

async function fetchJson(url) {
  try {
    const res = await fetch(url, {
      headers: {
        'Accept': 'application/json, text/plain, */*',
      },
    });
    if (!res.ok) {
      console.warn(`Saavn HTTP ${res.status} for ${url}`);
      return {};
    }
    const text = await res.text();
    if (!text || !text.trim()) return {};
    try {
      return JSON.parse(text);
    } catch {
      return {};
    }
  } catch (err) {
    console.warn('Saavn fetch failed:', err?.message || err);
    return {};
  }
}

/**
 * Formats JioSaavn track object to Harmonix standard Track schema.
 */
export function formatSaavnTrack(r) {
  const moreInfo = r.more_info || {};
  const rawTitle = r.title || r.name || 'Unknown Title';
  const img = (r.image || moreInfo.square_image || '')
    .replace('150x150', '500x500')
    .replace('50x50', '500x500')
    .replace(/^http:\/\//i, 'https://');

  const encUrl = moreInfo.encrypted_media_url || '';
  const resolvedDirectUrl = encUrl ? decryptSaavnUrl(encUrl, '320') : null;

  const isEpisode = r.type === 'episode';
  const showTitle = moreInfo.show_title;
  let artistStr = isEpisode && showTitle ? showTitle : 'Unknown Artist';

  if (r.subtitle) {
    artistStr = r.subtitle;
  } else if (!isEpisode && moreInfo.artistMap && moreInfo.artistMap.primary_artists) {
    const primary = moreInfo.artistMap.primary_artists
      .map((a) => a.name)
      .filter(Boolean)
      .join(', ');
    if (primary) artistStr = primary;
  }

  const durRaw = moreInfo.duration || r.duration;
  const durMs = durRaw ? Math.round(Number(durRaw) * 1000) : null;
  const rawYear = r.year || moreInfo.release_date;

  return {
    id: String(r.id || rawTitle),
    title: decodeHtml(String(rawTitle)),
    artist: decodeHtml(String(artistStr)),
    album: isEpisode ? 'Podcast' : decodeHtml(String(moreInfo.album || '')),
    imageUrl: img || null,
    streamUrl: resolvedDirectUrl || encUrl || null,
    source: 'saavn',
    durationMs: durMs,
    year: rawYear ? String(rawYear) : null,
    singers: moreInfo.singers ? decodeHtml(String(moreInfo.singers)) : null,
    composers: moreInfo.music ? decodeHtml(String(moreInfo.music)) : null,
    lyricists: moreInfo.lyrics ? decodeHtml(String(moreInfo.lyrics)) : null,
    label: moreInfo.label ? decodeHtml(String(moreInfo.label)) : null,
    copyright: moreInfo.copyright_text ? decodeHtml(String(moreInfo.copyright_text)) : null,
  };
}

export const SaavnService = {
  /**
   * Search songs with instant fallback.
   */
  async search(query, limit = 20) {
    if (!query || !query.trim()) return [];
    try {
      const url = `${SAAVN_BASE}?__call=search.getResults&q=${encodeURIComponent(query)}&${SHARED_PARAMS}&n=${limit}&p=1`;
      const data = await fetchJson(url);
      const results = data.results || (data.data && data.data.results) || data.data || [];
      return results.map(formatSaavnTrack);
    } catch (err) {
      console.warn('Saavn search failed:', err);
      return [];
    }
  },

  /**
   * Live autocomplete suggestions from JioSaavn.
   */
  async suggest(query, limit = 8) {
    if (!query || query.trim().length < 2) return [];
    try {
      const url = `${SAAVN_BASE}?__call=autocomplete.get&_format=json&_marker=0&cc=in&includeMetaTags=1&query=${encodeURIComponent(query.trim())}`;
      const data = await fetchJson(url);
      const out = new Set();
      for (const sec of ['songs', 'albums', 'artists', 'topquery']) {
        if (data[sec] && Array.isArray(data[sec].data)) {
          for (const item of data[sec].data) {
            if (item.title && item.title.trim()) {
              out.add(decodeHtml(item.title.trim()));
              if (out.size >= limit) break;
            }
          }
        }
        if (out.size >= limit) break;
      }
      return Array.from(out).slice(0, limit);
    } catch (err) {
      return [];
    }
  },

  /**
   * Trending charts from JioSaavn (Telugu Chart, India Chart, and current year hits).
   */
  async trending(limit = 25, forceRefresh = false) {
    try {
      const currentYear = new Date().getFullYear();
      const trendingQueries = [
        `telugu latest superhit songs ${currentYear}`,
        `top hits india ${currentYear}`,
        `trending telugu tracks ${currentYear}`,
        `viral songs south ${currentYear}`,
      ];
      const selectedQuery = forceRefresh
        ? trendingQueries[Math.floor(Math.random() * trendingQueries.length)]
        : trendingQueries[0];

      const cb = forceRefresh ? `&_cb=${Date.now()}` : '';

      // Fetch charts in parallel
      const [teluguChart, indiaChart, dynamicSearch] = await Promise.allSettled([
        this.getPlaylistDetails('1134643225', forceRefresh), // Official Telugu Top 50
        this.getPlaylistDetails('1134548194', forceRefresh), // India Superhits
        this.search(selectedQuery, 25),
      ]);

      const tc = teluguChart.status === 'fulfilled' && teluguChart.value ? teluguChart.value.tracks : [];
      const ic = indiaChart.status === 'fulfilled' && indiaChart.value ? indiaChart.value.tracks : [];
      const ds = dynamicSearch.status === 'fulfilled' ? dynamicSearch.value : [];

      const merged = [];
      const seen = new Set();
      const sources = [tc, ds, ic];
      const maxLen = Math.max(...sources.map((s) => s.length), 0);

      // On forceRefresh, rotate the base list by a dynamic random offset so the home screen visibly rotates
      const offset = forceRefresh ? Math.floor(Math.random() * 15) + 1 : 0;

      for (let i = 0; i < maxLen; i++) {
        for (const src of sources) {
          if (src.length > 0) {
            const idx = (i + offset) % src.length;
            const t = src[idx];
            if (t) {
              const key = `${t.title.toLowerCase()}|${t.artist.toLowerCase()}`;
              if (!seen.has(key)) {
                seen.add(key);
                merged.push(t);
              }
            }
          }
        }
      }

      if (merged.length > 0) return merged.slice(0, limit);
    } catch (err) {
      console.warn('Trending fetch error:', err);
    }
    return this.search(`telugu superhit songs ${new Date().getFullYear()}`, limit);
  },

  /**
   * Fresh hits & new releases from JioSaavn.
   */
  async newReleases(limit = 20, forceRefresh = false) {
    try {
      const currentYear = new Date().getFullYear();
      const releaseQueries = [
        `latest telugu songs ${currentYear}`,
        `brand new hits ${currentYear}`,
        `new south music ${currentYear}`,
        `chartbusters ${currentYear}`,
      ];
      const selectedQuery = forceRefresh
        ? releaseQueries[Math.floor(Math.random() * releaseQueries.length)]
        : releaseQueries[0];

      const [chartbusters, dynamicSearch] = await Promise.allSettled([
        this.getPlaylistDetails('1302089242', forceRefresh), // Official Chartbusters Telugu
        this.search(selectedQuery, 25),
      ]);

      const cb = chartbusters.status === 'fulfilled' && chartbusters.value ? chartbusters.value.tracks : [];
      const ds = dynamicSearch.status === 'fulfilled' ? dynamicSearch.value : [];

      const merged = [];
      const seen = new Set();
      const offset = forceRefresh ? Math.floor(Math.random() * 12) + 1 : 0;
      const combined = [...cb, ...ds];

      for (let i = 0; i < combined.length; i++) {
        const idx = (i + offset) % combined.length;
        const t = combined[idx];
        if (t) {
          const key = `${t.title.toLowerCase()}|${t.artist.toLowerCase()}`;
          if (!seen.has(key)) {
            seen.add(key);
            merged.push(t);
          }
        }
      }

      if (merged.length > 0) return merged.slice(0, limit);
    } catch (err) {
      console.warn('New releases fetch error:', err);
    }
    return this.search(`latest songs ${new Date().getFullYear()}`, limit);
  },

  /**
   * Curated & featured playlists for Home screen.
   */
  async featuredPlaylists(limit = 15, forceRefresh = false) {
    try {
      const cb = forceRefresh ? `&_cb=${Date.now()}` : '';
      const [pRes, cRes] = await Promise.allSettled([
        fetchJson(`${SAAVN_BASE}?__call=content.getFeaturedPlaylists&fetch_from_serialized_files=true&languages=telugu,tamil,hindi,english&p=1&n=25&${SHARED_PARAMS}${cb}`),
        fetchJson(`${SAAVN_BASE}?__call=content.getCharts&${SHARED_PARAMS}${cb}`),
      ]);

      let out = [];
      const seen = new Set();

      if (cRes.status === 'fulfilled' && Array.isArray(cRes.value)) {
        for (const obj of cRes.value) {
          if (obj.id && obj.title && !seen.has(obj.id)) {
            seen.add(obj.id);
            out.push({
              id: obj.id,
              title: decodeHtml(obj.title),
              subtitle: `Official Chart • ${obj.count || 50} songs`,
              imageUrl: (obj.image || '').replace('150x150', '500x500'),
              songCount: parseInt(obj.count || 50, 10),
              source: 'saavn',
            });
          }
        }
      }

      if (pRes.status === 'fulfilled' && pRes.value) {
        const list = pRes.value.results || (pRes.value.data && pRes.value.data.results) || [];
        for (const obj of list) {
          if (obj.id && obj.title && !seen.has(obj.id)) {
            seen.add(obj.id);
            const more = obj.more_info || {};
            const count = parseInt(more.song_count || 30, 10);
            out.push({
              id: obj.id,
              title: decodeHtml(obj.title),
              subtitle: obj.subtitle ? decodeHtml(obj.subtitle) : `${count} songs`,
              imageUrl: (obj.image || more.square_image || '').replace('150x150', '500x500'),
              songCount: count,
              language: more.language,
              source: 'saavn',
            });
          }
        }
      }

      if (forceRefresh && out.length > 0) {
        const offset = Math.floor(Math.random() * Math.min(out.length, 8)) + 1;
        out = [...out.slice(offset), ...out.slice(0, offset)];
      }

      return out.slice(0, limit);
    } catch (err) {
      return [];
    }
  },

  /**
   * Online playlist details and tracklist.
   */
  async getPlaylistDetails(playlistId, forceRefresh = false) {
    if (!playlistId) return null;
    try {
      const cb = forceRefresh ? `&_cb=${Date.now()}` : '';
      const url = `${SAAVN_BASE}?__call=playlist.getDetails&listid=${encodeURIComponent(playlistId)}&${SHARED_PARAMS}${cb}`;
      const data = await fetchJson(url);
      const songsRaw = data.list || data.songs || [];
      const tracks = songsRaw.map(formatSaavnTrack);

      return {
        id: data.id || playlistId,
        title: decodeHtml(data.title || data.name || 'Playlist'),
        subtitle: `${tracks.length} songs` + (data.more_info?.fan_count ? ` • ${data.more_info.fan_count} followers` : ''),
        description: data.more_info?.firstname ? `Created by ${data.more_info.firstname}` : 'Curated Playlist',
        imageUrl: (data.image || '').replace('150x150', '500x500') || (tracks[0]?.imageUrl || null),
        tracks,
        source: 'saavn',
      };
    } catch (err) {
      return null;
    }
  },

  /**
   * Search albums with consolidated movie soundtracks logic.
   */
  async searchAlbums(query, limit = 15) {
    if (!query || !query.trim()) return [];
    try {
      const url = `${SAAVN_BASE}?__call=search.getAlbumResults&q=${encodeURIComponent(query)}&${SHARED_PARAMS}&n=25&p=1`;
      const data = await fetchJson(url);
      const results = data.results || (data.data && data.data.results) || [];
      return results.slice(0, limit).map((a) => {
        const more = a.more_info || {};
        return {
          id: a.id,
          title: decodeHtml(a.title || a.name || 'Album'),
          subtitle: `${more.music || a.subtitle || 'Soundtrack'} • ${more.song_count || ''} songs`,
          imageUrl: (a.image || '').replace('150x150', '500x500'),
          year: a.year,
          language: a.language,
          songCount: parseInt(more.song_count || 0, 10),
          musicDirector: more.music || a.subtitle,
        };
      });
    } catch (err) {
      return [];
    }
  },

  /**
   * Fetch full album details and songs by album ID.
   */
  async getAlbumDetails(albumId) {
    if (!albumId) return null;
    try {
      const url = `${SAAVN_BASE}?__call=content.getAlbumDetails&albumid=${encodeURIComponent(albumId)}&${SHARED_PARAMS}`;
      const data = await fetchJson(url);
      const songsRaw = data.list || data.songs || [];
      const tracks = songsRaw.map(formatSaavnTrack);

      return {
        id: data.id || albumId,
        title: decodeHtml(data.title || data.name || 'Album'),
        subtitle: `${data.more_info?.music || data.subtitle || 'Soundtrack'} • Full Movie Album`,
        imageUrl: (data.image || '').replace('150x150', '500x500'),
        year: data.year,
        language: data.language,
        songCount: tracks.length,
        musicDirector: data.more_info?.music || data.subtitle,
        tracks,
      };
    } catch (err) {
      return null;
    }
  },

  /**
   * Top podcasts & talk shows from JioSaavn.
   */
  async featuredPodcasts(limit = 15, forceRefresh = false) {
    try {
      const cb = forceRefresh ? `&_cb=${Date.now()}` : '';
      const url = `${SAAVN_BASE}?__call=content.getTopShows&languages=telugu,hindi,english&${SHARED_PARAMS}&n=25${cb}`;
      const data = await fetchJson(url);
      const items = data.results || (data.data && data.data.results) || data.data || [];
      let mapped = items.map((s) => {
        const more = s.more_info || {};
        const season = parseInt(more.season_number || 1, 10);
        return {
          id: s.id,
          title: decodeHtml(s.title || 'Podcast'),
          publisher: s.secondary_subtitle || s.subtitle || 'JioSaavn Original',
          description: `Season ${season}`,
          imageUrl: (more.square_image || s.image || '').replace('150x150', '500x500'),
          seasonNumber: season,
          source: 'saavn',
        };
      });

      if (forceRefresh && mapped.length > 0) {
        const offset = Math.floor(Math.random() * Math.min(mapped.length, 6)) + 1;
        mapped = [...mapped.slice(offset), ...mapped.slice(0, offset)];
      }

      return mapped.slice(0, limit);
    } catch (err) {
      return [];
    }
  },

  /**
   * Search podcasts via autocomplete.
   */
  async searchPodcasts(query, limit = 10) {
    if (!query) return [];
    try {
      const url = `${SAAVN_BASE}?__call=autocomplete.get&query=${encodeURIComponent(query)}&${SHARED_PARAMS}`;
      const data = await fetchJson(url);
      const shows = (data.shows && data.shows.data) || [];
      return shows.slice(0, limit).map((s) => ({
        id: s.id,
        title: decodeHtml(s.title || 'Podcast'),
        publisher: s.description || 'Podcast',
        description: `Season ${s.more_info?.season_number || 1}`,
        imageUrl: (s.image || '').replace('150x150', '500x500'),
        seasonNumber: parseInt(s.more_info?.season_number || 1, 10),
        source: 'saavn',
      }));
    } catch (err) {
      return [];
    }
  },

  /**
   * Fetch podcast episodes for a given show.
   */
  async getPodcastEpisodes(showId, showTitle = null) {
    if (!showId) return [];
    try {
      const url = `${SAAVN_BASE}?__call=show.getAllEpisodes&show_id=${encodeURIComponent(showId)}&${SHARED_PARAMS}`;
      const epArray = await fetchJson(url);
      if (Array.isArray(epArray)) {
        return epArray.map((r) => {
          const t = formatSaavnTrack(r);
          return {
            ...t,
            album: 'Podcast',
            artist: t.artist || showTitle || 'Podcast Host',
          };
        });
      }
    } catch (err) {
      console.warn('Podcast episodes error:', err);
    }
    return [];
  },

  /**
   * Resolves a track's high-bitrate playable CDN stream URL.
   */
  async resolve(track, dataSaver = false) {
    const targetBitrate = dataSaver ? '96' : '320';
    if (track.streamUrl && track.streamUrl.startsWith('http') && !track.streamUrl.includes('jiotunepreview')) {
      return {
        ...track,
        streamUrl: rewriteBitrate(track.streamUrl, targetBitrate),
      };
    }

    if (track.streamUrl && !track.streamUrl.startsWith('http')) {
      const decrypted = decryptSaavnUrl(track.streamUrl, targetBitrate);
      if (decrypted) {
        return { ...track, streamUrl: decrypted };
      }
    }

    // Try song details if needed
    if (track.id && !track.id.startsWith('yt_') && !track.id.startsWith('local_')) {
      try {
        const url = `${SAAVN_BASE}?__call=song.getDetails&pids=${encodeURIComponent(track.id)}&${SHARED_PARAMS}`;
        const data = await fetchJson(url);
        const songObj = (data.songs && data.songs[0]) || data[track.id];
        if (songObj) {
          const formatted = formatSaavnTrack(songObj);
          if (formatted.streamUrl) {
            return {
              ...track,
              streamUrl: rewriteBitrate(formatted.streamUrl, targetBitrate),
              imageUrl: track.imageUrl || formatted.imageUrl,
              album: track.album || formatted.album,
              durationMs: track.durationMs || formatted.durationMs,
            };
          }
        }
      } catch (e) {}
    }

    return track;
  },
};
