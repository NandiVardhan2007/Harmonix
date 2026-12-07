import express from 'express';

export const shareRouter = express.Router();

function escapeHtml(str) {
  if (!str) return '';
  return String(str)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

const DEFAULT_COVER = 'https://raw.githubusercontent.com/NandiVardhan2007/Harmonix/main/android-native/app/src/main/res/mipmap-xxxhdpi/ic_launcher.png';
const GITHUB_RELEASE = 'https://github.com/NandiVardhan2007/Harmonix/releases';

// High-performance in-memory LRU metadata cache (1-hour TTL, max 1000 items)
const metadataCache = new Map();
const MAX_METADATA_CACHE = 1000;
const METADATA_TTL_MS = 60 * 60 * 1000; // 1 hour

function getCachedTrackMetadata(id) {
  const entry = metadataCache.get(id);
  if (!entry) return null;
  if (Date.now() > entry.expiresAt) {
    metadataCache.delete(id);
    return null;
  }
  // LRU refresh
  metadataCache.delete(id);
  metadataCache.set(id, entry);
  return entry.data;
}

function setCachedTrackMetadata(id, data) {
  if (metadataCache.size >= MAX_METADATA_CACHE) {
    const oldestKey = metadataCache.keys().next().value;
    if (oldestKey) metadataCache.delete(oldestKey);
  }
  metadataCache.set(id, { data, expiresAt: Date.now() + METADATA_TTL_MS });
}

function renderLandingPage({ title, subtitle, coverUrl, deepLink, type = 'Song' }) {
  const safeTitle = escapeHtml(title);
  const safeSubtitle = escapeHtml(subtitle);
  const safeCover = escapeHtml(coverUrl || DEFAULT_COVER);
  const safeDeepLink = escapeHtml(deepLink);

  return `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
  <title>${safeTitle} · Harmonix</title>
  
  <!-- OpenGraph Metadata for WhatsApp, Discord, Telegram, Twitter, Facebook -->
  <meta property="og:type" content="music.song" />
  <meta property="og:site_name" content="Harmonix Music" />
  <meta property="og:title" content="${safeTitle} - ${safeSubtitle}" />
  <meta property="og:description" content="Listen to ${safeTitle} on Harmonix — Studio Quality Audio, Ad-free." />
  <meta property="og:image" content="${safeCover}" />
  <meta property="og:image:width" content="500" />
  <meta property="og:image:height" content="500" />
  
  <meta name="twitter:card" content="summary_large_image" />
  <meta name="twitter:title" content="${safeTitle} - ${safeSubtitle}" />
  <meta name="twitter:description" content="Listen on Harmonix — Studio Quality Audio." />
  <meta name="twitter:image" content="${safeCover}" />
  <meta name="theme-color" content="#FF0033" />

  <style>
    :root {
      --accent: #FF0033;
      --bg: #070707;
      --surface: #141414;
      --surface-elevated: #222222;
      --text-main: #FFFFFF;
      --text-sub: #A0A0A0;
    }
    * {
      box-sizing: border-box;
      margin: 0;
      padding: 0;
    }
    body {
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Helvetica, Arial, sans-serif;
      background: var(--bg);
      color: var(--text-main);
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      min-height: 100vh;
      overflow-x: hidden;
      position: relative;
    }
    .background-blur {
      position: absolute;
      top: 0;
      left: 0;
      right: 0;
      bottom: 0;
      background-image: url('${safeCover}');
      background-size: cover;
      background-position: center;
      filter: blur(60px) brightness(0.22);
      transform: scale(1.15);
      z-index: 0;
    }
    .container {
      position: relative;
      z-index: 1;
      width: 100%;
      max-width: 440px;
      padding: 32px 24px;
      display: flex;
      flex-direction: column;
      align-items: center;
      text-align: center;
    }
    .brand {
      display: flex;
      align-items: center;
      gap: 8px;
      margin-bottom: 28px;
      font-size: 13px;
      font-weight: 700;
      letter-spacing: 2px;
      text-transform: uppercase;
      color: var(--accent);
    }
    .brand-dot {
      width: 8px;
      height: 8px;
      background: var(--accent);
      border-radius: 50%;
      box-shadow: 0 0 12px var(--accent);
    }
    .artwork-wrapper {
      position: relative;
      width: 260px;
      height: 260px;
      margin-bottom: 28px;
      border-radius: 20px;
      overflow: hidden;
      box-shadow: 0 20px 40px rgba(0,0,0,0.7), 0 0 40px rgba(255, 0, 51, 0.2);
    }
    .artwork-img {
      width: 100%;
      height: 100%;
      object-fit: cover;
      display: block;
    }
    .badge {
      display: inline-block;
      padding: 4px 12px;
      background: rgba(255,255,255,0.08);
      border: 1px solid rgba(255,255,255,0.12);
      border-radius: 100px;
      font-size: 11px;
      font-weight: 600;
      letter-spacing: 1px;
      text-transform: uppercase;
      color: var(--accent);
      margin-bottom: 12px;
    }
    .title {
      font-size: 24px;
      font-weight: 700;
      line-height: 1.25;
      margin-bottom: 6px;
      color: var(--text-main);
      display: -webkit-box;
      -webkit-line-clamp: 2;
      -webkit-box-orient: vertical;
      overflow: hidden;
    }
    .subtitle {
      font-size: 16px;
      font-weight: 500;
      color: var(--text-sub);
      margin-bottom: 32px;
    }
    .actions {
      display: flex;
      flex-direction: column;
      gap: 12px;
      width: 100%;
    }
    .btn {
      display: flex;
      align-items: center;
      justify-content: center;
      gap: 10px;
      width: 100%;
      padding: 16px 24px;
      border-radius: 100px;
      font-size: 16px;
      font-weight: 700;
      text-decoration: none;
      transition: all 0.2s ease;
      cursor: pointer;
      border: none;
    }
    .btn-primary {
      background: var(--accent);
      color: #FFFFFF;
      box-shadow: 0 6px 20px rgba(255, 0, 51, 0.4);
    }
    .btn-primary:active {
      transform: scale(0.97);
    }
    .btn-secondary {
      background: rgba(255,255,255,0.08);
      color: var(--text-main);
      border: 1px solid rgba(255,255,255,0.15);
    }
    .btn-secondary:active {
      transform: scale(0.97);
    }
    .footer-note {
      margin-top: 36px;
      font-size: 12px;
      color: rgba(255,255,255,0.35);
      letter-spacing: 0.5px;
    }
  </style>
</head>
<body>
  <div class="background-blur"></div>
  <div class="container">
    <div class="brand">
      <span class="brand-dot"></span>
      HARMONIX
    </div>

    <div class="artwork-wrapper">
      <img src="${safeCover}" alt="${safeTitle}" class="artwork-img" onerror="this.src='${DEFAULT_COVER}'" />
    </div>

    <div class="badge">${escapeHtml(type)}</div>
    <h1 class="title">${safeTitle}</h1>
    <p class="subtitle">${safeSubtitle}</p>

    <div class="actions">
      <a href="${safeDeepLink}" class="btn btn-primary" id="openAppBtn">
        <svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor">
          <path d="M8 5v14l11-7z"/>
        </svg>
        Play in Harmonix App
      </a>
      <a href="${GITHUB_RELEASE}" class="btn btn-secondary">
        <svg width="18" height="18" viewBox="0 0 24 24" fill="currentColor">
          <path d="M19.35 10.04C18.67 6.59 15.64 4 12 4 9.11 4 6.6 5.64 5.35 8.04 2.34 8.36 0 10.91 0 14c0 3.31 2.69 6 6 6h13c2.76 0 5-2.24 5-5 0-2.64-2.05-4.78-4.65-4.96zM17 13l-5 5-5-5h3V9h4v4h3z"/>
        </svg>
        Download Harmonix APK
      </a>
    </div>

    <div class="footer-note">
      Ultra HD 320kbps Audio · Pure Ad-free Experience
    </div>
  </div>

  <script>
    // Automatically attempt deep link open if user navigated to this link on a mobile device
    (function() {
      var isMobile = /Android|iPhone|iPad|iPod/i.test(navigator.userAgent);
      if (isMobile) {
        var deepLink = "${safeDeepLink}";
        // Small delay so page renders visually first
        setTimeout(function() {
          window.location.href = deepLink;
        }, 350);
      }
    })();
  </script>
</body>
</html>`;
}

// ---- /share/track -----------------------------------------------------------
shareRouter.get('/track', (req, res) => {
  const { id = '', title = 'Unknown Track', artist = 'Unknown Artist', album = '', source = 'Saavn', img = '' } = req.query;

  if (req.headers.accept?.includes('application/json') || req.query.format === 'json') {
    return res.json({ id, title, artist, album, source, img });
  }

  const queryParams = new URLSearchParams({
    id: String(id),
    title: String(title),
    artist: String(artist),
    album: String(album),
    source: String(source),
    img: String(img),
  });

  const deepLink = `harmonix://track?${queryParams.toString()}`;

  const html = renderLandingPage({
    title,
    subtitle: artist + (album ? ` • ${album}` : ''),
    coverUrl: img,
    deepLink,
    type: 'Song',
  });

  res.setHeader('Content-Type', 'text/html; charset=utf-8');
  res.send(html);
});

// Direct path alias /track/:id
shareRouter.get('/track/:id', async (req, res) => {
  const { id } = req.params;
  let { title = '', artist = '', album = '', source = 'Saavn', img = '' } = req.query;

  // Fast path: Check in-memory metadata cache (<1ms latency)
  const cached = id ? getCachedTrackMetadata(id) : null;
  if (cached) {
    title = title || cached.title;
    artist = artist || cached.artist;
    album = album || cached.album;
    img = img || cached.img;
  } else if ((!title || !img || !artist) && id) {
    try {
      const response = await fetch(
        `https://www.jiosaavn.com/api.php?__call=song.getDetails&pids=${encodeURIComponent(id)}&api_version=4&_format=json&ctx=web6dot0`,
        { signal: AbortSignal.timeout(3000) }
      );
      if (response.ok) {
        const data = await response.json();
        const song = data.songs?.[0] || data[id];
        if (song) {
          title = title || song.title || 'Harmonix Track';
          artist = artist || song.subtitle || song.more_info?.artistMap?.primary_artists?.map(a => a.name).join(', ') || 'Harmonix';
          album = album || song.more_info?.album || '';
          img = img || (song.image ? song.image.replace('150x150', '500x500').replace('50x50', '500x500') : '');
          setCachedTrackMetadata(id, { title, artist, album, img });
        }
      }
    } catch (_e) {
      // Best effort fallback
    }
  }

  title = title || 'Harmonix Track';
  artist = artist || 'Harmonix';

  res.setHeader('Cache-Control', 'public, max-age=3600, s-maxage=86400');

  if (req.headers.accept?.includes('application/json') || req.query.format === 'json') {
    return res.json({ id, title, artist, album, source, img });
  }

  const queryParams = new URLSearchParams({
    id: String(id),
    title: String(title),
    artist: String(artist),
    album: String(album),
    source: String(source),
    img: String(img),
  });

  const deepLink = `harmonix://track?${queryParams.toString()}`;

  const html = renderLandingPage({
    title,
    subtitle: artist + (album ? ` • ${album}` : ''),
    coverUrl: img,
    deepLink,
    type: 'Song',
  });

  res.setHeader('Content-Type', 'text/html; charset=utf-8');
  res.send(html);
});

// ---- /share/playlist --------------------------------------------------------
shareRouter.get('/playlist', (req, res) => {
  const { id = '', title = 'Harmonix Playlist', img = '' } = req.query;

  if (req.headers.accept?.includes('application/json') || req.query.format === 'json') {
    return res.json({ id, title, img });
  }

  const deepLink = `harmonix://playlist?id=${encodeURIComponent(id)}`;

  const html = renderLandingPage({
    title,
    subtitle: 'Playlist on Harmonix',
    coverUrl: img,
    deepLink,
    type: 'Playlist',
  });

  res.setHeader('Content-Type', 'text/html; charset=utf-8');
  res.send(html);
});

shareRouter.get('/playlist/:id', (req, res) => {
  const { id } = req.params;
  const { title = 'Harmonix Playlist', img = '' } = req.query;

  const deepLink = `harmonix://playlist?id=${encodeURIComponent(id)}`;

  const html = renderLandingPage({
    title,
    subtitle: 'Playlist on Harmonix',
    coverUrl: img,
    deepLink,
    type: 'Playlist',
  });

  res.setHeader('Content-Type', 'text/html; charset=utf-8');
  res.send(html);
});

// ---- /share/album -----------------------------------------------------------
shareRouter.get('/album', (req, res) => {
  const { id = '', title = 'Album', artist = 'Soundtrack', img = '' } = req.query;

  const deepLink = `harmonix://album?id=${encodeURIComponent(id)}&title=${encodeURIComponent(title)}`;

  const html = renderLandingPage({
    title,
    subtitle: artist,
    coverUrl: img,
    deepLink,
    type: 'Album',
  });

  res.setHeader('Content-Type', 'text/html; charset=utf-8');
  res.send(html);
});

shareRouter.get('/album/:id', (req, res) => {
  const { id } = req.params;
  const { title = 'Album', artist = 'Soundtrack', img = '' } = req.query;

  const deepLink = `harmonix://album?id=${encodeURIComponent(id)}&title=${encodeURIComponent(title)}`;

  const html = renderLandingPage({
    title,
    subtitle: artist,
    coverUrl: img,
    deepLink,
    type: 'Album',
  });

  res.setHeader('Content-Type', 'text/html; charset=utf-8');
  res.send(html);
});

// ---- /share/artist ----------------------------------------------------------
shareRouter.get('/artist', (req, res) => {
  const { name = 'Artist', img = '' } = req.query;

  const deepLink = `harmonix://artist?name=${encodeURIComponent(name)}`;

  const html = renderLandingPage({
    title: name,
    subtitle: 'Artist on Harmonix',
    coverUrl: img,
    deepLink,
    type: 'Artist',
  });

  res.setHeader('Content-Type', 'text/html; charset=utf-8');
  res.send(html);
});

shareRouter.get('/artist/:name', (req, res) => {
  const { name } = req.params;
  const { img = '' } = req.query;

  const deepLink = `harmonix://artist?name=${encodeURIComponent(name)}`;

  const html = renderLandingPage({
    title: name,
    subtitle: 'Artist on Harmonix',
    coverUrl: img,
    deepLink,
    type: 'Artist',
  });

  res.setHeader('Content-Type', 'text/html; charset=utf-8');
  res.send(html);
});
