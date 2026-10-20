import React, { useState } from 'react';
import { X, Copy, Check, Download } from 'lucide-react';
import { useTheme } from '../context/ThemeContext';

const CARD_THEMES = [
  { name: 'Harmonix Red', bg: 'from-red-600 via-rose-700 to-black' },
  { name: 'Emerald Forest', bg: 'from-emerald-600 via-teal-800 to-black' },
  { name: 'Midnight Purple', bg: 'from-purple-600 via-indigo-900 to-black' },
  { name: 'Ocean Cyan', bg: 'from-cyan-600 via-blue-900 to-black' },
  { name: 'Sunset Amber', bg: 'from-amber-600 via-orange-800 to-black' },
  { name: 'Pure Obsidian', bg: 'from-neutral-800 via-neutral-900 to-black' },
];

export default function LyricsQuoteCardModal({ track, lines, onClose }) {
  const { activeAccent } = useTheme();
  const [selectedTheme, setSelectedTheme] = useState(CARD_THEMES[0]);
  const [copied, setCopied] = useState(false);

  const fullQuoteText = lines.join('\n');

  const handleCopy = () => {
    navigator.clipboard.writeText(`"${fullQuoteText}"\n\n— ${track.title} by ${track.artist} (Harmonix Music)`);
    setCopied(true);
    setTimeout(() => setCopied(false), 2000);
  };

  return (
    <div className="fixed inset-0 bg-black/80 backdrop-blur-md flex items-center justify-center z-50 p-4 select-none animate-in fade-in duration-150">
      <div className="bg-[#18181E] border border-[#2E2E3C] rounded-2xl w-full max-w-md overflow-hidden shadow-2xl flex flex-col">
        {/* Header */}
        <div className="px-5 py-4 border-b border-[#262632] flex items-center justify-between">
          <div className="font-bold text-sm text-white">Share Lyric Card</div>
          <button
            onClick={onClose}
            className="p-1 rounded-lg text-gray-400 hover:text-white hover:bg-[#252530]"
          >
            <X size={18} />
          </button>
        </div>

        {/* Card Preview */}
        <div className="p-6 flex justify-center">
          <div
            className={`w-full aspect-[4/5] rounded-2xl p-6 bg-gradient-to-br ${selectedTheme.bg} flex flex-col justify-between shadow-2xl relative overflow-hidden`}
          >
            {/* Ambient artwork shadow */}
            {track.imageUrl && (
              <img
                src={track.imageUrl}
                alt=""
                className="absolute -right-12 -bottom-12 w-48 h-48 rounded-full opacity-15 blur-2xl pointer-events-none"
              />
            )}

            {/* Harmonix Branding watermark */}
            <div className="flex items-center gap-2">
              <div
                className="w-5 h-5 rounded-full flex items-center justify-center font-black text-[10px] text-white"
                style={{ background: activeAccent.hex }}
              >
                H
              </div>
              <span className="font-bold text-xs tracking-wider text-white/90">HARMONIX</span>
            </div>

            {/* Lyric Quote */}
            <div className="my-auto py-4">
              <div className="text-white text-xl font-bold leading-relaxed tracking-tight whitespace-pre-line drop-shadow-md">
                "{fullQuoteText}"
              </div>
            </div>

            {/* Song Meta Footer */}
            <div className="flex items-center gap-3 pt-4 border-t border-white/20">
              {track.imageUrl && (
                <img
                  src={track.imageUrl}
                  alt={track.title}
                  className="w-10 h-10 rounded-lg object-cover shadow"
                />
              )}
              <div className="truncate">
                <div className="font-bold text-sm text-white truncate">{track.title}</div>
                <div className="text-xs text-white/70 truncate">{track.artist}</div>
              </div>
            </div>
          </div>
        </div>

        {/* Theme Picker */}
        <div className="px-6 pb-4">
          <div className="text-xs text-gray-400 font-medium mb-2">Palette</div>
          <div className="flex items-center gap-2">
            {CARD_THEMES.map((th, i) => (
              <button
                key={i}
                onClick={() => setSelectedTheme(th)}
                className={`w-7 h-7 rounded-full bg-gradient-to-br ${th.bg} border-2 transition-transform ${
                  selectedTheme.name === th.name ? 'border-white scale-110' : 'border-transparent hover:scale-105'
                }`}
                title={th.name}
              />
            ))}
          </div>
        </div>

        {/* Action Buttons */}
        <div className="p-4 bg-[#141418] border-t border-[#262632] flex items-center justify-end gap-3">
          <button
            onClick={onClose}
            className="px-4 py-2 rounded-lg text-xs font-semibold text-gray-400 hover:text-white hover:bg-[#202028]"
          >
            Cancel
          </button>
          <button
            onClick={handleCopy}
            className="flex items-center gap-2 px-5 py-2 rounded-lg text-xs font-bold text-white shadow transition-all hover:scale-105 active:scale-95"
            style={{ background: activeAccent.hex }}
          >
            {copied ? <Check size={14} /> : <Copy size={14} />}
            <span>{copied ? 'Copied Quote!' : 'Copy to Clipboard'}</span>
          </button>
        </div>
      </div>
    </div>
  );
}
