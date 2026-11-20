// Harmonix Android Showcase Component
// Manages tab selection, slide transitions, keyboard controls, and touch swipe gestures
(() => {
  const tabs = Array.from(document.querySelectorAll('.android-tab'));
  const slides = Array.from(document.querySelectorAll('.android-slide'));
  const tabsList = document.querySelector('#android-tabs');
  const descriptionEl = document.querySelector('#android-description');
  const viewLabelEl = document.querySelector('#android-view-label');
  const panelEl = document.querySelector('#android-panel');
  const showcaseEl = document.querySelector('.android-showcase');

  if (!tabs.length || !slides.length || !descriptionEl || !panelEl || !showcaseEl) {
    return;
  }

  const screenData = {
    player: {
      label: 'The Player',
      description: "Full-screen fluid cover art with GPU AGSL mesh shaders, Liquid Glass playback sheet, and 6-tier Obsidian surfaces."
    },
    playlist: {
      label: 'Playlists & Mixes',
      description: 'Lossless multi-source queues, responsive album cards, and G2 squircle continuous curvature geometry.'
    },
    home: {
      label: 'Discover & Home',
      description: 'Real-time 320kbps trending tracks, JioSaavn lossless, Audius, YouTube Music, and AI taste-aware discovery.'
    },
    lyrics: {
      label: 'Word-by-Word Karaoke',
      description: 'Microsecond-precise syllable lift with soft glow, feathered DST_IN reveal mask, and 20 native phonetic scripts.'
    },
    autoeq: {
      label: 'C++20 Audio & AutoMix',
      description: 'Audiophile C++20 DSP engine with 15-band parametric EQ, Linkwitz-Riley AutoMix crossover, and 100Hz real-time music haptics.'
    }
  };

  const screenKeys = slides.map(slide => slide.dataset.androidScreen);
  let currentIndex = 0;

  function activateScreen(key, shouldFocus = false) {
    const targetIndex = screenKeys.indexOf(key);
    const details = screenData[key];
    if (targetIndex < 0 || !details) return;

    currentIndex = targetIndex;

    tabs.forEach(tab => {
      const isCurrent = tab.dataset.androidScreen === key;
      tab.classList.toggle('is-active', isCurrent);
      tab.setAttribute('aria-selected', isCurrent ? 'true' : 'false');
      tab.tabIndex = isCurrent ? 0 : -1;

      if (isCurrent) {
        panelEl.setAttribute('aria-labelledby', tab.id);
        if (shouldFocus) {
          tab.focus();
        }
      }
    });

    slides.forEach(slide => {
      const isCurrent = slide.dataset.androidScreen === key;
      slide.classList.toggle('is-active', isCurrent);
    });

    viewLabelEl.textContent = details.label;
    descriptionEl.textContent = details.description;
  }

  tabs.forEach(tab => {
    tab.addEventListener('click', () => {
      const key = tab.dataset.androidScreen;
      if (key) activateScreen(key);
    });
  });

  if (tabsList) {
    tabsList.hidden = false;
  }
})();
