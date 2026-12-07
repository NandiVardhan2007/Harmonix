import React, { useState, useEffect, useCallback } from 'react';
import TitleBar from './components/TitleBar';
import Sidebar from './components/Sidebar';
import TopBar from './components/TopBar';
import MiniPlayer from './components/MiniPlayer';
import FullScreenPlayer from './components/FullScreenPlayer';
import LyricsPanel from './components/LyricsPanel';
import QueueModal from './components/QueueModal';
import EqualizerModal from './components/EqualizerModal';
import SleepTimerModal from './components/SleepTimerModal';
import AuthModal from './components/AuthModal';
import AccountModal from './components/AccountModal';
import LinkedDevicesModal from './components/LinkedDevicesModal';
import AnimatedSplash from './components/AnimatedSplash';
import UpdateModal from './components/UpdateModal';
import KeyboardShortcutsModal from './components/KeyboardShortcutsModal';

import HomeScreen from './screens/HomeScreen';
import DiscoverScreen from './screens/DiscoverScreen';
import LibraryScreen from './screens/LibraryScreen';
import AlbumScreen from './screens/AlbumScreen';
import PlaylistScreen from './screens/PlaylistScreen';
import PodcastScreen from './screens/PodcastScreen';
import FmRadioScreen from './screens/FmRadioScreen';
import StatsScreen from './screens/StatsScreen';
import AiScreen from './screens/AiScreen';
import SettingsScreen from './screens/SettingsScreen';
import ProfileScreen from './screens/ProfileScreen';

import { usePlayer } from './context/PlayerContext';
import { useAuth } from './context/AuthContext';
import { CollectionService } from './services/collections';
import { DiagnosticsService } from './services/diagnostics';
import { StorageService } from './services/storage';

