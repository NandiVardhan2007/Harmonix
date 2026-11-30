import React, { useState, useEffect } from 'react';
import { Play, Music } from 'lucide-react';
import { useTheme } from '../context/ThemeContext';

const CARD_GRADIENTS = [
  'from-purple-900/60 via-indigo-950/80 to-[#18181C]',
  'from-rose-900/60 via-pink-950/80 to-[#18181C]',
  'from-amber-900/60 via-orange-950/80 to-[#18181C]',
  'from-emerald-900/60 via-teal-950/80 to-[#18181C]',
  'from-blue-900/60 via-cyan-950/80 to-[#18181C]',
  'from-red-900/60 via-zinc-900/80 to-[#18181C]',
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
  layout = 'shelf', // 'shelf' keeps a fixed width; 'grid' fills its responsive column.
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
      className={`group relative p-2.5 rounded-2xl transition-all duration-200 cursor-pointer flex flex-col select-none hover:bg-white/[0.04] ${layout === 'grid' ? 'min-w-0 w-full' : 'flex-shrink-0 w-44'}`}
    >
      {/* Artwork with floating play button */}
      <div
        className={`relative w-full rounded-xl overflow-hidden bg-white/[0.04] border border-white/[0.08] shadow-sm group-hover:shadow-lg transition-all duration-300 mb-2.5 ${
          aspectRatio === 'video' ? 'aspect-[16/10]' : 'aspect-square'
        }`}
      >
        {imageUrl && !imgError ? (
          <img
            src={imageUrl}
            alt={title}
            onError={() => setImgError(true)}
            className="w-full h-full object-cover group-hover:scale-[1.03] transition-transform duration-300 ease-out"
            loading="lazy"
          />
        ) : (
          <div className={`w-full h-full bg-gradient-to-br ${gradientClass} flex flex-col items-center justify-center p-3 relative overflow-hidden`}>
            <div className="w-11 h-11 rounded-full bg-white/10 flex items-center justify-center text-white/80 backdrop-blur-md shadow-xs mb-1">
              <Music size={18} />
            </div>
            <div className="text-[10px] font-semibold text-white/40 tracking-wider uppercase text-center line-clamp-1 px-1">
              {title}
            </div>
          </div>
        )}

        {/* Floating Apple-style Play Button */}
        {onPlay && (
          <button
            onClick={(e) => {
              e.stopPropagation();
              onPlay();
            }}
            className="absolute right-2.5 bottom-2.5 w-10 h-10 rounded-full flex items-center justify-center text-white shadow-xl opacity-0 translate-y-1.5 group-hover:opacity-100 group-hover:translate-y-0 transition-all duration-200 hover:scale-105 active:scale-95 cursor-pointer z-10"
            style={{ background: activeAccent.hex }}
            title="Play"
          >
            <Play size={15} fill="white" strokeWidth={0} className="ml-0.5" />
          </button>
        )}
      </div>

      {/* Title & Subtitle */}
      <div className="flex-1 flex flex-col justify-start px-0.5">
        <h3 className="font-medium text-[13px] text-white/95 group-hover:text-white truncate" title={title}>
          {title}
        </h3>
        {subtitle && (
          <p className="text-[12px] text-white/50 truncate mt-0.5" title={subtitle}>
            {subtitle}
          </p>
        )}
      </div>
    </div>
  );
}
