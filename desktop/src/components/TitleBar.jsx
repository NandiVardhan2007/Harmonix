import React, { useState, useEffect } from 'react';
import { Minus, Square, Copy, X, Mic2, Play, Pause, Music } from 'lucide-react';
import { useTheme } from '../context/ThemeContext';
import { usePlayer } from '../context/PlayerContext';

export default function TitleBar() {
  const [isMax, setIsMax] = useState(false);
  const [trafficHover, setTrafficHover] = useState(false);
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
    <header className="titlebar-drag-region h-10 w-full bg-[#141416]/95 border-b border-white/[0.06] flex items-center justify-between px-3.5 select-none z-50 text-xs backdrop-blur-md">
      {/* Left: macOS Native Traffic Lights & App Title */}
      <div className="flex items-center gap-3.5">
        {/* Apple macOS Traffic Lights */}
        <div
          className="no-drag flex items-center gap-2 group/lights py-1"
          onMouseEnter={() => setTrafficHover(true)}
          onMouseLeave={() => setTrafficHover(false)}
        >
          {/* Close */}
          <button
            onClick={handleClose}
            className="w-3 h-3 rounded-full bg-[#FF5F56] border border-[#E0443E] flex items-center justify-center transition-transform duration-100 hover:scale-105 active:brightness-90 cursor-pointer"
            title="Close"
          >
            <X
              size={7}
              className={`text-[#4C0002] transition-opacity duration-150 ${trafficHover ? 'opacity-100' : 'opacity-0'}`}
              strokeWidth={3}
            />
          </button>

          {/* Minimize */}
          <button
            onClick={handleMinimize}
            className="w-3 h-3 rounded-full bg-[#FFBD2E] border border-[#DEA123] flex items-center justify-center transition-transform duration-100 hover:scale-105 active:brightness-90 cursor-pointer"
            title="Minimize"
          >
            <Minus
              size={7}
              className={`text-[#5B3C00] transition-opacity duration-150 ${trafficHover ? 'opacity-100' : 'opacity-0'}`}
              strokeWidth={3}
            />
          </button>

          {/* Maximize / Zoom */}
          <button
            onClick={handleMaximize}
            className="w-3 h-3 rounded-full bg-[#27C93F] border border-[#1AAB29] flex items-center justify-center transition-transform duration-100 hover:scale-105 active:brightness-90 cursor-pointer"
            title={isMax ? 'Restore' : 'Maximize'}
          >
            <PlusIcon
              className={`w-1.5 h-1.5 text-[#0A4D14] transition-opacity duration-150 ${trafficHover ? 'opacity-100' : 'opacity-0'}`}
            />
          </button>
        </div>

        {/* Apple Music Brand Wordmark */}
        <div className="flex items-center gap-2 pl-1 border-l border-white/[0.08]">
          <div className="w-5 h-5 rounded-md bg-gradient-to-tr from-[#FA2D48] to-[#FF4565] flex items-center justify-center shadow-sm">
            <svg viewBox="0 0 24 24" className="w-3 h-3 text-white fill-current">
              <path d="M12 3v10.55c-.59-.34-1.27-.55-2-.55-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4V7h4V3h-6z" />
            </svg>
          </div>
          <span className="font-semibold text-white/90 text-xs tracking-tight">Harmonix</span>
        </div>
      </div>

      {/* Center: Apple Music Dynamic Status Island */}
      <div className="no-drag flex items-center justify-center">
        {currentTrack ? (
          <div
            onClick={() => setIsLyricsOpen?.((prev) => !prev)}
            title="Click to toggle Synced Lyrics"
            className="group flex items-center gap-2.5 px-3 py-1 bg-white/[0.05] hover:bg-white/[0.08] border border-white/[0.08] hover:border-white/[0.16] rounded-full transition-all duration-200 shadow-sm cursor-pointer max-w-[420px] lg:max-w-[540px]"
          >
            {/* Artwork Squircle */}
            <div className="relative w-4 h-4 rounded-[4px] overflow-hidden flex-shrink-0 bg-white/10 flex items-center justify-center shadow-xs">
              {currentTrack.imageUrl ? (
                <img
                  src={currentTrack.imageUrl}
                  alt={currentTrack.title}
                  className="w-full h-full object-cover"
                />
              ) : (
                <Music size={9} className="text-white/60" />
              )}
            </div>

            {/* Apple Equalizer Waveform */}
            <div className="flex items-end gap-[1.5px] h-2.5 flex-shrink-0">
              <span
                className={`w-[2px] rounded-full transition-all duration-200 ${
                  isPlaying ? 'eq-bar-1' : 'h-1'
                }`}
                style={{ background: activeAccent.hex }}
              />
              <span
                className={`w-[2px] rounded-full transition-all duration-200 ${
                  isPlaying ? 'eq-bar-2' : 'h-1.5'
                }`}
                style={{ background: activeAccent.hex }}
              />
              <span
                className={`w-[2px] rounded-full transition-all duration-200 ${
                  isPlaying ? 'eq-bar-3' : 'h-1'
                }`}
                style={{ background: activeAccent.hex }}
              />
            </div>

            {/* Live Synced Lyric or Track Information */}
            <div className="flex items-center gap-1.5 overflow-hidden text-xs">
              {currentLyricLine ? (
                <div className="flex items-center gap-1.5 overflow-hidden">
                  <Mic2 size={11} className="flex-shrink-0" style={{ color: activeAccent.hex }} />
                  <span className="font-medium text-white/95 truncate max-w-[280px] lg:max-w-[380px]">
                    {currentLyricLine}
                  </span>
                </div>
              ) : (
                <div className="flex items-center gap-1.5 overflow-hidden text-white/80">
                  <span className="font-semibold text-white truncate max-w-[150px] lg:max-w-[220px]">
                    {currentTrack.title}
                  </span>
                  <span className="text-white/30 text-[10px]">•</span>
                  <span className="text-white/60 truncate max-w-[120px] lg:max-w-[180px]">
                    {currentTrack.artist}
                  </span>
                </div>
              )}
            </div>

            {/* Quick Play/Pause Button */}
            <button
              onClick={(e) => {
                e.stopPropagation();
                togglePlay?.();
              }}
              className="p-1 rounded-full hover:bg-white/10 text-white/70 hover:text-white transition-colors ml-0.5 flex-shrink-0"
              title={isPlaying ? 'Pause' : 'Play'}
            >
              {isPlaying ? <Pause size={10} fill="currentColor" /> : <Play size={10} fill="currentColor" />}
            </button>
          </div>
        ) : (
          <div className="text-[11px] text-white/40 font-medium tracking-normal hidden md:flex items-center gap-2 px-3 py-0.5 rounded-full bg-white/[0.03] border border-white/[0.05]">
            <span className="w-1.5 h-1.5 rounded-full" style={{ background: activeAccent.hex }} />
            <span>Lossless Audio Engine • 320kbps</span>
          </div>
        )}
      </div>

      {/* Right: Audio Engine / App Status */}
      <div className="no-drag flex items-center gap-2 text-[11px] text-white/40">
        <span className="px-2 py-0.5 rounded-full bg-white/[0.04] border border-white/[0.06] text-white/60 font-mono text-[10px]">
          v2.5.0
        </span>
      </div>
    </header>
  );
}

function PlusIcon({ className }) {
  return (
    <svg viewBox="0 0 6 6" className={className} fill="currentColor">
      <path d="M2.5 0h1v6h-1z" />
      <path d="M0 2.5h6v1h-6z" />
    </svg>
  );
}