export default function App() {
  const {
    currentTrack,
    currentTime,
    duration,
    volume,
    setVolume,
    toggleMute,
    toggleShuffle,
    toggleRepeat,
    seek,
    isFullScreenNowPlaying,
    setIsFullScreenNowPlaying,
    isLyricsOpen,
    setIsLyricsOpen,
    isQueueOpen,
    setIsQueueOpen,
    isEqualizerOpen,
    setIsEqualizerOpen,
    isSleepTimerOpen,
    setIsSleepTimerOpen,
    togglePlay,
    next,
    prev,
  } = usePlayer();

  // Linked Devices & Auth
  const {
    isAuthenticated,
    isAuthModalOpen,
    openAuthModal,
    closeAuthModal,
    isAccountModalOpen,
    closeAccountModal,
    isLinkedDevicesOpen,
    openLinkedDevicesModal,
    closeLinkedDevicesModal,
    triggerAuthRequired,
  } = useAuth();

  // Intro Launching Splash Animation
  const [showSplash, setShowSplash] = useState(true);

  // In-App Auto-Update States
  const [pendingUpdate, setPendingUpdate] = useState(null);
  const [isUpdateModalOpen, setIsUpdateModalOpen] = useState(false);
  const [isShortcutsOpen, setIsShortcutsOpen] = useState(false);

  // Automatic check for updates on startup (matching Android HarmonixRoot)
  useEffect(() => {
    DiagnosticsService.installGlobalHandlers();
    DiagnosticsService.flushQueuedReports();
  }, []);

  useEffect(() => {
    let isMounted = true;
    const runUpdateCheck = async () => {
      if (!window.harmonixDesktop?.checkForUpdates) return;
      try {
        const res = await window.harmonixDesktop.checkForUpdates();
        if (isMounted && res?.success && res?.hasUpdate) {
          setPendingUpdate(res);
          setIsUpdateModalOpen(true);
        }
      } catch (err) {
        console.warn('Startup update check error:', err);
      }
    };

    const timer = setTimeout(runUpdateCheck, 1800);
    return () => {
      isMounted = false;
      clearTimeout(timer);
    };
  }, []);

  // Listen for playback auth-required events
  useEffect(() => {
    const handleAuthReq = (e) => {
      triggerAuthRequired(e.detail?.message || 'Sign in required to listen to music on Harmonix');
    };
    window.addEventListener('harmonix:auth-required', handleAuthReq);
    return () => window.removeEventListener('harmonix:auth-required', handleAuthReq);
  }, [triggerAuthRequired]);

  const handleSplashFinished = useCallback(() => {
    setShowSplash(false);
  }, []);

  // Navigation History stack
  const [historyStack, setHistoryStack] = useState(['home']);
  const [historyIndex, setHistoryIndex] = useState(0);

  const currentTab = historyStack[historyIndex] || 'home';

  // Detail objects
  const [selectedAlbum, setSelectedAlbum] = useState(null);
  const [selectedPlaylist, setSelectedPlaylist] = useState(null);
  const [selectedPodcast, setSelectedPodcast] = useState(null);
  const [searchQuery, setSearchQuery] = useState('');

  // Mutual exclusion: when lyrics open, close queue; when queue open, close lyrics
  const handleToggleLyrics = () => {
    setIsLyricsOpen((prev) => {
      if (!prev) setIsQueueOpen(false);
      return !prev;
    });
  };

  const handleToggleQueue = () => {
    setIsQueueOpen((prev) => {
      if (!prev) setIsLyricsOpen(false);
      return !prev;
    });
  };

  const navigateTo = (tab) => {
    if (tab === 'equalizer') {
      setIsEqualizerOpen(true);
      return;
    }
    const newStack = historyStack.slice(0, historyIndex + 1);
    newStack.push(tab);
    setHistoryStack(newStack);
    setHistoryIndex(newStack.length - 1);
  };

  const handleBack = () => {
    if (historyIndex > 0) {
      setHistoryIndex(historyIndex - 1);
    }
  };

  const handleForward = () => {
    if (historyIndex < historyStack.length - 1) {
      setHistoryIndex(historyIndex + 1);
    }
  };

  // Hardware Media Keys via Electron IPC
  useEffect(() => {
    if (!window.harmonixDesktop?.onMediaKey) return;
    const unsub = window.harmonixDesktop.onMediaKey((action) => {
      if (action === 'play-pause') togglePlay();
      else if (action === 'next') next();
      else if (action === 'prev') prev();
      else if (action === 'stop') togglePlay();
    });
    return unsub;
  }, [togglePlay, next, prev]);

  // Global Keyboard Shortcuts
  useEffect(() => {
    const handleKeyDown = (e) => {
      const activeTag = document.activeElement?.tagName;
      const isInput =
        ['INPUT', 'TEXTAREA', 'SELECT'].includes(activeTag) ||
        document.activeElement?.isContentEditable;

      // Escape always works: closes overlays or blurs active input
      if (e.key === 'Escape') {
        if (isInput) {
          document.activeElement.blur();
          return;
        }
        if (isShortcutsOpen) { setIsShortcutsOpen(false); return; }
        if (isFullScreenNowPlaying) { setIsFullScreenNowPlaying(false); return; }
        if (isLyricsOpen) { setIsLyricsOpen(false); return; }
        if (isQueueOpen) { setIsQueueOpen(false); return; }
        if (isEqualizerOpen) { setIsEqualizerOpen(false); return; }
        if (isSleepTimerOpen) { setIsSleepTimerOpen(false); return; }
        if (isUpdateModalOpen) { setIsUpdateModalOpen(false); return; }
        if (isAuthModalOpen) { closeAuthModal(); return; }
        if (isAccountModalOpen) { closeAccountModal(); return; }
        if (isLinkedDevicesOpen) { closeLinkedDevicesModal(); return; }
        return;
      }

      // Universal Search shortcut: Ctrl+F, Cmd+F, or '/'
      if ((e.ctrlKey || e.metaKey) && (e.key === 'f' || e.key === 'F')) {
        e.preventDefault();
        window.dispatchEvent(new CustomEvent('harmonix:focus-search'));
        return;
      }
      if (!isInput && e.key === '/') {
        e.preventDefault();
        window.dispatchEvent(new CustomEvent('harmonix:focus-search'));
        return;
      }

      // Toggle Keyboard Shortcuts Help Dialog on '?' (Shift + /)
      if (!isInput && (e.key === '?' || (e.shiftKey && e.key === '/'))) {
        e.preventDefault();
        setIsShortcutsOpen((prev) => !prev);
        return;
      }

      // If user is currently typing in an input field, do not trigger playback hotkeys
      if (isInput) return;

      // Alt + Left / Alt + Right: History navigation
      if (e.altKey && e.key === 'ArrowLeft') {
        e.preventDefault();
        handleBack();
        return;
      }
      if (e.altKey && e.key === 'ArrowRight') {
        e.preventDefault();
        handleForward();
        return;
      }

      // Number keys 1-8: Switch tabs
      const num = parseInt(e.key, 10);
      if (!isNaN(num) && num >= 1 && num <= 8 && !e.ctrlKey && !e.altKey && !e.metaKey) {
        const tabs = ['home', 'discover', 'library', 'radio', 'podcasts', 'ai', 'stats', 'settings'];
        const targetTab = tabs[num - 1];
        if (targetTab) {
          e.preventDefault();
          navigateTo(targetTab);
          return;
        }
      }

      // Playback Controls
      if (e.code === 'Space' || e.key === 'k' || e.key === 'K') {
        e.preventDefault();
        togglePlay();
      } else if (e.code === 'ArrowRight') {
        e.preventDefault();
        if (e.ctrlKey) {
          next();
        } else {
          const step = e.shiftKey ? 15 : 5;
          seek(Math.min(duration || 0, (currentTime || 0) + step));
        }
      } else if (e.code === 'ArrowLeft') {
        e.preventDefault();
        if (e.ctrlKey) {
          prev();
        } else {
          const step = e.shiftKey ? 15 : 5;
          seek(Math.max(0, (currentTime || 0) - step));
        }
      } else if (e.key === 'n' || e.key === 'N') {
        e.preventDefault();
        next();
      } else if (e.key === 'p' || e.key === 'P') {
        e.preventDefault();
        prev();
      } else if (e.code === 'ArrowUp') {
        e.preventDefault();
        setVolume(Math.min(1.0, Math.round((volume + 0.05) * 100) / 100));
      } else if (e.code === 'ArrowDown') {
        e.preventDefault();
        setVolume(Math.max(0, Math.round((volume - 0.05) * 100) / 100));
      } else if (e.key === 'm' || e.key === 'M') {
        e.preventDefault();
        toggleMute();
      } else if (e.key === 's' || e.key === 'S') {
        e.preventDefault();
        toggleShuffle();
      } else if (e.key === 'r' || e.key === 'R') {
        e.preventDefault();
        toggleRepeat();
      } else if (e.key === 'h' || e.key === 'H' || e.key === '+') {
        e.preventDefault();
        if (currentTrack) {
          StorageService.toggleLike(currentTrack);
        }
      } else if (e.key === 'y' || e.key === 'Y') {
        e.preventDefault();
        handleToggleLyrics();
      } else if (e.key === 'q' || e.key === 'Q') {
        e.preventDefault();
        handleToggleQueue();
      } else if (e.key === 'e' || e.key === 'E') {
        e.preventDefault();
        setIsEqualizerOpen((prev) => !prev);
      } else if (e.key === 't' || e.key === 'T') {
        e.preventDefault();
        setIsSleepTimerOpen((prev) => !prev);
      } else if (e.key === 'f' || e.key === 'F') {
        e.preventDefault();
        setIsFullScreenNowPlaying((prev) => !prev);
      }
    };

    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [
    isShortcutsOpen,
    isFullScreenNowPlaying,
    isLyricsOpen,
    isQueueOpen,
    isEqualizerOpen,
    isSleepTimerOpen,
    isUpdateModalOpen,
    isAuthModalOpen,
    isAccountModalOpen,
    isLinkedDevicesOpen,
    togglePlay,
    next,
    prev,
    seek,
    currentTime,
    duration,
    volume,
    setVolume,
    toggleMute,
    toggleShuffle,
    toggleRepeat,
    currentTrack,
    historyIndex,
    historyStack,
  ]);

  const handleSearchSubmit = (q) => {
    setSearchQuery(q);
    navigateTo('discover');
  };

  const handleSelectAlbum = (album) => {
    setSelectedAlbum(album);
    navigateTo('album-detail');
  };

  const handleSelectPlaylist = (playlist) => {
    setSelectedPlaylist(playlist);
    navigateTo('playlist-detail');
  };

  const handleSelectPodcast = (podcast) => {
    setSelectedPodcast(podcast);
    navigateTo('podcast-detail');
  };

  const handleOpenCollection = async (collectionId) => {
    const col = CollectionService.getById(collectionId);
    if (col) {
      const tracks = await CollectionService.getTracksFor(collectionId);
      setSelectedPlaylist({
        id: col.id,
        title: col.title,
        description: col.description,
        imageUrl: col.artwork,
        tracks,
        source: 'collection',
      });
      navigateTo('playlist-detail');
    }
  };

  return (
    <div className="flex flex-col h-screen w-screen overflow-hidden bg-[#141416] select-none text-white">
      {/* Title Bar */}
      <TitleBar />

      {/* Main App Layout */}
      <div className="flex-1 flex overflow-hidden relative min-h-0">
        {/* Left Sidebar */}
        <Sidebar
          currentTab={currentTab}
          setTab={navigateTo}
          onSelectPlaylist={handleSelectPlaylist}
        />

        {/* Center Main Stage */}
        <div className="flex-1 flex flex-col overflow-hidden min-w-0 bg-[#141416] relative">
          {/* Top Bar */}
          <TopBar
            onSearch={handleSearchSubmit}
            searchQuery={searchQuery}
            setSearchQuery={setSearchQuery}
            onBack={handleBack}
            onForward={handleForward}
            canGoBack={historyIndex > 0}
            canGoForward={historyIndex < historyStack.length - 1}
            onOpenSettings={() => navigateTo('settings')}
            onOpenShortcuts={() => setIsShortcutsOpen(true)}
            pendingUpdate={pendingUpdate}
            onOpenUpdateModal={() => setIsUpdateModalOpen(true)}
          />

          {/* Active Screen Viewport */}
          <main className="flex-1 flex overflow-hidden relative min-h-0">
            {currentTab === 'home' && (
              <HomeScreen
                onSelectPlaylist={handleSelectPlaylist}
                onSelectAlbum={handleSelectAlbum}
                onSelectPodcast={handleSelectPodcast}
                onOpenCollection={handleOpenCollection}
              />
            )}
            {currentTab === 'discover' && (
              <DiscoverScreen
                initialQuery={searchQuery}
                onSelectAlbum={handleSelectAlbum}
                onSelectPlaylist={handleSelectPlaylist}
              />
            )}
            {currentTab === 'library' && (
              <LibraryScreen
                onSelectPlaylist={handleSelectPlaylist}
                defaultSubTab="playlists"
              />
            )}
            {currentTab === 'liked' && (
              <LibraryScreen
                onSelectPlaylist={handleSelectPlaylist}
                defaultSubTab="playlists"
              />
            )}
            {currentTab === 'downloads' && (
              <LibraryScreen
                onSelectPlaylist={handleSelectPlaylist}
                defaultSubTab="downloads"
              />
            )}
            {currentTab === 'podcasts' && (
              <HomeScreen
                onSelectPlaylist={handleSelectPlaylist}
                onSelectAlbum={handleSelectAlbum}
                onSelectPodcast={handleSelectPodcast}
                onOpenCollection={handleOpenCollection}
              />
            )}
            {currentTab === 'radio' && <FmRadioScreen />}
            {currentTab === 'ai' && <AiScreen />}
            {currentTab === 'stats' && <StatsScreen />}
            {currentTab === 'profile' && (
              <ProfileScreen onNavigateSettings={() => navigateTo('settings')} />
            )}
            {currentTab === 'settings' && <SettingsScreen />}

            {currentTab === 'album-detail' && selectedAlbum && (
              <AlbumScreen album={selectedAlbum} onBack={handleBack} />
            )}
            {currentTab === 'playlist-detail' && selectedPlaylist && (
              <PlaylistScreen playlist={selectedPlaylist} onBack={handleBack} />
            )}
            {currentTab === 'podcast-detail' && selectedPodcast && (
              <PodcastScreen podcast={selectedPodcast} onBack={handleBack} />
            )}

            {/* Slide-out Synced Lyrics Panel */}
            {isLyricsOpen && <LyricsPanel onClose={() => setIsLyricsOpen(false)} />}

            {/* Slide-out Play Queue Drawer */}
            {isQueueOpen && <QueueModal onClose={() => setIsQueueOpen(false)} />}
          </main>
        </div>
      </div>

      {/* Docked MiniPlayer */}
      <MiniPlayer />

      {/* Full-Screen Now Playing Overlay */}
      {isFullScreenNowPlaying && (
        <FullScreenPlayer onClose={() => setIsFullScreenNowPlaying(false)} />
      )}

      {/* Equalizer Modal */}
      {isEqualizerOpen && <EqualizerModal onClose={() => setIsEqualizerOpen(false)} />}

      {/* Sleep Timer Modal */}
      {isSleepTimerOpen && <SleepTimerModal onClose={() => setIsSleepTimerOpen(false)} />}

      {/* Auth Modal (Sign in / Sign up) */}
      {isAuthModalOpen && <AuthModal onClose={closeAuthModal} />}

      {/* Linked Devices Modal (QR Code & Pairing Code) */}
      {isLinkedDevicesOpen && (
        <LinkedDevicesModal
          onClose={closeLinkedDevicesModal}
          onOpenEmailAuth={() => {
            closeLinkedDevicesModal();
            openAuthModal();
          }}
        />
      )}

      {/* Account & Cloud Sync Modal */}
      {isAccountModalOpen && <AccountModal onClose={closeAccountModal} />}

      {/* Auto-Updater Dialog Modal */}
      {isUpdateModalOpen && pendingUpdate && (
        <UpdateModal
          updateInfo={pendingUpdate}
          onClose={() => setIsUpdateModalOpen(false)}
        />
      )}

      {/* Keyboard Shortcuts Cheat Sheet Modal */}
      {isShortcutsOpen && (
        <KeyboardShortcutsModal onClose={() => setIsShortcutsOpen(false)} />
      )}

      {/* Google-style Animated Launching Intro Splash */}
      {showSplash && <AnimatedSplash onFinished={handleSplashFinished} />}
    </div>
  );
}
