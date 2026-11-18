import React from 'react';
import { X, Keyboard } from 'lucide-react';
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
    title: 'Navigation & System',
    shortcuts: [
      { label: 'Focus Search', keys: ['/', '⌘F'] },
      { label: 'Navigate Back / Forward', keys: ['Alt + ←', 'Alt + →'] },
      { label: 'Switch Tab (1-8)', keys: ['1', '...', '8'] },
      { label: 'Keyboard Shortcuts Help', keys: ['?'] },
      { label: 'Close Active View', keys: ['Esc'] },
    ],
  },
];

export default function KeyboardShortcutsModal({ onClose }) {
  const { activeAccent } = useTheme();

  return (
    <div
      className="fixed inset-0 bg-black/60 backdrop-blur-xl flex items-center justify-center z-50 p-4 select-none animate-in fade-in duration-150"
      onClick={onClose}
    >
      <div
        className="apple-glass-modal rounded-2xl w-full max-w-2xl overflow-hidden shadow-2xl flex flex-col max-h-[85vh]"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Header */}
        <div className="px-6 py-4 border-b border-white/[0.06] flex items-center justify-between flex-shrink-0">
          <div className="flex items-center gap-2.5">
            <div
              className="w-7 h-7 rounded-lg flex items-center justify-center"
              style={{ background: `${activeAccent.hex}22` }}
            >
              <Keyboard size={16} style={{ color: activeAccent.hex }} />
            </div>
            <div>
              <h2 className="text-sm font-semibold text-white leading-tight">Keyboard Shortcuts</h2>
              <p className="text-[11px] text-white/50">Control Harmonix Desktop with keyboard shortcuts</p>
            </div>
          </div>
          <button
            onClick={onClose}
            className="p-1 rounded-md text-white/40 hover:text-white hover:bg-white/[0.08] transition-colors cursor-pointer"
            title="Close (Esc)"
          >
            <X size={16} />
          </button>
        </div>

        {/* Content list */}
        <div className="p-6 overflow-y-auto space-y-6 scrollbar-none">
          {SHORTCUT_GROUPS.map((group) => (
            <div key={group.title}>
              <h3 className="text-[11px] font-semibold text-white/40 uppercase tracking-wider mb-2">
                {group.title}
              </h3>
              <div className="bg-white/[0.03] border border-white/[0.06] rounded-xl divide-y divide-white/[0.04] overflow-hidden">
                {group.shortcuts.map((item, idx) => (
                  <div
                    key={idx}
                    className="px-3.5 py-2 flex items-center justify-between text-xs hover:bg-white/[0.04] transition-colors"
                  >
                    <span className="text-white/80 font-normal">{item.label}</span>
                    <div className="flex items-center gap-1.5 flex-shrink-0">
                      {item.keys.map((k, kIdx) => (
                        <kbd
                          key={kIdx}
                          className="px-2 py-0.5 rounded bg-white/[0.06] border border-white/[0.08] text-[11px] font-mono text-white/90 shadow-xs"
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
      </div>
    </div>
  );
}
