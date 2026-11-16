import React, { useState, useEffect } from 'react';
import { Minus, Square, Copy, X } from 'lucide-react';
import { useTheme } from '../context/ThemeContext';

export default function TitleBar() {
  const [isMax, setIsMax] = useState(false);
  const { activeAccent } = useTheme();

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
        <span className="text-[9px] px-1.5 py-0.2 rounded bg-white/10 text-gray-400 font-mono ml-1 font-semibold">v2.3.3</span>
      </div>

      {/* Center status */}
      <div className="text-[11px] text-gray-500 font-medium tracking-wide hidden lg:block">
        320kbps HD Audio • Real-Time Synced Lyrics Engine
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
