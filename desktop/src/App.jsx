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

import { usePlayer } from './context/PlayerContext';
import { useAuth } from './context/AuthContext';
import { CollectionService } from './services/collections';

export default function App() {
  const {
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

  // Automatic check for updates on startup (matching Android HarmonixRoot)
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
    if (!isAuthenticated) {
      setTimeout(() => {
        openLinkedDevicesModal();
      }, 350);
    }
  }, [isAuthenticated, openLinkedDevicesModal]);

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

  // Global Keyboard Shortcuts (Space, Ctrl+Right, Ctrl+Left, etc.)
  useEffect(() => {
    const handleKeyDown = (e) => {
      // Don't trigger if user is typing in an input or textarea
      if (['INPUT', 'TEXTAREA'].includes(e.target.tagName)) return;

      if (e.code === 'Space') {
        e.preventDefault();
        togglePlay();
      } else if (e.ctrlKey && e.code === 'ArrowRight') {
        e.preventDefault();
        next();
      } else if (e.ctrlKey && e.code === 'ArrowLeft') {
        e.preventDefault();
        prev();
      } else if (e.code === 'KeyL') {
        handleToggleLyrics();
      } else if (e.code === 'KeyQ') {
        handleToggleQueue();
      } else if (e.code === 'Escape') {
        if (isFullScreenNowPlaying) setIsFullScreenNowPlaying(false);
        if (isEqualizerOpen) setIsEqualizerOpen(false);
        if (isSleepTimerOpen) setIsSleepTimerOpen(false);
        if (isAuthModalOpen) closeAuthModal();
        if (isAccountModalOpen) closeAccountModal();
      }
    };

    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [isFullScreenNowPlaying, isEqualizerOpen, isSleepTimerOpen, isAuthModalOpen, isAccountModalOpen]);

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
    <div className="flex flex-col h-screen w-screen overflow-hidden bg-[#121212] select-none text-white">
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
        <div className="flex-1 flex flex-col overflow-hidden min-w-0 bg-[#121212] relative">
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

      {/* Google-style Animated Launching Intro Splash */}
      {showSplash && <AnimatedSplash onFinished={handleSplashFinished} />}
    </div>
  );
}
