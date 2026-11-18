import React, { useState, useEffect } from 'react';
import { Play, Shuffle, ChevronLeft, Disc } from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';
import { useTheme } from '../context/ThemeContext';
import { SaavnService } from '../services/saavn';
import TrackRow from '../components/TrackRow';

export default function PlaylistScreen({ playlist, onBack }) {
  const { playQueue } = usePlayer();
  const { activeAccent } = useTheme();

  const [fullPlaylist, setFullPlaylist] = useState(playlist);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    if (playlist.source === 'saavn' && (!playlist.tracks || playlist.tracks.length === 0)) {
      setLoading(true);
      SaavnService.getPlaylistDetails(playlist.id).then((details) => {
        if (details) setFullPlaylist(details);
        setLoading(false);
      });
    } else {
      setFullPlaylist(playlist);
    }
  }, [playlist]);

  const tracks = fullPlaylist?.tracks || [];

  const handlePlayAll = () => {
    if (tracks.length > 0) playQueue(tracks, 0);
  };

  const handleShuffle = () => {
    if (tracks.length > 0) {
      const randomIdx = Math.floor(Math.random() * tracks.length);
      playQueue(tracks, randomIdx);
    }
  };

  return (
    <div className="flex-1 overflow-y-auto px-7 lg:px-9 py-6 pb-28 space-y-6 select-none scrollbar-none">
      {/* Back button */}
      <button
        onClick={onBack}
        className="flex items-center gap-1.5 text-xs font-medium text-white/50 hover:text-white transition-colors cursor-pointer"
      >
        <ChevronLeft size={16} />
        <span>Back</span>
      </button>

      {/* Apple Music Playlist Header */}
      <div className="flex flex-col md:flex-row items-center md:items-end gap-6 pb-6 border-b border-white/[0.06]">
        <div className="w-44 h-44 lg:w-48 lg:h-48 rounded-2xl overflow-hidden shadow-2xl flex-shrink-0 bg-white/[0.04] border border-white/[0.08]">
          {fullPlaylist.imageUrl ? (
            <img src={fullPlaylist.imageUrl} alt={fullPlaylist.title} className="w-full h-full object-cover" />
          ) : (
            <div className="w-full h-full bg-gradient-to-tr from-[#FA2D48]/70 to-indigo-900/80 flex items-center justify-center text-white">
              <Disc size={44} />
            </div>
          )}
        </div>

        <div className="space-y-2 truncate flex-1 text-center md:text-left">
          <div className="text-[10px] font-semibold text-white/50 uppercase tracking-wider">
            {fullPlaylist.source === 'saavn' ? 'Curated Playlist' : 'Playlist'}
          </div>
          <h1 className="text-2xl md:text-3xl lg:text-4xl font-bold text-white tracking-tight truncate">
            {fullPlaylist.title || fullPlaylist.name}
          </h1>
          <p className="text-sm text-white/80 font-medium">
            {fullPlaylist.description || fullPlaylist.subtitle || 'Harmonix Playlist'}
          </p>
          <div className="flex items-center justify-center md:justify-start gap-2 text-xs text-white/40 font-mono">
            <span>{tracks.length} songs</span>
          </div>

          {/* Action Buttons */}
          <div className="flex items-center justify-center md:justify-start gap-3 pt-2">
            <button
              onClick={handlePlayAll}
              disabled={tracks.length === 0}
              className="flex items-center gap-2 px-5 py-2 rounded-lg text-xs font-semibold text-white shadow-sm hover:scale-105 active:scale-95 transition-all cursor-pointer disabled:opacity-40"
              style={{ background: activeAccent.hex }}
            >
              <Play size={13} fill="white" strokeWidth={0} />
              <span>Play</span>
            </button>

            <button
              onClick={handleShuffle}
              disabled={tracks.length === 0}
              className="flex items-center gap-2 px-4 py-2 rounded-lg bg-white/[0.08] hover:bg-white/[0.12] text-xs font-medium text-white transition-all cursor-pointer disabled:opacity-40"
            >
              <Shuffle size={14} />
              <span>Shuffle</span>
            </button>
          </div>
        </div>
      </div>

      {/* Tracks Table */}
      <div className="space-y-1">
        {loading ? (
          <div className="space-y-2">
            {[...Array(6)].map((_, i) => (
              <div key={i} className="h-12 bg-white/[0.04] rounded-lg animate-pulse" />
            ))}
          </div>
        ) : tracks.length > 0 ? (
          <div className="bg-white/[0.02] border border-white/[0.06] rounded-xl p-1 divide-y divide-white/[0.04]">
            {tracks.map((track, i) => (
              <TrackRow
                key={track.id || i}
                track={track}
                index={i}
                onPlay={() => playQueue(tracks, i)}
              />
            ))}
          </div>
        ) : (
          <div className="text-center py-12 text-white/40 text-xs">
            No tracks in this playlist.
          </div>
        )}
      </div>
    </div>
  );
}
