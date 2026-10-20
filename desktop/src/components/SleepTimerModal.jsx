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
    <div className="fixed inset-0 bg-black/80 backdrop-blur-md flex items-center justify-center z-50 p-4 select-none animate-in fade-in duration-150">
      <div className="bg-[#18181E] border border-[#2E2E3C] rounded-2xl w-full max-w-sm overflow-hidden shadow-2xl flex flex-col">
        {/* Header */}
        <div className="px-5 py-4 border-b border-[#262632] flex items-center justify-between">
          <div className="flex items-center gap-2 font-bold text-sm text-white">
            <Moon size={18} style={{ color: activeAccent.hex }} />
            <span>Sleep Timer</span>
          </div>
          <button
            onClick={onClose}
            className="p-1 rounded-lg text-gray-400 hover:text-white hover:bg-[#252530]"
          >
            <X size={18} />
          </button>
        </div>

        {/* Status */}
        {sleepTimerRemaining !== null && (
          <div className="px-5 py-3 bg-[#131317] border-b border-[#262632] flex items-center justify-between text-xs">
            <div className="flex items-center gap-2 text-gray-300">
              <Clock size={14} className="text-emerald-400" />
              <span>
                Active: <strong className="text-white font-mono">{Math.ceil(sleepTimerRemaining / 60)} min</strong> left
              </span>
            </div>
            <button
              onClick={handleTurnOff}
              className="text-red-400 hover:underline font-semibold"
            >
              Turn off
            </button>
          </div>
        )}

        {/* Options */}
        <div className="p-3 space-y-1">
          {TIMER_OPTIONS.map((opt) => (
            <button
              key={opt.minutes}
              onClick={() => handleSelect(opt.minutes)}
              className="w-full px-4 py-2.5 rounded-xl text-left text-xs font-semibold text-gray-300 hover:text-white hover:bg-[#22222B] transition-colors flex items-center justify-between"
            >
              <span>{opt.label}</span>
              <span className="text-gray-500 font-mono text-[11px]">{opt.minutes}m</span>
            </button>
          ))}
        </div>
      </div>
    </div>
  );
}
