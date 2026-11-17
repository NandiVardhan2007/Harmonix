import React, { useState } from 'react';
import {
  Play,
  Pause,
  Heart,
  MoreVertical,
  Download,
  ListPlus,
  Music,
  Share2,
  ListStart,
} from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';
import { useTheme } from '../context/ThemeContext';
import { StorageService } from '../services/storage';
import AddToPlaylistModal from './AddToPlaylistModal';

function formatDuration(ms) {
  if (!ms) return '--:--';
  const sec = Math.floor(ms / 1000);
  const m = Math.floor(sec / 60);
  const s = sec % 60;
  return `${m}:${s < 10 ? '0' : ''}${s}`;
}

export default function TrackRow({ track, index, onPlay, isQueueList = false }) {
  const { currentTrack, isPlaying, togglePlay, playNext, addToQueue } = usePlayer();
  const { activeAccent } = useTheme();

  const [isLiked, setIsLiked] = useState(() => StorageService.isLiked(track?.id));
  const [showMenu, setShowMenu] = useState(false);
  const [showAddToPlaylist, setShowAddToPlaylist] = useState(false);

  if (!track) return null;

  const isCurrent = currentTrack && currentTrack.id === track.id;

  const handleRowClick = () => {
    if (isCurrent) {
      togglePlay();
    } else if (onPlay) {
      onPlay();
    }
  };

  const handleLike = (e) => {
    e.stopPropagation();
    const nextState = StorageService.toggleLike(track);
    setIsLiked(nextState);
  };

  const handleDownload = async (e) => {
    e.stopPropagation();
    setShowMenu(false);
    if (window.harmonixDesktop?.downloadTrack) {
      const res = await window.harmonixDesktop.downloadTrack({ track });
      if (res.success) {
        StorageService.recordDownload(track, res.path);
      }
    }
  };

  const handlePlayNext = (e) => {
    e.stopPropagation();
    setShowMenu(false);
    playNext(track);
  };

  const handleAddToQueue = (e) => {
    e.stopPropagation();
    setShowMenu(false);
    addToQueue(track);
  };

  const handleShare = (e) => {
    e.stopPropagation();
    setShowMenu(false);
    navigator.clipboard.writeText(`${track.title} by ${track.artist} (Harmonix Music)`);
  };

  return (
    <>
      <div
        onClick={handleRowClick}
        className={`group flex items-center justify-between px-3.5 py-2 rounded-lg hover:bg-[#202028] transition-colors cursor-pointer select-none text-xs relative ${
          isCurrent ? 'bg-[#1C1C24]' : ''
        }`}
      >
        {/* Index or Equalizer visualizer */}
        <div className="w-7 flex items-center justify-center flex-shrink-0 text-gray-500 font-mono">
          {isCurrent && isPlaying ? (
            <div className="flex items-center gap-0.5">
              <div className="w-0.5 bg-red-500 eq-bar-1" style={{ background: activeAccent.hex }} />
              <div className="w-0.5 bg-red-500 eq-bar-2" style={{ background: activeAccent.hex }} />
              <div className="w-0.5 bg-red-500 eq-bar-3" style={{ background: activeAccent.hex }} />
            </div>
          ) : (
            <>
              <span className="group-hover:hidden">{index !== undefined ? index + 1 : ''}</span>
              <Play size={13} className="hidden group-hover:block text-white ml-0.5" fill="white" />
            </>
          )}
        </div>

        {/* Track Artwork & Info */}
        <div className="flex items-center gap-3 flex-1 min-w-0 pr-4">
          <div className="w-10 h-10 rounded-md overflow-hidden bg-[#24242E] flex-shrink-0 relative">
            {track.imageUrl ? (
              <img src={track.imageUrl} alt="" className="w-full h-full object-cover" />
            ) : (
              <div className="w-full h-full flex items-center justify-center text-gray-500">
                <Music size={14} />
              </div>
            )}
          </div>

          <div className="truncate">
            <div
              className={`font-semibold truncate ${
                isCurrent ? 'text-white' : 'text-gray-200 group-hover:text-white'
              }`}
              style={{ color: isCurrent ? activeAccent.hex : undefined }}
            >
              {track.title}
            </div>
            <div className="text-[11px] text-gray-400 truncate mt-0.5">{track.artist}</div>
          </div>
        </div>

        {/* Album name (desktop only) */}
        <div className="hidden md:block w-1/4 text-gray-400 truncate pr-4 text-[11px]">
          {track.album || ''}
        </div>

        {/* Actions & Duration */}
        <div className="flex items-center gap-3 flex-shrink-0">
          <button
            onClick={handleLike}
            className={`p-1.5 rounded-full transition-colors cursor-pointer ${
              isLiked ? 'text-red-500' : 'text-transparent group-hover:text-gray-400 hover:text-white'
            }`}
            title="Save to Liked Songs"
          >
            <Heart
              size={15}
              style={{
                color: isLiked ? activeAccent.hex : undefined,
                fill: isLiked ? activeAccent.hex : 'transparent',
              }}
            />
          </button>

          <span className="text-gray-500 font-mono text-[11px] w-10 text-right">
            {formatDuration(track.durationMs)}
          </span>

          {/* More options button */}
          <div className="relative">
            <button
              onClick={(e) => {
                e.stopPropagation();
                setShowMenu(!showMenu);
              }}
              className="p-1 rounded text-transparent group-hover:text-gray-400 hover:text-white transition-colors cursor-pointer"
            >
              <MoreVertical size={15} />
            </button>

            {showMenu && (
              <div
                onClick={(e) => e.stopPropagation()}
                className="absolute right-0 top-6 w-48 bg-[#1E1E26] border border-[#2E2E3A] rounded-xl shadow-2xl py-1 z-50 animate-in fade-in zoom-in-95"
              >
                <button
                  onClick={(e) => {
                    e.stopPropagation();
                    setShowMenu(false);
                    setShowAddToPlaylist(true);
                  }}
                  className="w-full px-3 py-2 text-left text-xs text-gray-300 hover:text-white hover:bg-[#282834] flex items-center gap-2.5 cursor-pointer"
                >
                  <Music size={14} style={{ color: activeAccent.hex }} />
                  <span>Add to Playlist...</span>
                </button>

                <button
                  onClick={handlePlayNext}
                  className="w-full px-3 py-2 text-left text-xs text-gray-300 hover:text-white hover:bg-[#282834] flex items-center gap-2.5 cursor-pointer"
                >
                  <ListStart size={14} />
                  <span>Play Next</span>
                </button>

                <button
                  onClick={handleAddToQueue}
                  className="w-full px-3 py-2 text-left text-xs text-gray-300 hover:text-white hover:bg-[#282834] flex items-center gap-2.5 cursor-pointer"
                >
                  <ListPlus size={14} />
                  <span>Add to Queue</span>
                </button>

                <button
                  onClick={handleDownload}
                  className="w-full px-3 py-2 text-left text-xs text-gray-300 hover:text-white hover:bg-[#282834] flex items-center gap-2.5 cursor-pointer"
                >
                  <Download size={14} />
                  <span>Download Audio + LRC</span>
                </button>

                <div className="h-[1px] bg-[#2A2A38] my-1" />

                <button
                  onClick={handleShare}
                  className="w-full px-3 py-2 text-left text-xs text-gray-300 hover:text-white hover:bg-[#282834] flex items-center gap-2.5 cursor-pointer"
                >
                  <Share2 size={14} />
                  <span>Copy Song Info</span>
                </button>
              </div>
            )}
          </div>
        </div>
      </div>

      {showAddToPlaylist && (
        <AddToPlaylistModal
          track={track}
          onClose={() => setShowAddToPlaylist(false)}
        />
      )}
    </>
  );
}
