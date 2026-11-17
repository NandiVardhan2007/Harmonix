import React from 'react';
import { X, Trash2, Play, Music, Sparkles } from 'lucide-react';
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
    <div className="w-80 bg-[#16161A]/95 backdrop-blur-2xl border-l border-[#262632] flex flex-col h-full flex-shrink-0 z-30 select-none animate-in slide-in-from-right duration-200">
      {/* Header */}
      <div className="h-14 px-4 border-b border-[#262632] flex items-center justify-between">
        <div className="font-bold text-sm text-white flex items-center gap-2">
          <Music size={16} style={{ color: activeAccent.hex }} />
          <span>Play Queue</span>
          <span className="text-xs text-gray-500 font-mono">({queue.length})</span>
        </div>
        <div className="flex items-center gap-1">
          {queue.length > 1 && (
            <button
              onClick={clearQueue}
              className="p-1.5 rounded-lg text-gray-400 hover:text-white hover:bg-[#252530] transition-colors cursor-pointer"
              title="Clear Queue"
            >
              <Trash2 size={16} />
            </button>
          )}
          <button
            onClick={onClose}
            className="p-1.5 rounded-lg text-gray-400 hover:text-white hover:bg-[#252530] transition-colors cursor-pointer"
          >
            <X size={16} />
          </button>
        </div>
      </div>

      <div className="flex-1 overflow-y-auto p-4 space-y-6">
        {/* Now Playing Section */}
        {currentTrack && (
          <div>
            <div className="text-[11px] font-semibold text-gray-500 uppercase tracking-wider mb-2">
              Now Playing
            </div>
            <div className="flex items-center gap-3 p-2.5 rounded-xl bg-[#22222B] border border-[#2E2E3A] shadow-sm">
              <div className="w-10 h-10 rounded-lg overflow-hidden flex-shrink-0 bg-black/40 relative">
                {currentTrack.imageUrl ? (
                  <img
                    src={currentTrack.imageUrl}
                    alt=""
                    className="w-full h-full object-cover"
                  />
                ) : (
                  <div className="w-full h-full flex items-center justify-center text-gray-500">
                    <Music size={14} />
                  </div>
                )}
                {isPlaying && (
                  <div className="absolute inset-0 bg-black/40 flex items-center justify-center gap-0.5">
                    <div className="w-0.5 bg-white eq-bar-1" />
                    <div className="w-0.5 bg-white eq-bar-2" />
                    <div className="w-0.5 bg-white eq-bar-3" />
                  </div>
                )}
              </div>
              <div className="truncate flex-1">
                <div className="font-semibold text-xs text-white truncate" style={{ color: activeAccent.hex }}>
                  {currentTrack.title}
                </div>
                <div className="text-[11px] text-gray-400 truncate">{currentTrack.artist}</div>
              </div>
            </div>
          </div>
        )}

        {/* Next Up Section */}
        <div>
          <div className="flex items-center justify-between mb-2">
            <span className="text-[11px] font-semibold text-gray-500 uppercase tracking-wider">
              Next In Queue
            </span>
            <div className="flex items-center gap-1 text-[10px] text-emerald-400 font-medium">
              <Sparkles size={11} />
              <span>Autoplay Enabled</span>
            </div>
          </div>

          {upNextTracks.length === 0 ? (
            <div className="py-8 text-center text-xs text-gray-500">
              Queue is empty. Similar songs will autoplay automatically when this track ends!
            </div>
          ) : (
            <div className="space-y-1">
              {upNextTracks.map((track, i) => {
                const realIndex = currentIndex + 1 + i;
                return (
                  <div
                    key={`${track.id}_${realIndex}`}
                    className="group flex items-center justify-between p-2 rounded-lg hover:bg-[#1E1E26] transition-colors"
                  >
                    <div
                      onClick={() => playQueue(queue, realIndex)}
                      className="flex items-center gap-2.5 truncate flex-1 cursor-pointer"
                    >
                      <div className="w-8 h-8 rounded overflow-hidden flex-shrink-0 bg-black/40">
                        {track.imageUrl ? (
                          <img src={track.imageUrl} alt="" className="w-full h-full object-cover" />
                        ) : (
                          <div className="w-full h-full flex items-center justify-center text-gray-500">
                            <Music size={12} />
                          </div>
                        )}
                      </div>
                      <div className="truncate">
                        <div className="text-xs text-gray-200 group-hover:text-white truncate font-medium">
                          {track.title}
                        </div>
                        <div className="text-[10px] text-gray-500 truncate">{track.artist}</div>
                      </div>
                    </div>

                    <button
                      onClick={() => removeFromQueue(realIndex)}
                      className="opacity-0 group-hover:opacity-100 p-1.5 text-gray-500 hover:text-red-400 transition-opacity cursor-pointer"
                      title="Remove"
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
