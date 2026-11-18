import React from 'react';
import { X, Moon, Clock } from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';
import { useTheme } from '../context/ThemeContext';

const TIMER_OPTIONS = [
  { label: '5 Minutes', minutes: 5 },
  { label: '15 Minutes', minutes: 15 },
  { label: '30 Minutes', minutes: 30 },
  { label: '45 Minutes', minutes: 45 },
  { label: '1 Hour', minutes: 60 },
  { label: 'End of Track', minutes: 4 },
];

export default function SleepTimerModal({ onClose }) {
  const { sleepTimerRemaining, setSleepTimer } = usePlayer();
  const { activeAccent } = useTheme();

  const handleSelect = (mins) => {
    setSleepTimer(mins);
    onClose();
  };

  const handleTurnOff = () => {
    setSleepTimer(0);
    onClose();
  };

  return (
    <div className="fixed inset-0 bg-black/60 backdrop-blur-xl flex items-center justify-center z-50 p-4 select-none animate-in fade-in duration-150">
      <div className="apple-glass-modal rounded-2xl w-full max-w-sm overflow-hidden shadow-2xl flex flex-col">
        {/* Header */}
        <div className="px-5 py-4 border-b border-white/[0.06] flex items-center justify-between">
          <div className="flex items-center gap-2 font-semibold text-sm text-white">
            <Moon size={16} style={{ color: activeAccent.hex }} />
            <span>Sleep Timer</span>
          </div>
          <button
            onClick={onClose}
            className="p-1 rounded-md text-white/40 hover:text-white hover:bg-white/[0.08]"
          >
            <X size={16} />
          </button>
        </div>

        {/* Status */}
        {sleepTimerRemaining !== null && (
          <div className="px-5 py-2.5 bg-white/[0.04] border-b border-white/[0.06] flex items-center justify-between text-xs">
            <div className="flex items-center gap-2 text-white/80">
              <Clock size={13} className="text-emerald-400" />
              <span>
                Active: <strong className="text-white font-mono">{Math.ceil(sleepTimerRemaining / 60)} min</strong> left
              </span>
            </div>
            <button
              onClick={handleTurnOff}
              className="text-[#FF453A] hover:underline font-medium text-xs cursor-pointer"
            >
              Turn Off
            </button>
          </div>
        )}

        {/* Options */}
        <div className="p-2 space-y-0.5">
          {TIMER_OPTIONS.map((opt) => (
            <button
              key={opt.minutes}
              onClick={() => handleSelect(opt.minutes)}
              className="w-full px-3.5 py-2 rounded-lg text-left text-xs font-medium text-white/80 hover:text-white hover:bg-white/[0.08] transition-colors flex items-center justify-between cursor-pointer"
            >
              <span>{opt.label}</span>
              <span className="text-white/40 font-mono text-[11px]">{opt.minutes}m</span>
            </button>
          ))}
        </div>
      </div>
    </div>
  );
}
