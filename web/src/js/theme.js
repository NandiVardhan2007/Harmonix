// Harmonix Theme Controller
// Resolves and applies theme before initial paint to prevent theme flash
(() => {
  let savedTheme = null;
  try {
    savedTheme = localStorage.getItem('harmonix-theme');
  } catch {
    // If localStorage is unavailable, proceed with system preference
  }

  const systemDark = window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches;
  const isDark = savedTheme === 'dark' || (!savedTheme && systemDark);
  const activeTheme = isDark ? 'dark' : 'light';

  const root = document.documentElement;
  root.dataset.theme = activeTheme;
  root.style.colorScheme = activeTheme;

  const themeMeta = document.querySelector('meta[name="theme-color"]');
  if (themeMeta) {
    themeMeta.setAttribute('content', isDark ? '#0C0C0E' : '#F5F5F0');
  }
})();
