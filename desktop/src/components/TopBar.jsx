import React, { useState, useEffect, useRef } from 'react';
import {
  ChevronLeft,
  ChevronRight,
  Search,
  Palette,
  User,
  Wifi,
  WifiOff,
  Cloud,
  RefreshCw,
  Check,
  QrCode,
  Sparkles,
} from 'lucide-react';
import { useTheme, ACCENT_PALETTES } from '../context/ThemeContext';
import { useAuth } from '../context/AuthContext';
import { SaavnService } from '../services/saavn';

export default function TopBar({
  onSearch,
  searchQuery,
  setSearchQuery,
  onBack,
  onForward,
  canGoBack,
  canGoForward,
  onOpenSettings,
  pendingUpdate,
  onOpenUpdateModal,
}) {
  const { activeAccent, setAccentIndex, settings } = useTheme();
  const {
    currentUser,
    isAuthenticated,
    openAuthModal,
    openAccountModal,
    openLinkedDevicesModal,
    syncStatus,
  } = useAuth();

  const [suggestions, setSuggestions] = useState([]);
  const [showSuggestions, setShowSuggestions] = useState(false);
  const [isOnline, setIsOnline] = useState(navigator.onLine);

  const searchContainerRef = useRef(null);
  const searchInputRef = useRef(null);

  useEffect(() => {
    const handleOnline = () => setIsOnline(true);
    const handleOffline = () => setIsOnline(false);
    window.addEventListener('online', handleOnline);
    window.addEventListener('offline', handleOffline);
    return () => {
      window.removeEventListener('online', handleOnline);
      window.removeEventListener('offline', handleOffline);
    };
  }, []);

  // Dismiss suggestions on outside click
  useEffect(() => {
    const handleClickOutside = (e) => {
      if (searchContainerRef.current && !searchContainerRef.current.contains(e.target)) {
        setShowSuggestions(false);
      }
    };
    document.addEventListener('mousedown', handleClickOutside);
    return () => document.removeEventListener('mousedown', handleClickOutside);
  }, []);

  // Live autocomplete debounced
  useEffect(() => {
    if (!searchQuery || searchQuery.trim().length < 2) {
      setSuggestions([]);
      return;
    }

    const timer = setTimeout(async () => {
      const list = await SaavnService.suggest(searchQuery, 6);
      setSuggestions(list);
    }, 200);

    return () => clearTimeout(timer);
  }, [searchQuery]);

  const handleSubmit = (e) => {
    e.preventDefault();
    if (searchQuery.trim()) {
      setShowSuggestions(false);
      if (onSearch) onSearch(searchQuery);
    }
  };

  const handleSelectSuggestion = (text) => {
    setSearchQuery(text);
    setShowSuggestions(false);
    if (onSearch) onSearch(text);
  };

  const cycleAccent = () => {
    const nextIdx = (settings.appAccentIndex + 1) % ACCENT_PALETTES.length;
    setAccentIndex(nextIdx);
  };

  const displayName = currentUser?.displayName || settings.userName || 'Harmonix';

  return (
    <header className="h-14 bg-[#121212]/90 backdrop-blur-md border-b border-[#222228] px-6 flex items-center justify-between z-30 select-none flex-shrink-0">
      {/* Navigation history controls */}
      <div className="flex items-center gap-2">
        <button
          onClick={onBack}
          disabled={!canGoBack}
          className={`w-8 h-8 rounded-full flex items-center justify-center transition-colors cursor-pointer ${
            canGoBack
              ? 'bg-[#1F1F26] text-white hover:bg-[#2A2A35]'
              : 'bg-[#18181E] text-gray-600 cursor-not-allowed'
          }`}
          title="Go back"
        >
          <ChevronLeft size={18} />
        </button>
        <button
          onClick={onForward}
          disabled={!canGoForward}
          className={`w-8 h-8 rounded-full flex items-center justify-center transition-colors cursor-pointer ${
            canGoForward
              ? 'bg-[#1F1F26] text-white hover:bg-[#2A2A35]'
              : 'bg-[#18181E] text-gray-600 cursor-not-allowed'
          }`}
          title="Go forward"
        >
          <ChevronRight size={18} />
        </button>
      </div>

      {/* Universal Search Bar */}
      <div ref={searchContainerRef} className="relative w-96 max-w-full">
        <form onSubmit={handleSubmit} className="relative">
          <Search
            size={15}
            className="absolute left-3.5 top-1/2 -translate-y-1/2 text-gray-400 pointer-events-none"
          />
          <input
            ref={searchInputRef}
            type="text"
            value={searchQuery}
            onChange={(e) => {
              setSearchQuery(e.target.value);
              setShowSuggestions(true);
            }}
            onFocus={() => setShowSuggestions(true)}
            placeholder="Search songs, albums, movies, podcasts..."
            className="w-full h-9 pl-11 pr-4 bg-[#16161F] hover:bg-[#1C1C26] focus:bg-[#20202A] border border-[#282836] focus:border-white/40 rounded-full text-xs text-white placeholder-gray-400 outline-none transition-all shadow-inner font-sans"
          />
        </form>

        {/* Autocomplete Dropdown */}
        {showSuggestions && suggestions.length > 0 && (
          <div className="absolute top-11 left-0 right-0 bg-[#16161F] border border-[#2A2A38] rounded-xl shadow-2xl overflow-hidden z-50 py-1">
            {suggestions.map((item, idx) => (
              <button
                key={idx}
                type="button"
                onClick={() => handleSelectSuggestion(item)}
                className="w-full px-4 py-2 text-left text-xs text-gray-300 hover:text-white hover:bg-[#22222E] flex items-center gap-2.5 transition-colors cursor-pointer"
              >
                <Search size={12} className="text-gray-500 flex-shrink-0" />
                <span className="truncate">{item}</span>
              </button>
            ))}
          </div>
        )}
      </div>

      {/* Right controls: Theme Accent, Connectivity, Cloud Sync, Profile */}
      <div className="flex items-center gap-2.5">
        {/* Accent Palette Quick Button */}
        <button
          onClick={cycleAccent}
          className="h-8 flex items-center gap-2 px-2.5 rounded-full bg-[#16161F] hover:bg-[#20202A] border border-[#282836] text-xs text-gray-300 hover:text-white transition-all cursor-pointer"
          title={`Theme: ${activeAccent.name}. Click to cycle.`}
        >
          <div
            className="w-3.5 h-3.5 rounded-full shadow-sm"
            style={{ background: activeAccent.hex }}
          />
          <Palette size={13} className="text-gray-400" />
        </button>

        {/* Connectivity status */}
        <div
          className="h-8 px-1.5 flex items-center text-gray-400"
          title={isOnline ? 'Online' : 'Offline Mode'}
        >
          {isOnline ? (
            <Wifi size={14} className="text-emerald-400" />
          ) : (
            <WifiOff size={14} className="text-amber-400" />
          )}
        </div>

        {/* Cloud Sync Status Indicator */}
        {isAuthenticated && (
          <button
            onClick={openAccountModal}
            className="h-8 flex items-center gap-1.5 px-2.5 rounded-full bg-[#16161F] border border-[#282836] text-[11px] text-gray-300 hover:text-white transition-all cursor-pointer"
            title={
              syncStatus === 'syncing'
                ? 'Syncing with cloud...'
                : syncStatus === 'synced'
                ? 'Cloud synced'
                : 'Sync status'
            }
          >
            {syncStatus === 'syncing' ? (
              <RefreshCw size={12} className="animate-spin text-amber-400" />
            ) : (
              <Cloud size={12} className="text-emerald-400" />
            )}
            <span className="hidden sm:inline text-[10px] font-semibold text-gray-400">
              {syncStatus === 'syncing' ? 'Syncing' : 'Synced'}
            </span>
          </button>
        )}

        {/* New Update Available Badge Button */}
        {pendingUpdate?.hasUpdate && (
          <button
            onClick={onOpenUpdateModal}
            className="h-8 flex items-center gap-1.5 px-3 rounded-full border text-xs font-bold transition-all cursor-pointer shadow-md hover:scale-105 active:scale-95 animate-pulse"
            style={{
              background: `${activeAccent.hex}25`,
              borderColor: `${activeAccent.hex}66`,
              color: activeAccent.hex,
            }}
            title={`Harmonix v${pendingUpdate.latestVersion} available. Click to install.`}
          >
            <Sparkles size={13} style={{ color: activeAccent.hex }} />
            <span className="hidden sm:inline">Update v{pendingUpdate.latestVersion}</span>
            <span className="sm:hidden">Update</span>
          </button>
        )}

        {/* Linked Devices QR Scanner Button */}
        <button
          onClick={openLinkedDevicesModal}
          className="h-8 flex items-center gap-1.5 px-3 rounded-full bg-[#16161F] hover:bg-[#20202A] border border-[#282836] hover:border-gray-500 text-xs font-semibold text-gray-200 hover:text-white transition-all cursor-pointer shadow-sm"
          title="Link with Harmonix Mobile (QR Code & Pairing)"
        >
          <QrCode size={13} style={{ color: activeAccent.hex }} />
          <span className="hidden sm:inline">Link Phone</span>
        </button>

        {/* User Profile / Auth Button */}
        {isAuthenticated ? (
          <button
            onClick={openAccountModal}
            className="h-8 flex items-center gap-2 bg-[#16161F] hover:bg-[#20202A] pl-2 pr-3 rounded-full border border-[#282836] transition-colors cursor-pointer"
            title="View Account & Cloud Sync"
          >
            <div
              className="w-5 h-5 rounded-full flex items-center justify-center text-[11px] font-bold text-white shadow-sm"
              style={{ background: activeAccent.hex }}
            >
              {displayName.charAt(0).toUpperCase()}
            </div>
            <span className="text-xs font-semibold text-white max-w-[100px] truncate">
              {displayName}
            </span>
          </button>
        ) : (
          <button
            onClick={openAuthModal}
            className="h-8 flex items-center gap-2 bg-[#16161F] hover:bg-[#20202A] px-3.5 rounded-full border border-[#282836] text-xs font-semibold text-white transition-all cursor-pointer hover:border-white/30"
            title="Sign in to sync your music across devices"
          >
            <User size={13} style={{ color: activeAccent.hex }} />
            <span>Sign In</span>
          </button>
        )}
      </div>
    </header>
  );
}
