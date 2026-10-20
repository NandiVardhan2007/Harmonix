import React from 'react';
import { X, Keyboard, Command } from 'lucide-react';
import { useTheme } from '../context/ThemeContext';

const SHORTCUT_GROUPS = [
  {
    title: 'Playback',
    shortcuts: [
      { label: 'Play / Pause', keys: ['Space', 'K'] },
      { label: 'Seek -5s / +5s', keys: ['←', '→'] },
      { label: 'Seek -15s / +15s', keys: ['Shift + ←', 'Shift + →'] },
      { label: 'Previous Track', keys: ['P', 'Ctrl + ←'] },
      { label: 'Next Track', keys: ['N', 'Ctrl + →'] },
      { label: 'Volume Up / Down (5%)', keys: ['↑', '↓'] },
      { label: 'Mute / Unmute', keys: ['M'] },
      { label: 'Toggle Shuffle', keys: ['S'] },
      { label: 'Toggle Repeat Mode', keys: ['R'] },
    ],
  },
  {
    title: 'Track & Views',
    shortcuts: [
      { label: 'Like / Favorite Track', keys: ['H', '+'] },
      { label: 'Live Synced Lyrics', keys: ['Y'] },
      { label: 'Playback Queue', keys: ['Q'] },
      { label: 'Equalizer DSP', keys: ['E'] },
      { label: 'Sleep Timer', keys: ['T'] },
      { label: 'Toggle Fullscreen', keys: ['F'] },
    ],
  },
  {
    title: 'Navigation & App',
    shortcuts: [
      { label: 'Focus Universal Search', keys: ['/', 'Ctrl + F'] },
      { label: 'Navigate Back / Forward', keys: ['Alt + ←', 'Alt + →'] },
      { label: 'Switch Tab (1-8)', keys: ['1', '...', '8'] },
      { label: 'Keyboard Shortcuts Help', keys: ['?'] },
      { label: 'Close Active View / Blur', keys: ['Esc'] },
    ],
  },
];

export default function KeyboardShortcutsModal({ onClose }) {
  const { activeAccent } = useTheme();

  return (
    <div
      className="fixed inset-0 bg-black/80 backdrop-blur-md flex items-center justify-center z-50 p-4 select-none animate-in fade-in duration-150"
      onClick={onClose}
    >
      <div
        className="bg-[#141419] border border-[#272733] rounded-2xl w-full max-w-2xl overflow-hidden shadow-2xl flex flex-col max-h-[85vh]"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Header */}
        <div className="px-6 py-4 border-b border-[#22222C] flex items-center justify-between flex-shrink-0 bg-[#16161D]">
          <div className="flex items-center gap-2.5">
            <div
              className="w-8 h-8 rounded-lg flex items-center justify-center"
              style={{ background: `${activeAccent.hex}20` }}
            >
              <Keyboard size={18} style={{ color: activeAccent.hex }} />
            </div>
            <div>
              <h2 className="text-sm font-bold text-white leading-tight">Keyboard Shortcuts</h2>
              <p className="text-[11px] text-gray-400">Control Harmonix Desktop entirely without a mouse</p>
            </div>
          </div>
          <button
            onClick={onClose}
            className="p-1.5 rounded-lg text-gray-400 hover:text-white hover:bg-[#23232E] transition-colors cursor-pointer"
            title="Close (Esc)"
          >
            <X size={18} />
          </button>
        </div>

        {/* Content list */}
        <div className="p-6 overflow-y-auto space-y-6">
          {SHORTCUT_GROUPS.map((group) => (
            <div key={group.title}>
              <h3 className="text-[11px] font-bold text-gray-400 uppercase tracking-wider mb-2.5">
                {group.title}
              </h3>
              <div className="bg-[#101015] border border-[#20202B] rounded-xl divide-y divide-[#1B1B24] overflow-hidden">
                {group.shortcuts.map((item, idx) => (
                  <div
                    key={idx}
                    className="px-4 py-2.5 flex items-center justify-between text-xs hover:bg-[#161620] transition-colors"
                  >
                    <span className="text-gray-300 font-medium">{item.label}</span>
                    <div className="flex items-center gap-1.5 flex-shrink-0">
                      {item.keys.map((k, kIdx) => (
                        <kbd
                          key={kIdx}
                          className="px-2 py-0.5 rounded bg-[#1D1D28] border border-[#2D2D3E] text-[11px] font-mono text-gray-200 shadow-sm"
                        >
                          {k}
                        </kbd>
                      ))}
                    </div>
                  </div>
                ))}
              </div>
            </div>
          ))}
        </div>

        {/* Footer */}
        <div className="px-6 py-3 bg-[#111116] border-t border-[#1F1F2A] flex items-center justify-between text-[11px] text-gray-500 flex-shrink-0">
          <span>Shortcuts work automatically while not typing in input fields.</span>
          <kbd className="px-1.5 py-0.5 bg-[#1B1B24] rounded text-[10px] text-gray-400 font-mono">
            Press ? anytime
          </kbd>
        </div>
      </div>
    </div>
  );
}
