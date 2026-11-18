import React, { useState, useEffect } from 'react';
import { Minus, Square, Copy, X, Mic2, Play, Pause, Music } from 'lucide-react';
import { useTheme } from '../context/ThemeContext';
import { usePlayer } from '../context/PlayerContext';

export default function TitleBar() {
  const [isMax, setIsMax] = useState(false);
  const { activeAccent } = useTheme();
  const { currentTrack, isPlaying, togglePlay, currentLyricLine, setIsLyricsOpen } = usePlayer();

  useEffect(() => {
    if (window.harmonixDesktop?.isMaximized) {
      window.harmonixDesktop.isMaximized().then(setIsMax);
    }
    if (window.harmonixDesktop?.onMaximizedChange) {
      const unsub = window.harmonixDesktop.onMaximizedChange((max) => {
        setIsMax(max);
      });
      return unsub;
    }
  }, []);

  const handleMinimize = () => {
    window.harmonixDesktop?.minimize();
  };

  const handleMaximize = async () => {
    await window.harmonixDesktop?.maximize();
    const max = await window.harmonixDesktop?.isMaximized();
    setIsMax(max);
  };

  const handleClose = () => {
    window.harmonixDesktop?.close();
  };

  return (
    <div className="titlebar-drag-region h-9 w-full bg-[#0B0B0E] border-b border-[#1E1E26] flex items-center justify-between px-3 select-none z-50 text-xs text-gray-400">
      {/* App Branding */}
      <div className="flex items-center gap-2">
        <svg viewBox="20 23 60 54" className="w-4 h-3.5 flex-shrink-0" fill="none">
          <rect x="20" y="23" width="14" height="54" rx="7" fill="#FFFFFF" />
          <rect x="66" y="23" width="14" height="54" rx="7" fill="#FFFFFF" />
          <path d="M40 37L40 63L60 50Z" fill="#FF0033" stroke="#FF0033" strokeWidth="4" strokeLinejoin="round" />
        </svg>
        <span className="font-bold text-white text-[11px] tracking-wider font-display">HARMONIX</span>
        <span className="text-[9px] px-1.5 py-0.2 rounded bg-white/10 text-emerald-400 font-mono ml-1 font-semibold">v2.4.0</span>
      </div>

      {/* Center Dynamic Island / Live Synced Lyrics Capsule */}
      <div className="no-drag flex items-center justify-center">
        {currentTrack ? (
          <div
            onClick={() => setIsLyricsOpen?.((prev) => !prev)}
            title="Click to toggle Full Synced Lyrics"
            className="group flex items-center gap-2 px-3 py-1 bg-[#14141B]/90 hover:bg-[#1C1C24] border border-white/10 hover:border-white/20 rounded-full transition-all duration-300 shadow-md shadow-black/40 cursor-pointer max-w-[420px] lg:max-w-[560px]"
          >
            {/* Album Art / Music Icon */}
            <div className="relative w-4 h-4 rounded-full overflow-hidden flex-shrink-0 bg-white/5 border border-white/10 flex items-center justify-center">
              {currentTrack.imageUrl ? (
                <img
                  src={currentTrack.imageUrl}
                  alt={currentTrack.title}
                  className="w-full h-full object-cover"
                />
              ) : (
                <Music size={10} className="text-gray-400" />
              )}
            </div>

            {/* Equalizer animation bars */}
            <div className="flex items-end gap-0.5 h-3 flex-shrink-0">
              <span className={`w-0.5 rounded-full bg-emerald-400 ${isPlaying ? 'animate-pulse h-2.5' : 'h-1'}`} />
              <span className={`w-0.5 rounded-full bg-emerald-400 ${isPlaying ? 'animate-pulse h-3 delay-75' : 'h-1.5'}`} />
              <span className={`w-0.5 rounded-full bg-emerald-400 ${isPlaying ? 'animate-pulse h-2 delay-150' : 'h-1'}`} />
            </div>

            {/* Live Lyric Line or Track Info */}
            <div className="flex items-center gap-1.5 overflow-hidden text-[11px]">
              {currentLyricLine ? (
                <div className="flex items-center gap-1.5 overflow-hidden">
                  <Mic2 size={11} className="text-emerald-400 flex-shrink-0 animate-pulse" />
                  <span className="font-medium text-emerald-300 truncate max-w-[280px] lg:max-w-[400px]">
                    {currentLyricLine}
                  </span>
                </div>
              ) : (
                <div className="flex items-center gap-1.5 overflow-hidden text-gray-300">
                  <span className="font-medium text-white truncate max-w-[160px] lg:max-w-[240px]">
                    {currentTrack.title}
                  </span>
                  <span className="text-gray-500">•</span>
                  <span className="text-gray-400 truncate max-w-[120px] lg:max-w-[180px]">
                    {currentTrack.artist}
                  </span>
                </div>
              )}
            </div>

            {/* Quick Play/Pause Control inside Island */}
            <button
              onClick={(e) => {
                e.stopPropagation();
                togglePlay?.();
              }}
              className="p-0.5 rounded-full hover:bg-white/10 text-gray-400 hover:text-white transition-colors ml-0.5 flex-shrink-0"
              title={isPlaying ? 'Pause' : 'Play'}
            >
              {isPlaying ? <Pause size={11} /> : <Play size={11} />}
            </button>
          </div>
        ) : (
          <div className="text-[11px] text-gray-500 font-medium tracking-wide hidden lg:flex items-center gap-2 px-2.5 py-0.5 rounded-full bg-white/[0.03] border border-white/5">
            <span className="w-1.5 h-1.5 rounded-full bg-emerald-500 animate-pulse" />
            <span>Harmonix Studio • Rust &amp; C++ Engine • 320kbps HD</span>
          </div>
        )}
      </div>

      {/* Window Controls */}
      <div className="no-drag flex items-center -mr-3">
        <button
          onClick={handleMinimize}
          className="w-11 h-9 flex items-center justify-center hover:bg-white/10 text-gray-400 hover:text-white transition-colors cursor-pointer"
          title="Minimize"
        >
          <Minus size={14} />
        </button>
        <button
          onClick={handleMaximize}
          className="w-11 h-9 flex items-center justify-center hover:bg-white/10 text-gray-400 hover:text-white transition-colors cursor-pointer"
          title={isMax ? 'Restore' : 'Maximize'}
        >
          {isMax ? <Copy size={11} /> : <Square size={11} />}
        </button>
        <button
          onClick={handleClose}
          className="w-11 h-9 flex items-center justify-center hover:bg-[#E81123] text-gray-400 hover:text-white transition-colors cursor-pointer"
          title="Close"
        >
          <X size={14} />
        </button>
      </div>
    </div>
  );
}
