import React from 'react';
import { X, Trash2, Music, Sparkles } from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';
import { useTheme } from '../context/ThemeContext';

export default function QueueModal({ onClose }) {
  const {
    currentTrack,
    queue,
    currentIndex,
    playQueue,
    removeFromQueue,
    clearQueue,
    isPlaying,
  } = usePlayer();
  const { activeAccent } = useTheme();

  const upNextTracks = queue.slice(currentIndex + 1);

  return (
    <div className="w-80 lg:w-96 apple-glass-sidebar border-l border-white/[0.08] flex flex-col h-full flex-shrink-0 z-30 select-none animate-in slide-in-from-right duration-200">
      {/* Header */}
      <div className="h-13 px-4 border-b border-white/[0.06] flex items-center justify-between">
        <div className="font-semibold text-sm text-white flex items-center gap-2">
          <span>Playing Next</span>
          <span className="text-xs text-white/40 font-mono">({queue.length})</span>
        </div>
        <div className="flex items-center gap-1">
          {queue.length > 1 && (
            <button
              onClick={clearQueue}
              className="p-1.5 rounded-lg text-white/50 hover:text-white hover:bg-white/[0.08] transition-colors cursor-pointer"
              title="Clear Queue"
            >
              <Trash2 size={15} />
            </button>
          )}
          <button
            onClick={onClose}
            className="p-1.5 rounded-lg text-white/50 hover:text-white hover:bg-white/[0.08] transition-colors cursor-pointer"
          >
            <X size={15} />
          </button>
        </div>
      </div>

      <div className="flex-1 overflow-y-auto p-4 space-y-5 scrollbar-none">
        {/* Now Playing Section */}
        {currentTrack && (
          <div>
            <div className="text-[11px] font-semibold text-white/40 uppercase tracking-wider mb-2">
              Now Playing
            </div>
            <div className="flex items-center gap-3 p-2.5 rounded-xl bg-white/[0.06] border border-white/[0.08] shadow-xs">
              <div className="w-10 h-10 rounded-lg overflow-hidden flex-shrink-0 bg-white/10 relative shadow-xs">
                {currentTrack.imageUrl ? (
                  <img
                    src={currentTrack.imageUrl}
                    alt=""
                    className="w-full h-full object-cover"
                  />
                ) : (
                  <div className="w-full h-full flex items-center justify-center text-white/40">
                    <Music size={14} />
                  </div>
                )}
                {isPlaying && (
                  <div className="absolute inset-0 bg-black/40 flex items-center justify-center gap-[1.5px]">
                    <div className="w-[2px] bg-white eq-bar-1 rounded-full" />
                    <div className="w-[2px] bg-white eq-bar-2 rounded-full" />
                    <div className="w-[2px] bg-white eq-bar-3 rounded-full" />
                  </div>
                )}
              </div>
              <div className="truncate flex-1">
                <div className="font-semibold text-xs text-white truncate" style={{ color: activeAccent.hex }}>
                  {currentTrack.title}
                </div>
                <div className="text-[11px] text-white/50 truncate mt-0.5">{currentTrack.artist}</div>
              </div>
            </div>
          </div>
        )}

        {/* Next Up Section */}
        <div>
          <div className="flex items-center justify-between mb-2">
            <span className="text-[11px] font-semibold text-white/40 uppercase tracking-wider">
              Next Up
            </span>
            <div className="flex items-center gap-1 text-[11px] text-white/40 font-medium">
              <Sparkles size={11} style={{ color: activeAccent.hex }} />
              <span>Autoplay on</span>
            </div>
          </div>

          {upNextTracks.length === 0 ? (
            <div className="py-8 text-center text-xs text-white/40">
              Queue is empty. Similar songs will autoplay automatically when this track ends.
            </div>
          ) : (
            <div className="space-y-1">
              {upNextTracks.map((track, i) => {
                const queueIdx = currentIndex + 1 + i;
                return (
                  <div
                    key={track.id || i}
                    onClick={() => playQueue(queue, queueIdx)}
                    className="group flex items-center justify-between p-2 rounded-lg hover:bg-white/[0.06] transition-colors cursor-pointer select-none"
                  >
                    <div className="flex items-center gap-2.5 truncate flex-1 min-w-0 pr-2">
                      <div className="w-8 h-8 rounded-md overflow-hidden bg-white/10 flex-shrink-0 shadow-xs">
                        {track.imageUrl ? (
                          <img src={track.imageUrl} alt="" className="w-full h-full object-cover" />
                        ) : (
                          <div className="w-full h-full flex items-center justify-center text-white/40">
                            <Music size={12} />
                          </div>
                        )}
                      </div>
                      <div className="truncate">
                        <div className="font-medium text-xs text-white/90 group-hover:text-white truncate">
                          {track.title}
                        </div>
                        <div className="text-[11px] text-white/40 truncate">{track.artist}</div>
                      </div>
                    </div>

                    <button
                      onClick={(e) => {
                        e.stopPropagation();
                        removeFromQueue(queueIdx);
                      }}
                      className="p-1 rounded-md text-white/40 opacity-0 group-hover:opacity-100 hover:text-white hover:bg-white/[0.10] transition-all cursor-pointer"
                      title="Remove from queue"
                    >
                      <X size={14} />
                    </button>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
