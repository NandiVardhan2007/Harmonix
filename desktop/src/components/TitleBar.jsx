import React, { useState, useEffect } from 'react';
import { Minus, X } from 'lucide-react';
import { useTheme } from '../context/ThemeContext';

export default function TitleBar() {
  const [isMax, setIsMax] = useState(false);
  const [trafficHover, setTrafficHover] = useState(false);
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

      {/* Draggable Titlebar Region (Clean Apple macOS HIG Window Header) */}
      <div className="flex-1 h-full" />

      {/* Right: Version / Engine Badge */}
      <div className="no-drag flex items-center gap-2 text-[11px] text-white/40">
        <span className="px-2 py-0.5 rounded-full bg-white/[0.04] border border-white/[0.06] text-white/60 font-mono text-[10px]">
          v2.8.0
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
