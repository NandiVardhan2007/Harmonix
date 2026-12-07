import React, { useState, useEffect } from 'react';
import {
  Compass,
  Search,
  Music,
  Radio,
  Sparkles,
  BarChart2,
  Sliders,
  Settings,
  Heart,
  Download,
  Plus,
  Headphones,
  Cloud,
  QrCode,
  ListMusic,
  Users,
} from 'lucide-react';
import { useTheme } from '../context/ThemeContext';
import { usePlayer } from '../context/PlayerContext';
import { useAuth } from '../context/AuthContext';
import { StorageService } from '../services/storage';

export default function Sidebar({ currentTab, setTab, onSelectPlaylist }) {
  const { activeAccent } = useTheme();
  const { setIsEqualizerOpen } = usePlayer();
  const {
    currentUser,
    isAuthenticated,
    openAuthModal,
    openAccountModal,
    openLinkedDevicesModal,
    syncStatus,
  } = useAuth();

  const [playlists, setPlaylists] = useState(() => StorageService.getPlaylists());
  const [likedCount, setLikedCount] = useState(() => StorageService.getLikedSongs().length);
  const [downloadsCount, setDownloadsCount] = useState(() => StorageService.getDownloads().length);
  const [isCreating, setIsCreating] = useState(false);
  const [newPlaylistName, setNewPlaylistName] = useState('');

  useEffect(() => {
    const handleStorageChange = () => {
      setPlaylists(StorageService.getPlaylists());
      setLikedCount(StorageService.getLikedSongs().length);
      setDownloadsCount(StorageService.getDownloads().length);
    };
    handleStorageChange();
    window.addEventListener('harmonix:storage-change', handleStorageChange);
    return () => window.removeEventListener('harmonix:storage-change', handleStorageChange);
  }, [currentTab]);

  const handleCreatePlaylist = (e) => {
    e.preventDefault();
    if (!newPlaylistName.trim()) return;
    const created = StorageService.createPlaylist(newPlaylistName);
    setPlaylists(StorageService.getPlaylists());
    setNewPlaylistName('');
    setIsCreating(false);
    if (onSelectPlaylist) onSelectPlaylist(created);
  };

  const listenNowItems = [
    { id: 'home', label: 'Listen Now', icon: Compass },
    { id: 'discover', label: 'Browse', icon: Search },
    { id: 'radio', label: 'Radio', icon: Radio },
  ];

  const libraryItems = [
    { id: 'library', label: 'Songs', icon: Music },
    { id: 'liked', label: 'Liked Songs', icon: Heart, isLiked: true, count: likedCount },
    { id: 'downloads', label: 'Downloaded', icon: Download, count: downloadsCount },
  ];

  const exploreItems = [
    { id: 'ai', label: 'AI Sing-Along', icon: Sparkles, badge: 'AI' },
    { id: 'podcasts', label: 'Podcasts', icon: Headphones },
    { id: 'stats', label: 'Replay \'26', icon: BarChart2 },
    { id: 'profile', label: 'Profile & Friends', icon: Users },
  ];

  return (
    <aside className="w-60 apple-glass-sidebar border-r border-white/[0.06] flex flex-col h-full flex-shrink-0 select-none overflow-hidden">
      {/* Scrollable Navigation Area */}
      <div className="flex-1 overflow-y-auto px-3 py-3.5 space-y-5 scrollbar-none">
        {/* Section 1: Apple Music / Listen Now */}
        <div>
          <div className="px-2.5 pb-1 text-[11px] font-semibold tracking-normal text-white/40">
            Harmonix Music
          </div>
          <div className="space-y-0.5">
            {listenNowItems.map((item) => {
              const Icon = item.icon;
              const isActive = currentTab === item.id;
              return (
                <button
                  key={item.id}
                  onClick={() => setTab(item.id)}
                  className={`w-full flex items-center gap-2.5 px-2.5 py-1.5 rounded-lg text-[13px] font-medium transition-all duration-150 cursor-pointer ${
                    isActive
                      ? 'bg-white/[0.12] text-white shadow-xs'
                      : 'text-white/70 hover:text-white hover:bg-white/[0.05]'
                  }`}
                >
                  <Icon
                    size={17}
                    style={{ color: isActive ? activeAccent.hex : undefined }}
                    className={isActive ? '' : 'text-white/60'}
                  />
                  <span className="truncate">{item.label}</span>
                </button>
              );
            })}
          </div>
        </div>

        {/* Section 2: Library */}
        <div>
          <div className="px-2.5 pb-1 text-[11px] font-semibold tracking-normal text-white/40">
            Library
          </div>
          <div className="space-y-0.5">
            {libraryItems.map((item) => {
              const Icon = item.icon;
              const isActive = currentTab === item.id;
              return (
                <button
                  key={item.id}
                  onClick={() => setTab(item.id)}
                  className={`w-full flex items-center justify-between px-2.5 py-1.5 rounded-lg text-[13px] font-medium transition-all duration-150 cursor-pointer ${
                    isActive
                      ? 'bg-white/[0.12] text-white shadow-xs'
                      : 'text-white/70 hover:text-white hover:bg-white/[0.05]'
                  }`}
                >
                  <div className="flex items-center gap-2.5 truncate">
                    {item.isLiked ? (
                      <div className="w-4 h-4 rounded-[4px] bg-gradient-to-tr from-[#FA2D48] to-[#FF5E7E] flex items-center justify-center text-white flex-shrink-0 shadow-xs">
                        <Heart size={10} fill="white" strokeWidth={0} />
                      </div>
                    ) : (
                      <Icon
                        size={17}
                        style={{ color: isActive ? activeAccent.hex : undefined }}
                        className={isActive ? '' : 'text-white/60 flex-shrink-0'}
                      />
                    )}
                    <span className="truncate">{item.label}</span>
                  </div>
                  {item.count !== undefined && item.count > 0 && (
                    <span className="text-[11px] text-white/40 tabular-nums ml-2 font-mono">
                      {item.count}
                    </span>
                  )}
                </button>
              );
            })}
          </div>
        </div>

        {/* Section 3: Explore & Made For You */}
        <div>
          <div className="px-2.5 pb-1 text-[11px] font-semibold tracking-normal text-white/40">
            Special Features
          </div>
          <div className="space-y-0.5">
            {exploreItems.map((item) => {
              const Icon = item.icon;
              const isActive = currentTab === item.id;
              return (
                <button
                  key={item.id}
                  onClick={() => setTab(item.id)}
                  className={`w-full flex items-center justify-between px-2.5 py-1.5 rounded-lg text-[13px] font-medium transition-all duration-150 cursor-pointer ${
                    isActive
                      ? 'bg-white/[0.12] text-white shadow-xs'
                      : 'text-white/70 hover:text-white hover:bg-white/[0.05]'
                  }`}
                >
                  <div className="flex items-center gap-2.5 truncate">
                    <Icon
                      size={17}
                      style={{ color: isActive ? activeAccent.hex : undefined }}
                      className={isActive ? '' : 'text-white/60 flex-shrink-0'}
                    />
                    <span className="truncate">{item.label}</span>
                  </div>
                  {item.badge && (
                    <span
                      className="text-[9px] px-1.5 py-0.2 rounded-full font-bold tracking-wide text-white flex-shrink-0"
                      style={{ background: activeAccent.hex }}
                    >
                      {item.badge}
                    </span>
                  )}
                </button>
              );
            })}
          </div>
        </div>

        {/* Section 4: Playlists with Apple-style + button */}
        <div>
          <div className="flex items-center justify-between px-2.5 pb-1">
            <span className="text-[11px] font-semibold tracking-normal text-white/40">
              Playlists
            </span>
            <button
              onClick={() => setIsCreating(true)}
              className="text-white/40 hover:text-white transition-colors cursor-pointer p-0.5 rounded-md hover:bg-white/[0.08]"
              title="New Playlist"
            >
              <Plus size={14} />
            </button>
          </div>

          {/* Create playlist input */}
          {isCreating && (
            <form onSubmit={handleCreatePlaylist} className="px-1 py-1">
              <input
                type="text"
                autoFocus
                value={newPlaylistName}
                onChange={(e) => setNewPlaylistName(e.target.value)}
                onBlur={() => !newPlaylistName && setIsCreating(false)}
                placeholder="Playlist Name"
                className="w-full bg-white/[0.08] border border-white/[0.16] rounded-md px-2 py-1 text-xs text-white outline-none focus:border-[#FA2D48]"
              />
            </form>
          )}

          <div className="space-y-0.5 mt-0.5">
            {playlists.map((pl) => (
              <button
                key={pl.id}
                onClick={() => {
                  if (onSelectPlaylist) onSelectPlaylist(pl);
                  setTab('playlist-detail');
                }}
                className="w-full flex items-center justify-between px-2.5 py-1.5 rounded-lg text-[13px] font-medium text-white/70 hover:text-white hover:bg-white/[0.05] transition-all cursor-pointer group"
              >
                <div className="flex items-center gap-2.5 truncate min-w-0">
                  <ListMusic size={15} className="text-white/40 group-hover:text-white/70 flex-shrink-0" />
                  <span className="truncate">{pl.name}</span>
                </div>
                <span className="text-[11px] text-white/30 ml-2 tabular-nums font-mono">
                  {pl.tracks?.length || 0}
                </span>
              </button>
            ))}
          </div>
        </div>
      </div>

      {/* Cloud Sync & Linked Device Banner */}
      {!isAuthenticated && (
        <div className="mx-2.5 mb-2.5 p-3 rounded-xl bg-white/[0.04] border border-white/[0.08] space-y-2">
          <div className="flex items-center gap-2 text-xs font-semibold text-white">
            <Cloud size={14} style={{ color: activeAccent.hex }} />
            <span>Harmonix Cloud Sync</span>
          </div>
          <p className="text-[11px] text-white/60 leading-tight">
            Sync your library and playlists seamlessly with Harmonix Mobile.
          </p>
          <div className="grid grid-cols-2 gap-1.5 pt-0.5">
            <button
              onClick={openLinkedDevicesModal}
              className="py-1.5 px-2 rounded-lg text-xs font-semibold text-white flex items-center justify-center gap-1.5 transition-all hover:brightness-110 active:scale-[0.98] cursor-pointer shadow-sm"
              style={{ background: activeAccent.hex }}
              title="Scan QR Code"
            >
              <QrCode size={13} />
              <span>Pair</span>
            </button>
            <button
              onClick={openAuthModal}
              className="py-1.5 px-2 rounded-lg text-xs font-semibold text-white/80 bg-white/[0.08] hover:bg-white/[0.14] border border-white/[0.08] transition-all active:scale-[0.98] cursor-pointer text-center"
            >
              Sign In
            </button>
          </div>
        </div>
      )}

      {/* Footer Controls */}
      <div className="p-2 border-t border-white/[0.06] flex items-center justify-between text-white/60 bg-black/10">
        <button
          onClick={() => setIsEqualizerOpen(true)}
          className="flex items-center gap-1.5 px-2.5 py-1.5 rounded-md hover:bg-white/[0.06] hover:text-white text-xs font-medium transition-colors cursor-pointer"
        >
          <Sliders size={14} />
          <span>Equalizer</span>
        </button>
        <button
          onClick={() => setTab('settings')}
          className="flex items-center gap-1.5 px-2.5 py-1.5 rounded-md hover:bg-white/[0.06] hover:text-white text-xs font-medium transition-colors cursor-pointer"
        >
          <Settings size={14} />
          <span>Settings</span>
        </button>
      </div>
    </aside>
  );
}
