import React, { useState, useEffect } from 'react';
import { Play, Music } from 'lucide-react';
import { useTheme } from '../context/ThemeContext';

const CARD_GRADIENTS = [
  'from-purple-900/80 via-indigo-950 to-[#121218]',
  'from-rose-900/80 via-pink-950 to-[#121218]',
  'from-amber-900/80 via-orange-950 to-[#121218]',
  'from-emerald-900/80 via-teal-950 to-[#121218]',
  'from-blue-900/80 via-cyan-950 to-[#121218]',
  'from-red-900/80 via-zinc-950 to-[#121218]',
];

function getHashGradient(str = '') {
  let hash = 0;
  for (let i = 0; i < str.length; i++) {
    hash = (hash << 5) - hash + str.charCodeAt(i);
    hash |= 0;
  }
  return CARD_GRADIENTS[Math.abs(hash) % CARD_GRADIENTS.length];
}

export default function ShelfCard({
  title,
  subtitle,
  imageUrl,
  onClick,
  onPlay,
  aspectRatio = 'square', // 'square' | 'video'
}) {
  const { activeAccent } = useTheme();
  const [imgError, setImgError] = useState(false);

  useEffect(() => {
    setImgError(false);
  }, [imageUrl]);

  const gradientClass = getHashGradient(title || '');

  return (
    <div
      onClick={onClick}
      className="group relative bg-[#14141A] hover:bg-[#1C1C24] p-3 rounded-2xl border border-[#22222E] hover:border-[#323244] transition-all duration-200 cursor-pointer flex flex-col select-none flex-shrink-0 w-44 shadow-sm hover:shadow-xl hover:-translate-y-0.5"
    >
      {/* Artwork with floating play button */}
      <div
        className={`relative w-full rounded-xl overflow-hidden bg-[#1E1E26] shadow-md mb-2.5 ${
          aspectRatio === 'video' ? 'aspect-[16/10]' : 'aspect-square'
        }`}
      >
        {imageUrl && !imgError ? (
          <img
            src={imageUrl}
            alt={title}
            onError={() => setImgError(true)}
            className="w-full h-full object-cover group-hover:scale-[1.03] transition-transform duration-300"
            loading="lazy"
          />
        ) : (
          <div className={`w-full h-full bg-gradient-to-br ${gradientClass} flex flex-col items-center justify-center p-3 relative overflow-hidden`}>
            <div className="w-12 h-12 rounded-full bg-white/10 flex items-center justify-center text-white/80 backdrop-blur-sm shadow-inner mb-1">
              <Music size={20} />
            </div>
            <div className="text-[10px] font-black text-white/50 tracking-wider uppercase text-center line-clamp-1 px-1">
              {title}
            </div>
          </div>
        )}

        {/* Floating Play Button */}
        {onPlay && (
          <button
            onClick={(e) => {
              e.stopPropagation();
              onPlay();
            }}
            className="absolute right-2.5 bottom-2.5 w-10 h-10 rounded-full flex items-center justify-center text-white shadow-2xl opacity-0 translate-y-2 group-hover:opacity-100 group-hover:translate-y-0 transition-all duration-200 hover:brightness-110 active:scale-[0.96] cursor-pointer z-10"
            style={{ background: activeAccent.hex }}
            title="Play"
          >
            <Play size={16} fill="white" className="ml-0.5" />
          </button>
        )}
      </div>

      {/* Title & Subtitle */}
      <div className="flex-1 flex flex-col justify-start">
        <h3 className="font-bold text-xs text-white group-hover:text-white truncate" title={title}>
          {title}
        </h3>
        {subtitle && (
          <p className="text-[11px] text-gray-400 truncate mt-0.5" title={subtitle}>
            {subtitle}
          </p>
        )}
      </div>
    </div>
  );
}
