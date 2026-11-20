// Harmonix Documentation Page Enhancements
// Table of contents active tracking, code copy buttons, and docs theme toggle

(() => {
  const root = document.documentElement;
  const themeBtn = document.querySelector('#theme-toggle');

  function saveDocsTheme(val) {
    try {
      localStorage.setItem('harmonix-theme', val);
    } catch {
      // Storage unavailable
    }
  }

  function syncThemeUI() {
    const isDark = root.dataset.theme === 'dark';
    root.style.colorScheme = isDark ? 'dark' : 'light';

    const themeColorMeta = document.querySelector('meta[name="theme-color"]');
    if (themeColorMeta) {
      themeColorMeta.setAttribute('content', isDark ? '#0C0C0E' : '#F5F5F0');
    }

    if (themeBtn) {
      themeBtn.setAttribute('aria-pressed', String(isDark));
      themeBtn.title = `Switch to ${isDark ? 'light' : 'dark'} mode`;
      const label = themeBtn.querySelector('.theme-label');
      if (label) {
        label.textContent = isDark ? 'Dark' : 'Light';
      }
    }
  }

  if (themeBtn) {
    themeBtn.hidden = false;
    themeBtn.addEventListener('click', () => {
      const next = root.dataset.theme === 'dark' ? 'light' : 'dark';
      root.dataset.theme = next;
      saveDocsTheme(next);
      syncThemeUI();
    });
  }
  syncThemeUI();

  // --- Table of Contents Active Tracking ---
  const tocLinks = Array.from(document.querySelectorAll('[data-toc]'));
  const trackedSections = tocLinks
    .map(link => document.getElementById(link.dataset.toc))
    .filter(Boolean);

  if (trackedSections.length && 'IntersectionObserver' in window) {
    const activeSectionIds = new Set();
    const tocObserver = new IntersectionObserver(entries => {
      entries.forEach(entry => {
        if (entry.isIntersecting) {
          activeSectionIds.add(entry.target.id);
        } else {
          activeSectionIds.delete(entry.target.id);
        }
      });

      const firstVisible = trackedSections.find(s => activeSectionIds.has(s.id));
      if (!firstVisible) return;

      tocLinks.forEach(link => {
        link.classList.toggle('is-current', link.dataset.toc === firstVisible.id);
      });
    }, { rootMargin: '-110px 0px -60% 0px' });

    trackedSections.forEach(sec => tocObserver.observe(sec));
  }

  // --- Code Block Copy to Clipboard ---
  document.querySelectorAll('.docs-copy').forEach(button => {
    button.addEventListener('click', async () => {
      const codeBlock = button.parentElement?.querySelector('code');
      const textToCopy = codeBlock ? codeBlock.textContent : '';

      try {
        await navigator.clipboard.writeText(textToCopy);
        button.textContent = 'Copied';
      } catch {
        button.textContent = 'Select and copy';
      }

      setTimeout(() => {
        button.textContent = 'Copy';
      }, 1600);
    });
  });
})();
