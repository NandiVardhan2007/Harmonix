// Harmonix GitHub Live Statistics
// Fetches repository stars and release downloads with eased counter animations

(() => {
  const section = document.querySelector('#github-stats');
  const statusEl = document.querySelector('#github-stats-status');
  const updatedEl = document.querySelector('#github-stats-updated');
  if (!section || !statusEl) return;

  const formatter = new Intl.NumberFormat(undefined, { maximumFractionDigits: 0 });
  const motionQuery = window.matchMedia?.('(prefers-reduced-motion: reduce)');

  const displays = new Map();
  const statElements = {
    downloads: '#github-downloads',
    'android-downloads': '#github-android-downloads',
    'desktop-downloads': '#github-desktop-downloads',
    'android-stars': '#github-android-stars',
    'desktop-stars': '#github-desktop-stars'
  };

  for (const [key, selector] of Object.entries(statElements)) {
    const el = document.querySelector(selector);
    if (!el) continue;

    const visual = document.createElement('span');
    visual.className = 'github-count-visual';
    visual.setAttribute('aria-hidden', 'true');
    visual.textContent = '—';

    const accessible = document.createElement('span');
    accessible.className = 'github-count-sr';
    accessible.textContent = 'Not available yet';

    el.replaceChildren(visual, accessible);
    displays.set(key, { visual, accessible, value: null, frame: null, animated: false });
  }

  function renderCount(display, targetValue) {
    if (display.frame) cancelAnimationFrame(display.frame);
    display.frame = null;
    display.visual.textContent = targetValue === null ? '—' : formatter.format(targetValue);
  }

  function animateCount(display) {
    if (display.value === null || display.animated) return;
    display.animated = true;

    if (motionQuery?.matches || document.documentElement.dataset.motion === 'paused' || !window.requestAnimationFrame || display.value === 0) {
      renderCount(display, display.value);
      return;
    }

    const target = display.value;
    let startTime = null;
    display.visual.textContent = '0';

    const step = timestamp => {
      if (!startTime) startTime = timestamp;
      const progress = Math.min((timestamp - startTime) / 900, 1);
      const eased = 1 - Math.pow(1 - progress, 3);
      display.visual.textContent = formatter.format(Math.round(target * eased));

      if (progress < 1) {
        display.frame = requestAnimationFrame(step);
      } else {
        renderCount(display, target);
      }
    };
    display.frame = requestAnimationFrame(step);
  }

  function updateDisplay(key, value) {
    const display = displays.get(key);
    if (!display || display.value === value) return;
    display.value = value;
    display.accessible.textContent = value === null ? 'Not available yet' : formatter.format(value);
    renderCount(display, value);
    animateCount(display);
  }

  const CACHE_KEY = 'harmonix-gh-stats';
  const CACHE_TTL = 60 * 60 * 1000;

  function loadCachedStats() {
    try {
      const saved = JSON.parse(localStorage.getItem(CACHE_KEY));
      if (saved && Date.now() - saved.timestamp < CACHE_TTL) {
        return saved.stats;
      }
    } catch {
      // Storage unavailable
    }
    return null;
  }

  function saveCachedStats(stats) {
    try {
      localStorage.setItem(CACHE_KEY, JSON.stringify({ timestamp: Date.now(), stats }));
    } catch {
      // Storage unavailable
    }
  }

  async function fetchRepoData(repoPath) {
    try {
      const resp = await fetch(`https://api.github.com/repos/${repoPath}`);
      if (!resp.ok) return null;
      const json = await resp.json();
      return json.stargazers_count ?? null;
    } catch {
      return null;
    }
  }

  async function fetchReleaseBreakdown(repoPath) {
    try {
      const resp = await fetch(`https://api.github.com/repos/${repoPath}/releases?per_page=100`);
      if (!resp.ok) return null;
      const releases = await resp.json();
      if (!Array.isArray(releases)) return null;

      let total = 0;
      let android = 0;
      let desktop = 0;
      for (const rel of releases) {
        if (!Array.isArray(rel.assets)) continue;
        for (const asset of rel.assets) {
          const count = asset.download_count || 0;
          const name = (asset.name || '').toLowerCase();
          total += count;
          if (name.endsWith('.apk') || name.endsWith('.aab')) {
            android += count;
          } else if (
            name.endsWith('.exe') ||
            name.endsWith('.appimage') ||
            name.endsWith('.deb') ||
            name.endsWith('.dmg') ||
            name.endsWith('.tar.gz')
          ) {
            desktop += count;
          }
        }
      }
      return { total, android, desktop };
    } catch {
      return null;
    }
  }

  async function loadAllStats() {
    const cached = loadCachedStats();
    if (cached) {
      for (const [key, val] of Object.entries(cached)) {
        updateDisplay(key, val);
      }
      return;
    }

    const [mainStars, releasesStats, mainStats] = await Promise.all([
      fetchRepoData('NandiVardhan2007/Harmonix'),
      fetchReleaseBreakdown('NandiVardhan2007/Harmonix-Releases'),
      fetchReleaseBreakdown('NandiVardhan2007/Harmonix')
    ]);

    const releaseSource = releasesStats && releasesStats.total > 0 ? releasesStats : mainStats;
    const stats = {
      downloads: releaseSource ? releaseSource.total : null,
      'android-downloads': releaseSource ? releaseSource.android : null,
      'desktop-downloads': releaseSource ? releaseSource.desktop : null,
      'android-stars': mainStars,
      'desktop-stars': mainStars
    };

    if (releaseSource || mainStars !== null) {
      saveCachedStats(stats);
    }
    for (const [key, val] of Object.entries(stats)) {
      updateDisplay(key, val);
    }

    if (updatedEl || statusEl) {
      const msg = (releaseSource || mainStars !== null)
        ? 'Live numbers from GitHub Releases'
        : 'Stats temporarily unavailable';
      if (updatedEl) updatedEl.textContent = msg;
      else statusEl.textContent = msg;
    }
  }

  const observer = new IntersectionObserver(entries => {
    if (entries.some(e => e.isIntersecting)) {
      observer.disconnect();
      loadAllStats();
    }
  }, { rootMargin: '200px' });

  observer.observe(section);
})();
