// LastWave Main Application Logic
// Handles theme switching, mobile menu, desktop showcase & lightbox, FAQ linking, and scroll reveals

(() => {
  const root = document.documentElement;
  const themeQuery = window.matchMedia?.('(prefers-color-scheme: dark)');
  const motionQuery = window.matchMedia?.('(prefers-reduced-motion: reduce)');
  const themeButton = document.querySelector('#theme-toggle');
  const reveals = Array.from(document.querySelectorAll('.reveal'));
  let revealObserver;
  let desktopAnimation;

  // --- Theme Management ---
  function getStoredPreference(key) {
    try {
      return localStorage.getItem(key);
    } catch {
      return null;
    }
  }

  function setStoredPreference(key, value) {
    try {
      localStorage.setItem(key, value);
    } catch {
      // Graceful fallback when storage is restricted
    }
  }

  function sanitizeTheme(val) {
    return val === 'light' || val === 'dark' ? val : null;
  }

  let currentThemePreference = sanitizeTheme(getStoredPreference('harmonix-theme'));

  function applyTheme() {
    const isDark = currentThemePreference ? currentThemePreference === 'dark' : (themeQuery?.matches ?? false);
    const themeName = isDark ? 'dark' : 'light';

    root.dataset.theme = themeName;
    root.style.colorScheme = themeName;

    const metaTheme = document.querySelector('meta[name="theme-color"]');
    if (metaTheme) {
      metaTheme.setAttribute('content', isDark ? '#0C0C0E' : '#F5F5F0');
    }

    if (themeButton) {
      themeButton.setAttribute('aria-pressed', String(isDark));
      themeButton.setAttribute('aria-label', 'Dark mode');
      themeButton.title = `Switch to ${isDark ? 'light' : 'dark'} mode`;
      const label = themeButton.querySelector('.theme-label');
      if (label) {
        label.textContent = isDark ? 'Dark' : 'Light';
      }
    }
  }

  function motionAllowed() {
    return !motionQuery?.matches;
  }

  function revealAllContent() {
    reveals.forEach(el => el.classList.add('is-visible'));
    revealObserver?.disconnect();
  }

  function updateMotionState() {
    const enabled = motionAllowed();
    root.dataset.motion = enabled ? 'auto' : 'paused';
    if (!enabled) {
      desktopAnimation?.cancel();
      revealAllContent();
    }
  }

  applyTheme();

  if (themeButton) {
    themeButton.hidden = false;
    themeButton.addEventListener('click', () => {
      const nextTheme = root.dataset.theme === 'dark' ? 'light' : 'dark';
      currentThemePreference = nextTheme;
      setStoredPreference('harmonix-theme', nextTheme);
      applyTheme();
    });
  }

  themeQuery?.addEventListener?.('change', () => {
    if (!currentThemePreference) applyTheme();
  });

  window.addEventListener('storage', event => {
    if (event.key === 'harmonix-theme' || event.key === null) {
      currentThemePreference = sanitizeTheme(getStoredPreference('harmonix-theme'));
      applyTheme();
    }
  });

  updateMotionState();
  motionQuery?.addEventListener?.('change', updateMotionState);

  // --- Mobile Navigation Menu ---
  const menuButton = document.querySelector('.menu-toggle');
  const navigation = document.querySelector('.site-navigation');

  function closeMobileMenu() {
    menuButton?.setAttribute('aria-expanded', 'false');
    menuButton?.setAttribute('aria-label', 'Open navigation');
    navigation?.classList.remove('is-open');
  }

  if (menuButton && navigation) {
    menuButton.hidden = false;
    root.classList.add('js');

    menuButton.addEventListener('click', () => {
      const isOpen = menuButton.getAttribute('aria-expanded') === 'true';
      const willOpen = !isOpen;
      menuButton.setAttribute('aria-expanded', String(willOpen));
      menuButton.setAttribute('aria-label', willOpen ? 'Close navigation' : 'Open navigation');
      navigation.classList.toggle('is-open', willOpen);
    });

    navigation.querySelectorAll('a').forEach(link => {
      link.addEventListener('click', closeMobileMenu);
    });

    document.addEventListener('keydown', event => {
      if (event.key === 'Escape' && menuButton.getAttribute('aria-expanded') === 'true') {
        closeMobileMenu();
        menuButton.focus();
      }
    });

    document.addEventListener('click', event => {
      if (!event.target.closest('.header-inner')) {
        closeMobileMenu();
      }
    });

    const wideScreenQuery = window.matchMedia?.('(min-width: 701px)');
    wideScreenQuery?.addEventListener?.('change', event => {
      if (event.matches) closeMobileMenu();
    });
  }

  // --- Desktop Showcase & Lightbox ---
  const desktopScreens = {
    player: {
      src: 'assets/desktop%20screen%20shots/photo_2026-10-25_19-17-18.jpg',
      label: 'Studio Canvas',
      alt: 'Harmonix Desktop full-screen player with album artwork, playback controls, and glassmorphic canvas',
      description: 'Spacious studio canvas with horizontal smooth scrolling, system media integration, and QR mobile pairing.'
    },
    lyrics: {
      src: 'assets/desktop%20screen%20shots/photo_2026-10-25_19-17-06.jpg',
      label: 'Syllable Lyrics',
      alt: 'Harmonix Desktop player with album artwork alongside live synchronized TTML lyrics',
      description: 'Microsecond-precise syllable sync with feathered DST_IN masks and transliteration for 20 native scripts.'
    },
    sound: {
      src: 'assets/desktop%20screen%20shots/photo_2026-10-25_19-17-09.jpg',
      label: 'Hardware DSP & EQ',
      alt: 'Harmonix Desktop sound settings with a ten-band hardware equalizer and audio presets',
      description: 'Precision Web Audio DSP engine with 10-band parametric equalization and -14 LUFS broadcast mastering limiter.'
    },
    home: {
      src: 'assets/desktop%20screen%20shots/photo_2026-10-25_19-17-22.jpg',
      label: 'Multi-Source Discover',
      alt: 'Harmonix Desktop dark discovery screen with lossless recommendations and charts',
      description: 'Stream 320kbps studio masters with automated DES-ECB hardware decryption, Audius, and YouTube catalogs.'
    },
    playlists: {
      src: 'assets/desktop%20screen%20shots/photo_2026-10-25_19-17-26.jpg',
      label: 'Queues & Offline',
      alt: 'Harmonix Desktop dark playlist screen showing cover artwork and a track list',
      description: 'Seamless offline caching, encrypted MongoDB library sync, and lossless metadata tags.'
    }
  };

  const desktopTabs = Array.from(document.querySelectorAll('.desktop-tab'));
  const desktopImage = document.querySelector('#desktop-image');
  const desktopPanel = document.querySelector('#desktop-panel');
  const desktopDescription = document.querySelector('#desktop-description');
  const desktopViewLabel = document.querySelector('#desktop-view-label');
  const desktopExpand = document.querySelector('#desktop-expand');
  const desktopLightbox = document.querySelector('#desktop-lightbox');
  const desktopFullImage = document.querySelector('#desktop-full-image');
  const desktopLightboxTitle = document.querySelector('#desktop-lightbox-title');
  const desktopClose = document.querySelector('#desktop-close');

  const preloadedScreens = new Map();
  let currentDesktopKey = 'player';
  let activeRequestId = 0;
  let elementBeforeModal = null;

  function fetchDesktopImage(key) {
    const screen = desktopScreens[key];
    if (!screen) return Promise.reject(new Error('Unknown screen'));
    if (!preloadedScreens.has(key)) {
      const p = new Promise((resolve, reject) => {
        const img = new Image();
        img.onload = () => resolve(img);
        img.onerror = () => reject(new Error('Failed to load screen'));
        img.src = screen.src;
      });
      preloadedScreens.set(key, p);
      p.catch(() => preloadedScreens.delete(key));
    }
    return preloadedScreens.get(key);
  }

  function syncLightbox(screen) {
    if (desktopFullImage) {
      desktopFullImage.src = screen.src;
      desktopFullImage.alt = screen.alt;
    }
    if (desktopLightboxTitle) {
      desktopLightboxTitle.textContent = `LastWave Desktop — ${screen.label}`;
    }
  }

  async function activateDesktopScreen(tab) {
    const key = tab.dataset.desktopScreen;
    const screen = desktopScreens[key];
    if (!screen || !desktopImage || !desktopPanel || !desktopDescription) return;

    const reqId = ++activeRequestId;
    desktopPanel.setAttribute('aria-busy', 'true');
    desktopDescription.textContent = `Loading ${screen.label.toLowerCase()}…`;
    desktopTabs.forEach(t => t.classList.toggle('is-loading', t === tab));

    try {
      await fetchDesktopImage(key);
      if (reqId !== activeRequestId) return;

      const isChanged = currentDesktopKey !== key;
      desktopAnimation?.cancel();

      desktopImage.src = screen.src;
      desktopImage.alt = screen.alt;
      desktopDescription.textContent = screen.description;
      if (desktopViewLabel) desktopViewLabel.textContent = screen.label;
      desktopPanel.setAttribute('aria-labelledby', tab.id);

      desktopTabs.forEach(t => {
        const selected = t === tab;
        t.setAttribute('aria-selected', String(selected));
        t.tabIndex = selected ? 0 : -1;
        t.classList.toggle('is-active', selected);
      });

      currentDesktopKey = key;
      syncLightbox(screen);

      if (isChanged && motionAllowed() && desktopImage.animate) {
        desktopAnimation = desktopImage.animate([
          { opacity: 0.35, transform: 'scale(1.018)' },
          { opacity: 1, transform: 'scale(1)' }
        ], { duration: 420, easing: 'cubic-bezier(.2,.7,.3,1)' });
      }
    } catch {
      if (reqId === activeRequestId) {
        desktopDescription.textContent = 'That screenshot could not load. The current view is still here — try another view or try again.';
      }
    } finally {
      if (reqId === activeRequestId) {
        desktopPanel.setAttribute('aria-busy', 'false');
        desktopTabs.forEach(t => t.classList.remove('is-loading'));
      }
    }
  }

  if (desktopImage && desktopPanel && desktopDescription) {
    desktopTabs.forEach((tab, index) => {
      const warm = () => fetchDesktopImage(tab.dataset.desktopScreen).catch(() => {});
      tab.addEventListener('pointerenter', warm);
      tab.addEventListener('focus', warm);
      tab.addEventListener('click', () => activateDesktopScreen(tab));

      tab.addEventListener('keydown', event => {
        const count = desktopTabs.length;
        let nextIdx = -1;
        if (event.key === 'ArrowRight' || event.key === 'ArrowDown') nextIdx = (index + 1) % count;
        if (event.key === 'ArrowLeft' || event.key === 'ArrowUp') nextIdx = (index - 1 + count) % count;
        if (event.key === 'Home') nextIdx = 0;
        if (event.key === 'End') nextIdx = count - 1;

        if (nextIdx >= 0) {
          event.preventDefault();
          desktopTabs[nextIdx].focus();
          activateDesktopScreen(desktopTabs[nextIdx]);
        }
      });
    });

    const tabListEl = document.querySelector('.desktop-tabs');
    if (tabListEl) tabListEl.hidden = false;
  }

  // --- Desktop Lightbox Dialog ---
  if (desktopExpand && desktopLightbox?.showModal && desktopFullImage && desktopClose) {
    desktopExpand.hidden = false;

    desktopExpand.addEventListener('click', () => {
      syncLightbox(desktopScreens[currentDesktopKey]);
      elementBeforeModal = document.activeElement;
      desktopLightbox.showModal();
      root.classList.add('has-lightbox');
      desktopClose.focus();
    });

    desktopClose.addEventListener('click', () => desktopLightbox.close());

    desktopLightbox.addEventListener('click', event => {
      if (event.target !== desktopLightbox) return;
      const rect = desktopLightbox.getBoundingClientRect();
      if (event.clientX < rect.left || event.clientX > rect.right || event.clientY < rect.top || event.clientY > rect.bottom) {
        desktopLightbox.close();
      }
    });

    desktopLightbox.addEventListener('close', () => {
      root.classList.remove('has-lightbox');
      elementBeforeModal?.focus?.({ preventScroll: true });
    });
  }

  // --- Avatar error handling ---
  document.querySelectorAll('img[data-avatar]').forEach(img => {
    img.addEventListener('error', () => img.remove(), { once: true });
    if (img.complete && !img.naturalWidth) img.remove();
  });

  // --- FAQ Navigation Linking ---
  const faqElement = document.querySelector('#audio-faq');
  document.querySelector('a[href="#audio-faq"]')?.addEventListener('click', () => {
    if (faqElement) faqElement.open = true;
  });

  function checkHashTarget() {
    if (window.location.hash === '#audio-faq' && faqElement) {
      faqElement.open = true;
    }
  }
  window.addEventListener('hashchange', checkHashTarget);
  checkHashTarget();

  // --- Scroll Reveal Animations ---
  if (motionAllowed() && 'IntersectionObserver' in window) {
    try {
      revealObserver = new IntersectionObserver(entries => {
        entries.forEach(entry => {
          if (entry.isIntersecting) {
            entry.target.classList.add('is-visible');
            revealObserver.unobserve(entry.target);
          }
        });
      }, { threshold: 0.08, rootMargin: '0px 0px -18px 0px' });

      reveals.forEach(el => revealObserver.observe(el));
      root.classList.add('motion-ready');
    } catch {
      revealAllContent();
    }
  } else {
    revealAllContent();
  }

  // Ensure keyboard navigation reveals target element
  document.addEventListener('focusin', event => {
    reveals.forEach(el => {
      if (el.contains(event.target)) {
        el.classList.add('is-visible');
        revealObserver?.unobserve(el);
      }
    });
  });

  // --- Desktop Screenshot Re-centering on Mobile ---
  (() => {
    const img = document.querySelector('#desktop-image');
    const wrap = img?.closest('.desktop-image-wrap');
    if (!img || !wrap) return;

    const alignCenter = () => {
      if (wrap.scrollWidth > wrap.clientWidth) {
        wrap.scrollLeft = (wrap.scrollWidth - wrap.clientWidth) / 2;
      }
    };

    img.addEventListener('load', alignCenter);
    window.addEventListener('resize', alignCenter);
    if (img.complete) alignCenter();
  })();
})();
