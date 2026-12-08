// Harmonix Progressive Motion & Micro-interactions
// Handles header scroll state, parallax, 3D card tilt/sheen, and viewport animation management

(() => {
  const root = document.documentElement;
  const reducedMotionQuery = window.matchMedia?.('(prefers-reduced-motion: reduce)');
  const finePointerQuery = window.matchMedia?.('(hover: hover) and (pointer: fine)');
  const wideScreenQuery = window.matchMedia?.('(min-width: 901px)');

  const isMotionActive = () => !reducedMotionQuery?.matches && root.dataset.motion !== 'paused';

  const headerEl = document.querySelector('.site-header');
  const heroStageEl = document.querySelector('.hero-stage');
  let animationFrameId = 0;

  function handleScroll() {
    if (animationFrameId) return;
    animationFrameId = requestAnimationFrame(() => {
      animationFrameId = 0;
      const scrollY = window.scrollY || 0;
      headerEl?.classList.toggle('is-scrolled', scrollY > 12);

      if (heroStageEl) {
        const canParallax = isMotionActive() && wideScreenQuery?.matches && scrollY < 1400;
        root.style.setProperty('--hero-scroll', canParallax ? String(scrollY) : '0');
      }
    });
  }

  window.addEventListener('scroll', handleScroll, { passive: true });
  handleScroll();

  if (reducedMotionQuery?.matches) return;

  document.querySelectorAll('.stat-box, .download-card').forEach(el => {
    el.classList.add('reveal');
  });

  const parentMap = new Map();
  document.querySelectorAll('.reveal').forEach(el => {
    const parent = el.parentElement;
    if (!parent) return;
    const siblings = parentMap.get(parent) || [];
    siblings.push(el);
    parentMap.set(parent, siblings);
  });

  parentMap.forEach(siblings => {
    if (siblings.length < 2) return;
    siblings.forEach((el, idx) => {
      el.style.setProperty('--reveal-delay', `${Math.min(idx, 5) * 80}ms`);
      el.addEventListener('transitionend', e => {
        if (e.target === el && e.propertyName === 'opacity') {
          el.style.setProperty('--reveal-delay', '0ms');
        }
      });
    });
  });

  if (finePointerQuery?.matches) {
    document.querySelectorAll('.pillar-card, .stat-box, .download-card').forEach(card => {
      if (getComputedStyle(card).position === 'static') {
        card.style.position = 'relative';
      }

      if (!card.querySelector('.card-sheen')) {
        const sheen = document.createElement('span');
        sheen.className = 'card-sheen';
        sheen.setAttribute('aria-hidden', 'true');
        card.appendChild(sheen);
      }

      let tiltFrame = 0;
      card.addEventListener('pointermove', event => {
        if (!isMotionActive() || !wideScreenQuery?.matches || event.pointerType !== 'mouse') return;
        if (tiltFrame) return;

        tiltFrame = requestAnimationFrame(() => {
          tiltFrame = 0;
          const rect = card.getBoundingClientRect();
          const relX = (event.clientX - rect.left) / rect.width;
          const relY = (event.clientY - rect.top) / rect.height;

          card.style.setProperty('--mx', `${(relX * 100).toFixed(1)}%`);
          card.style.setProperty('--my', `${(relY * 100).toFixed(1)}%`);
          card.style.setProperty('--rx', `${((0.5 - relY) * 6).toFixed(2)}deg`);
          card.style.setProperty('--ry', `${((relX - 0.5) * 6).toFixed(2)}deg`);
          card.classList.add('is-tilting');
        });
      });

      card.addEventListener('pointerleave', () => {
        if (tiltFrame) {
          cancelAnimationFrame(tiltFrame);
          tiltFrame = 0;
        }
        card.classList.remove('is-tilting');
        card.style.removeProperty('--rx');
        card.style.removeProperty('--ry');
      });
    });
  }

  // --- Pause Infinite Animations When Offscreen ---
  if ('IntersectionObserver' in window) {
    const animationObserver = new IntersectionObserver(entries => {
      entries.forEach(entry => {
        entry.target.classList.toggle('motion-paused', !entry.isIntersecting);
      });
    }, { rootMargin: '80px' });

    document.querySelectorAll('.hero-stage, .signal-section, #desktop, #github-stats').forEach(target => {
      animationObserver.observe(target);
    });
  }
})();
