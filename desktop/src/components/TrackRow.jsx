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
        className={`group flex items-center justify-between px-3 py-2 rounded-lg transition-colors cursor-pointer select-none text-xs relative ${
          isCurrent ? 'bg-white/[0.08]' : 'hover:bg-white/[0.05]'
        }`}
      >
        {/* Index or Equalizer visualizer */}
        <div className="w-6 flex items-center justify-center flex-shrink-0 text-white/40 font-mono text-[11px]">
          {isCurrent && isPlaying ? (
            <div className="flex items-end gap-[1.5px] h-3">
              <div className="w-[2px] eq-bar-1 rounded-full" style={{ background: activeAccent.hex }} />
              <div className="w-[2px] eq-bar-2 rounded-full" style={{ background: activeAccent.hex }} />
              <div className="w-[2px] eq-bar-3 rounded-full" style={{ background: activeAccent.hex }} />
            </div>
          ) : (
            <>
              <span className="group-hover:hidden">{index !== undefined ? index + 1 : ''}</span>
              <Play size={12} fill="white" strokeWidth={0} className="hidden group-hover:block text-white ml-0.5" />
            </>
          )}
        </div>

        {/* Track Artwork & Info */}
        <div className="flex items-center gap-3 flex-1 min-w-0 pr-4 ml-1">
          <div className="w-9 h-9 rounded-md overflow-hidden bg-white/[0.06] border border-white/[0.06] flex-shrink-0 relative shadow-xs">
            {track.imageUrl ? (
              <img src={track.imageUrl} alt="" className="w-full h-full object-cover" />
            ) : (
              <div className="w-full h-full flex items-center justify-center text-white/40">
                <Music size={14} />
              </div>
            )}
          </div>

          <div className="truncate">
            <div
              className={`font-medium truncate ${
                isCurrent ? 'text-white font-semibold' : 'text-white/90 group-hover:text-white'
              }`}
              style={{ color: isCurrent ? activeAccent.hex : undefined }}
            >
              {track.title}
            </div>
            <div className="text-[11px] text-white/50 truncate mt-0.5">{track.artist}</div>
          </div>
        </div>

        {/* Album Name (Desktop) */}
        <div className="hidden md:block w-1/4 text-white/50 truncate pr-4 text-[12px]">
          {track.album || ''}
        </div>

        {/* Actions & Duration */}
        <div className="flex items-center gap-2.5 flex-shrink-0">
          <button
            onClick={handleLike}
            className={`p-1 rounded-full transition-all cursor-pointer ${
              isLiked ? 'opacity-100' : 'opacity-0 group-hover:opacity-100 text-white/40 hover:text-white'
            }`}
            title="Like"
          >
            <Heart
              size={14}
              style={{
                color: isLiked ? activeAccent.hex : undefined,
                fill: isLiked ? activeAccent.hex : 'transparent',
              }}
            />
          </button>

          <span className="text-white/40 font-mono text-[11px] w-10 text-right tabular-nums">
            {formatDuration(track.durationMs)}
          </span>

          {/* More options menu */}
          <div className="relative">
            <button
              onClick={(e) => {
                e.stopPropagation();
                setShowMenu(!showMenu);
              }}
              className="p-1 rounded-md text-white/40 opacity-0 group-hover:opacity-100 hover:text-white hover:bg-white/[0.08] transition-all cursor-pointer"
            >
              <MoreVertical size={14} />
            </button>

            {showMenu && (
              <div
                onClick={(e) => e.stopPropagation()}
                className="absolute right-0 top-7 w-48 apple-glass-modal rounded-xl shadow-2xl py-1 z-50 animate-in fade-in zoom-in-95 duration-150"
              >
                <button
                  onClick={(e) => {
                    e.stopPropagation();
                    setShowMenu(false);
                    setShowAddToPlaylist(true);
                  }}
                  className="w-full px-3 py-1.5 text-left text-xs text-white/80 hover:text-white hover:bg-white/[0.10] flex items-center gap-2.5 cursor-pointer"
                >
                  <Music size={13} style={{ color: activeAccent.hex }} />
                  <span>Add to Playlist...</span>
                </button>

                <button
                  onClick={handlePlayNext}
                  className="w-full px-3 py-1.5 text-left text-xs text-white/80 hover:text-white hover:bg-white/[0.10] flex items-center gap-2.5 cursor-pointer"
                >
                  <ListStart size={13} />
                  <span>Play Next</span>
                </button>

                <button
                  onClick={handleAddToQueue}
                  className="w-full px-3 py-1.5 text-left text-xs text-white/80 hover:text-white hover:bg-white/[0.10] flex items-center gap-2.5 cursor-pointer"
                >
                  <ListPlus size={13} />
                  <span>Add to Queue</span>
                </button>

                <button
                  onClick={handleDownload}
                  className="w-full px-3 py-1.5 text-left text-xs text-white/80 hover:text-white hover:bg-white/[0.10] flex items-center gap-2.5 cursor-pointer"
                >
                  <Download size={13} />
                  <span>Download Audio</span>
                </button>

                <div className="h-[1px] bg-white/[0.08] my-1" />

                <button
                  onClick={handleShare}
                  className="w-full px-3 py-1.5 text-left text-xs text-white/80 hover:text-white hover:bg-white/[0.10] flex items-center gap-2.5 cursor-pointer"
                >
                  <Share2 size={13} />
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
