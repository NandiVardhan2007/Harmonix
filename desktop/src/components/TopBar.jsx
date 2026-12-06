import React, { useState, useEffect, useRef } from 'react';
import {
  ChevronLeft,
  ChevronRight,
  Search,
  Sparkles,
  Keyboard,
  X,
} from 'lucide-react';
import { useTheme } from '../context/ThemeContext';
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
  onOpenShortcuts,
  pendingUpdate,
  onOpenUpdateModal,
}) {
  const { activeAccent, settings } = useTheme();

  const [suggestions, setSuggestions] = useState([]);
  const [showSuggestions, setShowSuggestions] = useState(false);
  const [selectedSuggestionIdx, setSelectedSuggestionIdx] = useState(-1);

  const searchContainerRef = useRef(null);
  const searchInputRef = useRef(null);

  useEffect(() => {
    const handleFocusSearch = () => {
      if (searchInputRef.current) {
        searchInputRef.current.focus();
        searchInputRef.current.select();
      }
    };
    window.addEventListener('harmonix:focus-search', handleFocusSearch);
    return () => window.removeEventListener('harmonix:focus-search', handleFocusSearch);
  }, []);

  useEffect(() => {
    const handleClickOutside = (e) => {
      if (searchContainerRef.current && !searchContainerRef.current.contains(e.target)) {
        setShowSuggestions(false);
      }
    };
    document.addEventListener('mousedown', handleClickOutside);
    return () => document.removeEventListener('mousedown', handleClickOutside);
  }, []);

  useEffect(() => {
    if (!searchQuery || searchQuery.trim().length < 2) {
      setSuggestions([]);
      setSelectedSuggestionIdx(-1);
      return;
    }

    const timer = setTimeout(async () => {
      const list = await SaavnService.suggest(searchQuery, 6);
      setSuggestions(list);
      setSelectedSuggestionIdx(-1);
    }, 180);

    return () => clearTimeout(timer);
  }, [searchQuery]);

  const handleSubmit = (e) => {
    e.preventDefault();
    if (selectedSuggestionIdx >= 0 && selectedSuggestionIdx < suggestions.length) {
      handleSelectSuggestion(suggestions[selectedSuggestionIdx]);
      return;
    }
    if (searchQuery.trim()) {
      setShowSuggestions(false);
      if (onSearch) onSearch(searchQuery);
    }
  };

  const handleSelectSuggestion = (text) => {
    setSearchQuery(text);
    setShowSuggestions(false);
    setSelectedSuggestionIdx(-1);
    if (onSearch) onSearch(text);
  };

  return (
    <header className="h-[52px] apple-glass-header border-b border-white/[0.06] px-5 flex items-center justify-between z-30 select-none flex-shrink-0">
      {/* Navigation history controls */}
      <div className="flex items-center gap-1.5">
        <button
          onClick={onBack}
          disabled={!canGoBack}
          className={`w-7 h-7 rounded-full flex items-center justify-center transition-all cursor-pointer ${
            canGoBack
              ? 'bg-white/[0.08] text-white hover:bg-white/[0.14] active:scale-95'
              : 'bg-white/[0.03] text-white/20 cursor-not-allowed'
          }`}
          title="Back"
        >
          <ChevronLeft size={16} />
        </button>
        <button
          onClick={onForward}
          disabled={!canGoForward}
          className={`w-7 h-7 rounded-full flex items-center justify-center transition-all cursor-pointer ${
            canGoForward
              ? 'bg-white/[0.08] text-white hover:bg-white/[0.14] active:scale-95'
              : 'bg-white/[0.03] text-white/20 cursor-not-allowed'
          }`}
          title="Forward"
        >
          <ChevronRight size={16} />
        </button>
      </div>

      {/* Apple Music Style Search Field */}
      <div ref={searchContainerRef} className="relative w-80 lg:w-96 max-w-full">
        <form onSubmit={handleSubmit} className="relative flex items-center">
          <Search
            size={14}
            className="absolute left-3 top-1/2 -translate-y-1/2 text-white/40 pointer-events-none"
          />
          <input
            id="harmonix-global-search"
            ref={searchInputRef}
            type="text"
            value={searchQuery}
            onChange={(e) => {
              setSearchQuery(e.target.value);
              setSelectedSuggestionIdx(-1);
              setShowSuggestions(true);
            }}
            onFocus={() => setShowSuggestions(true)}
            onKeyDown={(e) => {
              if (showSuggestions && suggestions.length > 0) {
                if (e.key === 'ArrowDown') {
                  e.preventDefault();
                  setSelectedSuggestionIdx((prev) => (prev + 1) % suggestions.length);
                } else if (e.key === 'ArrowUp') {
                  e.preventDefault();
                  setSelectedSuggestionIdx((prev) => (prev <= 0 ? suggestions.length - 1 : prev - 1));
                } else if (e.key === 'Escape') {
                  setShowSuggestions(false);
                  searchInputRef.current?.blur();
                }
              } else if (e.key === 'Escape') {
                searchInputRef.current?.blur();
              }
            }}
            placeholder="Search"
            className="w-full h-8 pl-9 pr-14 bg-white/[0.08] hover:bg-white/[0.11] focus:bg-white/[0.14] border border-white/[0.06] focus:border-white/[0.22] rounded-lg text-xs text-white placeholder-white/40 outline-none transition-all"
          />
          {searchQuery ? (
            <button
              type="button"
              onClick={() => {
                setSearchQuery('');
                setSuggestions([]);
              }}
              className="absolute right-2.5 top-1/2 -translate-y-1/2 text-white/40 hover:text-white p-0.5 rounded-full hover:bg-white/10"
            >
              <X size={12} />
            </button>
          ) : (
            <kbd className="absolute right-2.5 top-1/2 -translate-y-1/2 text-[10px] text-white/30 bg-white/[0.06] px-1.5 py-0.5 rounded font-mono pointer-events-none hidden sm:inline">
              ⌘F
            </kbd>
          )}
        </form>

        {/* Autocomplete Dropdown Sheet */}
        {showSuggestions && suggestions.length > 0 && (
          <div className="absolute top-10 left-0 right-0 apple-glass-modal rounded-xl shadow-2xl overflow-hidden z-50 py-1.5 animate-in fade-in zoom-in-95 duration-150">
            {suggestions.map((item, idx) => {
              const isSelected = idx === selectedSuggestionIdx;
              return (
                <button
                  key={idx}
                  type="button"
                  onClick={() => handleSelectSuggestion(item)}
                  className={`w-full px-3.5 py-1.5 text-left text-xs flex items-center gap-2.5 transition-colors cursor-pointer ${
                    isSelected
                      ? 'bg-white/[0.12] text-white'
                      : 'text-white/70 hover:text-white hover:bg-white/[0.06]'
                  }`}
                >
                  <Search size={12} className="text-white/40 flex-shrink-0" />
                  <span className="truncate">{item}</span>
                </button>
              );
            })}
          </div>
        )}
      </div>

      {/* Right Controls */}
      <div className="flex items-center gap-2">
        {/* Update Available Badge */}
        {pendingUpdate?.hasUpdate && (
          <button
            onClick={onOpenUpdateModal}
            className="h-7 flex items-center gap-1.5 px-2.5 rounded-md text-xs font-semibold text-white transition-all hover:brightness-110 active:scale-95 shadow-sm"
            style={{ background: activeAccent.hex }}
            title={`Harmonix v${pendingUpdate.latestVersion} available`}
          >
            <Sparkles size={12} />
            <span className="hidden sm:inline">Update</span>
          </button>
        )}

        {/* Keyboard Shortcuts Button */}
        <button
          onClick={onOpenShortcuts}
          className="w-7 h-7 rounded-md flex items-center justify-center bg-white/[0.06] hover:bg-white/[0.10] border border-white/[0.06] text-white/60 hover:text-white transition-all cursor-pointer"
          title="Keyboard Shortcuts"
        >
          <Keyboard size={13} />
        </button>

      </div>
    </header>
  );
}
