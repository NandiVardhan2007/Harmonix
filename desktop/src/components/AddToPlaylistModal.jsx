import React, { useState } from 'react';
import { X, Plus, Music, Check } from 'lucide-react';
import { StorageService } from '../services/storage';
import { useTheme } from '../context/ThemeContext';

export default function AddToPlaylistModal({ track, onClose }) {
  const { activeAccent } = useTheme();
  const [playlists, setPlaylists] = useState(() => StorageService.getPlaylists());
  const [isCreating, setIsCreating] = useState(false);
  const [newTitle, setNewTitle] = useState('');
  const [addedId, setAddedId] = useState(null);

  const handleAddToPlaylist = (playlistId) => {
    StorageService.addTrackToPlaylist(playlistId, track);
    setAddedId(playlistId);
    setTimeout(() => {
      onClose();
    }, 600);
  };

  const handleCreateAndAdd = (e) => {
    e.preventDefault();
    if (!newTitle.trim()) return;
    const newPl = StorageService.createPlaylist(newTitle.trim());
    StorageService.addTrackToPlaylist(newPl.id, track);
    setPlaylists(StorageService.getPlaylists());
    setAddedId(newPl.id);
    setTimeout(() => {
      onClose();
    }, 600);
  };

  return (
    <div className="fixed inset-0 bg-black/80 backdrop-blur-md flex items-center justify-center z-50 p-4 select-none animate-in fade-in duration-150">
      <div className="bg-[#18181E] border border-[#2E2E3C] rounded-2xl w-full max-w-sm overflow-hidden shadow-2xl flex flex-col">
        {/* Header */}
        <div className="px-5 py-4 border-b border-[#262632] flex items-center justify-between">
          <div className="font-bold text-sm text-white">Add to Playlist</div>
          <button
            onClick={onClose}
            className="p-1 rounded-lg text-gray-400 hover:text-white hover:bg-[#252530]"
          >
            <X size={18} />
          </button>
        </div>

        {/* Track Preview */}
        <div className="px-5 py-3 bg-[#131317] border-b border-[#262632] flex items-center gap-3">
          <div className="w-9 h-9 rounded-md overflow-hidden bg-black/40 flex-shrink-0">
            {track.imageUrl ? (
              <img src={track.imageUrl} alt="" className="w-full h-full object-cover" />
            ) : (
              <div className="w-full h-full flex items-center justify-center text-gray-500">
                <Music size={14} />
              </div>
            )}
          </div>
          <div className="truncate">
            <div className="font-bold text-xs text-white truncate">{track.title}</div>
            <div className="text-[11px] text-gray-400 truncate">{track.artist}</div>
          </div>
        </div>

        {/* Playlists list */}
        <div className="p-3 max-h-60 overflow-y-auto space-y-1">
          {playlists.length === 0 && !isCreating && (
            <div className="py-6 text-center text-xs text-gray-500">
              No playlists found. Create your first one below!
            </div>
          )}

          {playlists.map((pl) => {
            const alreadyHasTrack = pl.tracks?.some((t) => t.id === track.id);
            const isJustAdded = addedId === pl.id;

            return (
              <button
                key={pl.id}
                disabled={alreadyHasTrack}
                onClick={() => handleAddToPlaylist(pl.id)}
                className={`w-full px-3.5 py-2.5 rounded-xl text-left text-xs font-medium flex items-center justify-between transition-colors ${
                  alreadyHasTrack
                    ? 'opacity-40 cursor-not-allowed text-gray-500'
                    : 'text-gray-200 hover:text-white hover:bg-[#242430]'
                }`}
              >
                <div className="flex items-center gap-2.5 truncate">
                  <Music size={15} className="text-gray-400 flex-shrink-0" />
                  <span className="truncate">{pl.name}</span>
                </div>

                {isJustAdded ? (
                  <Check size={16} className="text-emerald-400" />
                ) : alreadyHasTrack ? (
                  <span className="text-[10px] text-gray-500 font-mono">Added</span>
                ) : (
                  <span className="text-[10px] text-gray-400 font-mono">{pl.tracks?.length || 0}</span>
                )}
              </button>
            );
          })}
        </div>

        {/* Create New Playlist Option */}
        <div className="p-3 border-t border-[#262632] bg-[#141418]">
          {isCreating ? (
            <form onSubmit={handleCreateAndAdd} className="flex items-center gap-2">
              <input
                type="text"
                autoFocus
                value={newTitle}
                onChange={(e) => setNewTitle(e.target.value)}
                placeholder="New playlist name..."
                className="flex-1 bg-[#202028] border border-[#333342] rounded-lg px-3 py-1.5 text-xs text-white outline-none focus:border-red-500"
              />
              <button
                type="submit"
                className="px-3 py-1.5 rounded-lg text-xs font-bold text-white shadow"
                style={{ background: activeAccent.hex }}
              >
                Create
              </button>
            </form>
          ) : (
            <button
              onClick={() => setIsCreating(true)}
              className="w-full py-2 flex items-center justify-center gap-2 text-xs font-bold text-gray-300 hover:text-white transition-colors"
            >
              <Plus size={16} style={{ color: activeAccent.hex }} />
              <span>New Playlist</span>
            </button>
          )}
        </div>
      </div>
    </div>
  );
}
