import React, { useState, useEffect } from 'react';
import {
  Home,
  Search,
  Library,
  Radio,
  Sparkles,
  BarChart2,
  Sliders,
  Settings,
  Heart,
  Download,
  PlusCircle,
  Music,
  Headphones,
  Cloud,
  User,
  QrCode,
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

  const navItems = [
    { id: 'home', label: 'Listen', icon: Home },
    { id: 'discover', label: 'Discover', icon: Search },
    { id: 'library', label: 'Your Library', icon: Library },
  ];

  const exploreItems = [
    { id: 'podcasts', label: 'Podcasts & Shows', icon: Headphones },
    { id: 'radio', label: 'FM Radio Tuner', icon: Radio },
    { id: 'ai', label: 'AI Playlist Maker', icon: Sparkles, badge: 'AI' },
    { id: 'stats', label: 'Harmonix Wrapped', icon: BarChart2 },
  ];

  return (
    <aside className="w-64 bg-[#0F0F13] border-r border-[#1E1E26] flex flex-col h-full flex-shrink-0 select-none overflow-hidden">
      {/* Navigation */}
      <div className="p-3.5 space-y-1">
        {navItems.map((item) => {
          const Icon = item.icon;
          const isActive = currentTab === item.id;
          return (
            <button
              key={item.id}
              onClick={() => setTab(item.id)}
              className={`w-full flex items-center gap-3 px-3 py-2.5 rounded-xl text-sm font-semibold transition-all duration-150 cursor-pointer ${
                isActive
                  ? 'bg-[#1E1E28] text-white shadow-sm'
                  : 'text-gray-400 hover:text-white hover:bg-[#161620]'
              }`}
            >
              <Icon
                size={19}
                style={{ color: isActive ? activeAccent.hex : undefined }}
              />
              <span className="truncate">{item.label}</span>
            </button>
          );
        })}
      </div>

      <div className="px-5 py-1">
        <div className="h-[1px] bg-[#1A1A22]" />
      </div>

      {/* Special Features */}
      <div className="px-3.5 py-2 space-y-1">
        <div className="px-3 pb-1.5 text-[10px] font-bold tracking-wider text-gray-500 uppercase">
          Explore & Studio
        </div>
        {exploreItems.map((item) => {
          const Icon = item.icon;
          const isActive = currentTab === item.id;
          return (
            <button
              key={item.id}
              onClick={() => setTab(item.id)}
              className={`w-full flex items-center justify-between px-3 py-2 rounded-xl text-xs font-semibold transition-all cursor-pointer ${
                isActive
                  ? 'bg-[#1E1E28] text-white'
                  : 'text-gray-400 hover:text-white hover:bg-[#161620]'
              }`}
            >
              <div className="flex items-center gap-2.5 truncate min-w-0">
                <Icon
                  size={16}
                  className="flex-shrink-0"
                  style={{ color: isActive ? activeAccent.hex : undefined }}
                />
                <span className="truncate">{item.label}</span>
              </div>
              {item.badge && (
                <span
                  className="text-[9px] px-1.5 py-0.5 rounded font-black tracking-wider text-white flex-shrink-0 ml-1.5"
                  style={{ background: activeAccent.hex }}
                >
                  {item.badge}
                </span>
              )}
            </button>
          );
        })}
      </div>

      <div className="px-5 py-1">
        <div className="h-[1px] bg-[#1A1A22]" />
      </div>

      {/* Library Playlists */}
      <div className="flex-1 overflow-y-auto px-3.5 py-2 space-y-1">
        <div className="flex items-center justify-between px-3 pb-1.5">
          <span className="text-[10px] font-bold tracking-wider text-gray-500 uppercase">
            Library
          </span>
          <button
            onClick={() => setIsCreating(true)}
            className="text-gray-400 hover:text-white transition-colors cursor-pointer"
            title="Create Playlist"
          >
            <PlusCircle size={15} />
          </button>
        </div>

        {/* Create playlist input */}
        {isCreating && (
          <form onSubmit={handleCreatePlaylist} className="px-2 pb-2">
            <input
              type="text"
              autoFocus
              value={newPlaylistName}
              onChange={(e) => setNewPlaylistName(e.target.value)}
              onBlur={() => !newPlaylistName && setIsCreating(false)}
              placeholder="Playlist name..."
              className="w-full bg-[#181822] border border-[#2E2E3C] rounded-lg px-2.5 py-1.5 text-xs text-white outline-none focus:border-red-500"
            />
          </form>
        )}

        {/* Liked Songs Item */}
        <button
          onClick={() => setTab('liked')}
          className={`w-full flex items-center justify-between px-3 py-2 rounded-xl text-xs font-semibold transition-all cursor-pointer ${
            currentTab === 'liked'
              ? 'bg-[#1E1E28] text-white'
              : 'text-gray-400 hover:text-white hover:bg-[#161620]'
          }`}
        >
          <div className="flex items-center gap-2.5 truncate">
            <div className="w-5 h-5 rounded-md bg-gradient-to-br from-indigo-500 via-purple-500 to-pink-500 flex items-center justify-center text-white flex-shrink-0 shadow-sm">
              <Heart size={10} fill="white" />
            </div>
            <span className="truncate">Liked Songs</span>
          </div>
          <span className="text-[11px] text-gray-500 tabular-nums ml-2 font-mono">{likedCount}</span>
        </button>

        {/* Downloads Item */}
        <button
          onClick={() => setTab('downloads')}
          className={`w-full flex items-center justify-between px-3 py-2 rounded-xl text-xs font-semibold transition-all cursor-pointer ${
            currentTab === 'downloads'
              ? 'bg-[#1E1E28] text-white'
              : 'text-gray-400 hover:text-white hover:bg-[#161620]'
          }`}
        >
          <div className="flex items-center gap-2.5 truncate">
            <div className="w-5 h-5 rounded-md bg-[#22222E] flex items-center justify-center text-emerald-400 flex-shrink-0">
              <Download size={11} />
            </div>
            <span className="truncate">Downloads</span>
          </div>
          <span className="text-[11px] text-gray-500 tabular-nums ml-2 font-mono">{downloadsCount}</span>
        </button>

        {/* Custom Playlists list */}
        {playlists.map((pl) => (
          <button
            key={pl.id}
            onClick={() => {
              if (onSelectPlaylist) onSelectPlaylist(pl);
              setTab('playlist-detail');
            }}
            className="w-full flex items-center justify-between px-3 py-2 rounded-xl text-xs font-medium text-gray-400 hover:text-white hover:bg-[#161620] transition-colors truncate cursor-pointer"
          >
            <div className="flex items-center gap-2.5 truncate min-w-0">
              <Music size={14} className="text-gray-500 flex-shrink-0" />
              <span className="truncate">{pl.name}</span>
            </div>
            <span className="text-[10px] text-gray-600 ml-2 tabular-nums font-mono">
              {pl.tracks?.length || 0}
            </span>
          </button>
        ))}
      </div>

      {/* Cloud Sync & Auth banner if not signed in */}
      {!isAuthenticated && (
        <div className="mx-3 mb-2 p-3 rounded-xl bg-gradient-to-br from-[#1C1C26] to-[#161620] border border-[#2A2A3A] space-y-2.5">
          <div className="flex items-center gap-2 text-xs font-bold text-white">
            <Cloud size={14} style={{ color: activeAccent.hex }} />
            <span>Harmonix Cloud Sync</span>
          </div>
          <p className="text-[11px] text-gray-400 leading-tight">
            Connect your phone to sync playlists & liked songs in real time.
          </p>
          <div className="grid grid-cols-2 gap-1.5">
            <button
              onClick={openLinkedDevicesModal}
              className="py-1.5 px-2 rounded-lg text-[11px] font-bold text-white shadow-md flex items-center justify-center gap-1.5 transition-all duration-150 hover:brightness-110 active:scale-[0.98] cursor-pointer"
              style={{ background: activeAccent.hex }}
              title="Scan QR code with mobile app"
            >
              <QrCode size={12} />
              <span>Scan QR</span>
            </button>
            <button
              onClick={openAuthModal}
              className="py-1.5 px-2 rounded-lg text-[11px] font-bold text-gray-200 bg-[#242432] hover:bg-[#2E2E40] border border-[#38384C] transition-all duration-150 hover:brightness-110 active:scale-[0.98] cursor-pointer text-center"
            >
              Sign In
            </button>
          </div>
        </div>
      )}

      {/* Footer controls */}
      <div className="p-2.5 border-t border-[#1E1E26] flex items-center justify-between text-gray-400 bg-[#0B0B0E]">
        <button
          onClick={() => setIsEqualizerOpen(true)}
          className="flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg hover:bg-[#1A1A24] hover:text-white text-xs font-medium transition-colors cursor-pointer"
        >
          <Sliders size={15} />
          <span>Equalizer</span>
        </button>
        <button
          onClick={() => setTab('settings')}
          className="flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg hover:bg-[#1A1A24] hover:text-white text-xs font-medium transition-colors cursor-pointer"
        >
          <Settings size={15} />
          <span>Settings</span>
        </button>
      </div>
    </aside>
  );
}
