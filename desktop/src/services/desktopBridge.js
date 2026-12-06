/**
 * Harmonix Desktop Native Bridge (Tauri v2 + Rust & C++ Accelerated Engine)
 *
 * Provides a drop-in replacement for the Electron preload API (window.harmonixDesktop),
 * binding the React frontend directly to high-performance native Rust commands and
 * C++ SIMD routines.
 */

let tauriCore = null;
let tauriEvent = null;
let tauriDialog = null;
let tauriDeepLink = null;
let tauriShell = null;

// Dynamically check if running inside Tauri runtime
export const isTauri = () => {
  return typeof window !== 'undefined' && (
    !!window.__TAURI_INTERNALS__ ||
    !!window.__TAURI__ ||
    navigator.userAgent.includes('Tauri')
  );
};

async function loadTauri() {
  if (tauriCore) return tauriCore;
  if (!isTauri()) return null;

  try {
    tauriCore = await import('@tauri-apps/api/core');
    tauriEvent = await import('@tauri-apps/api/event');
    try {
      tauriDeepLink = await import('@tauri-apps/plugin-deep-link');
      tauriShell = await import('@tauri-apps/plugin-shell');
    } catch {
      // Deep-link support is optional in browser-only development builds.
    }
    try {
      tauriDialog = await import('@tauri-apps/plugin-dialog');
    } catch {
      // plugin-dialog optional
    }
    return tauriCore;
  } catch (err) {
    console.warn('[desktopBridge] Failed to import @tauri-apps/api:', err);
    return null;
  }
}

// Initialize desktop bridge onto window.harmonixDesktop
export async function initDesktopBridge() {
  if (typeof window === 'undefined') return;

  const core = await loadTauri();
  if (!core) {
    // If running in browser or existing Electron preload already set, don't overwrite
    if (!window.harmonixDesktop) {
      window.harmonixDesktop = {
        isTauri: false,
        getPlatform: () => 'web',
      };
    }
    return;
  }

  const { invoke } = core;

  const bridge = {
    isTauri: true,
    openExternal: async (url) => {
      if (!url?.startsWith('https://')) throw new Error('Only secure sign-in URLs can be opened.');
      if (tauriShell?.open) return tauriShell.open(url);
      window.open(url, '_blank', 'noopener,noreferrer');
    },
    onOAuthCallback: (callback) => {
      if (!tauriDeepLink) return () => {};
      let unlisten = null;
      let mounted = true;
      const deliver = (urls) => (urls || []).forEach((url) => callback(url));
      Promise.resolve(tauriDeepLink.getCurrent()).then(deliver).catch(() => {});
      tauriDeepLink.onOpenUrl(deliver).then((fn) => { if (mounted) unlisten = fn; else fn(); }).catch(() => {});
      return () => { mounted = false; unlisten?.(); };
    },

    // Window controls
    minimize: async () => {
      await invoke('window_minimize');
    },

    maximize: async () => {
      await invoke('window_maximize');
    },

    close: async () => {
      await invoke('window_close');
    },

    isMaximized: async () => {
      return await invoke('window_is_maximized');
    },

    onMaximizedChange: (callback) => {
      if (!tauriEvent) return () => {};
      let unlisten = null;
      tauriEvent.listen('tauri://resize', async () => {
        const isMax = await invoke('window_is_maximized');
        callback(isMax);
      }).then((fn) => {
        unlisten = fn;
      });
      return () => {
        if (unlisten) unlisten();
      };
    },

    getPlatform: () => {
      const ua = navigator.userAgent.toLowerCase();
      if (ua.includes('win')) return 'win32';
      if (ua.includes('linux')) return 'linux';
      if (ua.includes('mac')) return 'darwin';
      return 'win32';
    },

    // File Dialog
    chooseFolder: async () => {
      if (tauriDialog?.open) {
        try {
          const selected = await tauriDialog.open({
            directory: true,
            multiple: false,
          });
          return selected || null;
        } catch (e) {
          console.warn('[dialog] chooseFolder error:', e);
        }
      }
      return null;
    },

    // Downloads
    downloadTrack: async ({ track, lrcText, targetFolder }) => {
      try {
        return await invoke('download_track', {
          params: {
            track: {
              title: track.title,
              artist: track.artist,
              streamUrl: track.streamUrl,
            },
            lrcText: lrcText || null,
            targetFolder: targetFolder || null,
          },
        });
      } catch (err) {
        return { success: false, error: String(err) };
      }
    },

    // Local Music Scanning (accelerated with C++ std::filesystem)
    scanLocalDirectory: async (folderPath) => {
      try {
        const tracks = await invoke('scan_local_directory', {
          folderPath: folderPath || null,
        });
        return Array.isArray(tracks) ? tracks : [];
      } catch (err) {
        console.warn('[local] scanLocalDirectory error:', err);
        return [];
      }
    },

    // Native C++ SIMD DES-ECB Decryption
    decryptSaavnUrl: async (encryptedUrl, bitrate = '320') => {
      try {
        const res = await invoke('crypto_decrypt_saavn', {
          encryptedUrl,
          bitrate: bitrate || '320',
        });
        return res?.success ? res.url : null;
      } catch (err) {
        console.warn('[crypto] native DES decryption error:', err);
        return null;
      }
    },

    // Native C++ Digital Biquad EQ Filter Calculator
    calculateBiquad: async (filterType, frequency, sampleRate, q, gainDb) => {
      try {
        const res = await invoke('equalizer_calculate_biquad', {
          filterType,
          frequency,
          sampleRate,
          q,
          gainDb,
        });
        return res?.success ? res.coefficients : null;
      } catch (err) {
        return null;
      }
    },

    // Updates
    checkForUpdates: async () => {
      try {
        return await invoke('check_for_updates');
      } catch (err) {
        return { success: false, hasUpdate: false, error: String(err) };
      }
    },

    downloadUpdate: async (downloadUrl) => {
      try {
        const filePath = await invoke('download_update', { downloadUrl });
        return { success: true, filePath };
      } catch (err) {
        return { success: false, error: String(err) };
      }
    },

    installUpdate: async (filePath) => {
      try {
        await invoke('install_update', { filePath });
        return { success: true };
      } catch (err) {
        return { success: false, error: String(err) };
      }
    },

    openReleasePage: async (url) => {
      try {
        await invoke('open_release_page', { url });
      } catch (err) {
        window.open(url, '_blank');
      }
    },

    onUpdateProgress: (callback) => {
      if (!tauriEvent) return () => {};
      let unlisten = null;
      tauriEvent.listen('update:download-progress', (event) => {
        if (event?.payload) callback(event.payload);
      }).then((fn) => {
        unlisten = fn;
      });
      return () => {
        if (unlisten) unlisten();
      };
    },

    onMediaKey: (_callback) => {
      // In Tauri / WebView2, hardware media keys and SMTC are handled natively
      // by the webview's navigator.mediaSession handlers!
      return () => {};
    },
  };

  window.harmonixDesktop = bridge;
  console.log('⚡ [desktopBridge] Harmonix Desktop Rust & C++ Accelerated Bridge Initialized');
}
