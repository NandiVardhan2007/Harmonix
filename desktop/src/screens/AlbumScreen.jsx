import React, { useState, useEffect } from 'react';
import { Play, Shuffle, ArrowLeft, Disc, Clock, Film, Music } from 'lucide-react';
import { usePlayer, SHUFFLE_MODES } from '../context/PlayerContext';
import { useTheme } from '../context/ThemeContext';
import { SaavnService } from '../services/saavn';
import TrackRow from '../components/TrackRow';

export default function AlbumScreen({ album, onBack }) {
  const { playQueue } = usePlayer();
  const { activeAccent } = useTheme();

  const [fullAlbum, setFullAlbum] = useState(album);
  const [loading, setLoading] = useState(!album.tracks || album.tracks.length === 0);

  useEffect(() => {
    if (!album.tracks || album.tracks.length === 0) {
      setLoading(true);
      SaavnService.getAlbumDetails(album.id).then((details) => {
        if (details) setFullAlbum(details);
        setLoading(false);
      });
    }
  }, [album]);

  const tracks = fullAlbum?.tracks || [];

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
    <div className="flex-1 overflow-y-auto px-8 py-7 pb-36 space-y-6 select-none">
      {/* Back button */}
      <button
        onClick={onBack}
        className="flex items-center gap-1.5 text-xs font-semibold text-gray-400 hover:text-white transition-colors"
      >
        <ArrowLeft size={16} />
        <span>Back</span>
      </button>

      {/* Album Header Banner */}
      <div className="flex flex-col md:flex-row items-center md:items-end gap-6 bg-gradient-to-t from-[#1C1C24] to-transparent p-6 rounded-2xl border border-white/5">
        <div className="w-48 h-48 rounded-xl overflow-hidden shadow-2xl flex-shrink-0 bg-black/40">
          {fullAlbum.imageUrl ? (
            <img src={fullAlbum.imageUrl} alt={fullAlbum.title} className="w-full h-full object-cover" />
          ) : (
            <div className="w-full h-full flex items-center justify-center text-gray-500">
              <Music size={48} />
            </div>
          )}
        </div>

        <div className="space-y-2 truncate flex-1 text-center md:text-left">
          <div className="text-xs font-bold text-red-500 uppercase tracking-widest flex items-center justify-center md:justify-start gap-1">
            <Film size={14} />
            <span>Full Movie Soundtrack</span>
          </div>
          <h1 className="text-3xl md:text-4xl font-extrabold text-white tracking-tight truncate">
            {fullAlbum.title}
          </h1>
          <p className="text-sm text-gray-300 font-medium">
            {fullAlbum.musicDirector || fullAlbum.subtitle}
          </p>
          <div className="flex items-center justify-center md:justify-start gap-2 text-xs text-gray-400 font-mono">
            {fullAlbum.year && <span>{fullAlbum.year}</span>}
            {fullAlbum.language && <span>• {fullAlbum.language}</span>}
            <span>• {tracks.length} songs</span>
          </div>
        </div>
      </div>

      {/* Action Buttons */}
      <div className="flex items-center gap-4">
        <button
          onClick={handlePlayAll}
          disabled={tracks.length === 0}
          className="flex items-center gap-2 px-6 py-2.5 rounded-full text-xs font-bold text-white shadow-xl hover:scale-105 active:scale-95 transition-all"
          style={{ background: activeAccent.hex }}
        >
          <Play size={16} fill="white" />
          <span>Play All</span>
        </button>

        <button
          onClick={handleShuffle}
          disabled={tracks.length === 0}
          className="flex items-center gap-2 px-5 py-2.5 rounded-full bg-[#202028] hover:bg-[#2A2A36] text-xs font-semibold text-gray-300 hover:text-white transition-all"
        >
          <Shuffle size={16} />
          <span>Shuffle</span>
        </button>
      </div>

      {/* Tracklist Table */}
      <div className="bg-[#16161C] border border-[#262632] rounded-2xl overflow-hidden divide-y divide-[#22222E]">
        {loading ? (
          <div className="py-12 text-center text-xs text-gray-400">Loading complete tracklist...</div>
        ) : tracks.length === 0 ? (
          <div className="py-12 text-center text-xs text-gray-400">No songs found for this album.</div>
        ) : (
          tracks.map((track, i) => (
            <TrackRow
              key={track.id || i}
              track={track}
              index={i}
              onPlay={() => playQueue(tracks, i)}
            />
          ))
        )}
      </div>
    </div>
  );
}
