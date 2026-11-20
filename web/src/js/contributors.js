// Harmonix Community Contributors
// Fetches, caches, and renders GitHub contributors for Android & Desktop projects
(() => {
  const projects = {
    android: { repo: 'Harmonix', developers: ['NandiVardhan2007'] },
    desktop: { repo: 'Harmonix', developers: ['NandiVardhan2007'] }
  };
  const CACHE_DURATION_MS = 6 * 60 * 60 * 1000;
  const PAGE_SIZE = 100;
  const MAX_PAGES = 3;
  const contributorBlocks = Array.from(document.querySelectorAll('[data-contributors]'));

  function filterContributors(contributors, excludedDevs) {
    if (!Array.isArray(contributors)) return [];
    const excludedSet = new Set(excludedDevs.map(d => d.toLowerCase()));
    const result = [];

    for (const c of contributors) {
      if (!c || typeof c.login !== 'string' || !/^[a-z0-9][a-z0-9-]{0,38}$/i.test(c.login)) continue;
      const key = c.login.toLowerCase();
      if (excludedSet.has(key) || c.type === 'Bot') continue;
      excludedSet.add(key);

      let avatarUrl = '';
      try {
        const parsed = new URL(c.avatar_url);
        if (parsed.protocol === 'https:' && /^avatars\d*\.githubusercontent\.com$/i.test(parsed.hostname)) {
          parsed.searchParams.set('s', '80');
          avatarUrl = parsed.href;
        }
      } catch {
        // Fallback initials if avatar parsing fails
      }

      result.push({ login: c.login, avatar_url: avatarUrl });
    }
    return result.slice(0, PAGE_SIZE * MAX_PAGES);
  }

  function getCachedContributors(cacheKey, project) {
    try {
      const data = JSON.parse(localStorage.getItem(cacheKey));
      if (!data || !Array.isArray(data.people) || !Number.isFinite(data.savedAt)) return null;
      if (Date.now() - data.savedAt > CACHE_DURATION_MS) return null;
      return {
        savedAt: data.savedAt,
        people: filterContributors(data.people, project.developers)
      };
    } catch {
      return null;
    }
  }

  function setCachedContributors(cacheKey, data) {
    try {
      localStorage.setItem(cacheKey, JSON.stringify(data));
    } catch {
      // Storage restriction fallback
    }
  }

  async function fetchContributorsPage(repo, page) {
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), 8000);
    try {
      const response = await fetch(`https://api.github.com/repos/NandiVardhan2007/${repo}/contributors?per_page=${PAGE_SIZE}&page=${page}`, {
        headers: { Accept: 'application/vnd.github+json' },
        credentials: 'omit',
        referrerPolicy: 'no-referrer',
        signal: controller.signal
      });
      if (response.status === 204 || !response.ok) return [];
      const list = await response.json();
      return Array.isArray(list) ? list : [];
    } catch {
      return [];
    } finally {
      clearTimeout(timeout);
    }
  }

  async function fetchAllContributors(project) {
    const collected = [];
    for (let page = 1; page <= MAX_PAGES; page++) {
      const batch = await fetchContributorsPage(project.repo, page);
      collected.push(...batch);
      if (batch.length < PAGE_SIZE) break;
    }
    return {
      savedAt: Date.now(),
      people: filterContributors(collected, project.developers)
    };
  }

  function renderContributorList(block, people) {
    const listEl = block.querySelector('.contributors-list');
    if (!listEl) return;

    const fragment = document.createDocumentFragment();
    people.forEach(person => {
      const li = document.createElement('li');
      li.className = 'contributor-item';

      const link = document.createElement('a');
      link.className = 'contributor-link';
      link.href = `https://github.com/${encodeURIComponent(person.login)}`;
      link.target = '_blank';
      link.rel = 'noopener noreferrer';
      link.title = person.login;
      link.setAttribute('aria-label', `${person.login} on GitHub`);

      const avatarWrap = document.createElement('span');
      avatarWrap.className = 'contributor-avatar';
      avatarWrap.setAttribute('aria-hidden', 'true');

      const initials = document.createElement('span');
      initials.textContent = person.login.slice(0, 2);
      avatarWrap.appendChild(initials);

      if (person.avatar_url) {
        const img = document.createElement('img');
        img.src = person.avatar_url;
        img.alt = '';
        img.width = 36;
        img.height = 36;
        img.loading = 'lazy';
        img.decoding = 'async';
        img.referrerPolicy = 'no-referrer';
        img.addEventListener('error', () => img.remove(), { once: true });
        avatarWrap.appendChild(img);
      }

      link.appendChild(avatarWrap);
      li.appendChild(link);
      fragment.appendChild(li);
    });

    listEl.replaceChildren(fragment);

    const statusEl = block.querySelector('.contributors-status');
    if (statusEl && people.length > 0) {
      statusEl.textContent = `${people.length} open-source contributors and counting.`;
    }
  }

  async function initContributors(block) {
    const platform = block.dataset.contributors;
    const project = projects[platform];
    if (!project) return;

    const cacheKey = `lastwave-contributors-${platform}`;
    const cached = getCachedContributors(cacheKey, project);

    if (cached && cached.people.length > 0) {
      renderContributorList(block, cached.people);
    } else {
      const live = await fetchAllContributors(project);
      if (live.people.length > 0) {
        setCachedContributors(cacheKey, live);
        renderContributorList(block, live.people);
      }
    }
  }

  contributorBlocks.forEach(initContributors);
})();
