import React, { useState } from 'react';
import { BarChart2, Award, Flame, Play, Clock, Music, Heart, Share2 } from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';
import { useTheme } from '../context/ThemeContext';
import { StorageService } from '../services/storage';

export default function StatsScreen() {
  const { playTrack, playQueue } = usePlayer();
  const { activeAccent, settings } = useTheme();

  const [stats, setStats] = useState(() => StorageService.getPlayStats());
  const [copied, setCopied] = useState(false);

  // Compute metrics
  const totalPlays = stats.reduce((acc, s) => acc + s.count, 0);
  const estimatedMinutes = Math.round(totalPlays * 3.5);

  // Group by artist
  const artistMap = {};
  for (const s of stats) {
    const artist = s.track.artist || 'Unknown';
    artistMap[artist] = (artistMap[artist] || 0) + s.count;
  }
  const topArtists = Object.entries(artistMap)
    .map(([name, count]) => ({ name, count }))
    .sort((a, b) => b.count - a.count)
    .slice(0, 5);

  const topTracks = stats.slice(0, 10);

  const handleShareWrapped = () => {
    const topSong = topTracks[0]?.track?.title || 'None';
    const topArtist = topArtists[0]?.name || 'None';
    const text = `My Harmonix Wrapped:\n• ${totalPlays} Total Listens\n• ${estimatedMinutes} Minutes of Music\n• Top Song: ${topSong}\n• Top Artist: ${topArtist}\n\nStreamed via Harmonix Desktop`;
    navigator.clipboard.writeText(text);
    setCopied(true);
    setTimeout(() => setCopied(false), 2000);
  };

  return (
    <div className="flex-1 overflow-y-auto px-8 py-7 pb-36 space-y-7 select-none">
      {/* Header */}
      <div className="flex items-center justify-between">
        <div>
          <div className="flex items-center gap-2 mb-1">
            <BarChart2 size={24} style={{ color: activeAccent.hex }} />
            <h1 className="text-3xl font-extrabold text-white tracking-tight">
              Harmonix Wrapped & Listening Stats
            </h1>
          </div>
          <p className="text-xs text-gray-400">
            Real-time on-device analytics tracking your music taste, habits, and replay count.
          </p>
        </div>

        <button
          onClick={handleShareWrapped}
          className="flex items-center gap-2 px-4 py-2 rounded-full text-xs font-bold text-white shadow transition-all hover:scale-105 active:scale-95"
          style={{ background: activeAccent.hex }}
        >
          <Share2 size={14} />
          <span>{copied ? 'Copied Summary!' : 'Share Wrapped'}</span>
        </button>
      </div>

      {/* Metrics Row */}
      <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
        <div className="bg-[#18181F] border border-[#262634] p-5 rounded-2xl flex items-center gap-4">
          <div className="w-12 h-12 rounded-xl bg-orange-500/10 text-orange-400 flex items-center justify-center">
            <Flame size={24} />
          </div>
          <div>
            <div className="text-2xl font-black text-white">{totalPlays}</div>
            <div className="text-xs text-gray-400 font-medium">Total Songs Played</div>
          </div>
        </div>

        <div className="bg-[#18181F] border border-[#262634] p-5 rounded-2xl flex items-center gap-4">
          <div className="w-12 h-12 rounded-xl bg-emerald-500/10 text-emerald-400 flex items-center justify-center">
            <Clock size={24} />
          </div>
          <div>
            <div className="text-2xl font-black text-white">{estimatedMinutes}</div>
            <div className="text-xs text-gray-400 font-medium">Listening Minutes</div>
          </div>
        </div>

        <div className="bg-[#18181F] border border-[#262634] p-5 rounded-2xl flex items-center gap-4">
          <div className="w-12 h-12 rounded-xl bg-purple-500/10 text-purple-400 flex items-center justify-center">
            <Award size={24} />
          </div>
          <div>
            <div className="text-2xl font-black text-white">
              {topArtists[0]?.name?.split(',')[0] || 'Discovery'}
            </div>
            <div className="text-xs text-gray-400 font-medium">#1 Top Artist</div>
          </div>
        </div>
      </div>

      {/* Top 5 Artists Shelf */}
      {topArtists.length > 0 && (
        <section className="space-y-4">
          <h2 className="text-lg font-bold text-white tracking-tight">Your Top Artists</h2>
          <div className="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-5 gap-3">
            {topArtists.map((artist, idx) => (
              <div
                key={artist.name}
                className="bg-[#18181E] border border-[#262632] p-4 rounded-xl flex items-center gap-3"
              >
                <div
                  className="w-8 h-8 rounded-full flex items-center justify-center text-xs font-bold text-white shadow-sm flex-shrink-0"
                  style={{ background: activeAccent.hex }}
                >
                  #{idx + 1}
                </div>
                <div className="truncate">
                  <div className="font-bold text-xs text-white truncate">{artist.name}</div>
                  <div className="text-[11px] text-gray-500 font-mono">{artist.count} plays</div>
                </div>
              </div>
            ))}
          </div>
        </section>
      )}

      {/* Top 10 Most Played Songs List */}
      <section className="space-y-4">
        <div className="flex items-center justify-between">
          <h2 className="text-lg font-bold text-white tracking-tight">Most Replayed Songs</h2>
          {topTracks.length > 0 && (
            <button
              onClick={() => playQueue(topTracks.map((s) => s.track), 0)}
              className="text-xs font-bold text-gray-400 hover:text-white"
            >
              Play All
            </button>
          )}
        </div>

        {topTracks.length === 0 ? (
          <div className="py-12 bg-[#16161C] border border-[#262632] rounded-xl text-center text-xs text-gray-500">
            No listen stats recorded yet. Play your favorite songs to see them ranked here!
          </div>
        ) : (
          <div className="bg-[#16161C] border border-[#262632] rounded-2xl overflow-hidden divide-y divide-[#22222E]">
            {topTracks.map((item, idx) => (
              <div
                key={item.track.id || idx}
                onClick={() => playQueue(topTracks.map((t) => t.track), idx)}
                className="flex items-center justify-between p-3 hover:bg-[#202028] transition-colors cursor-pointer text-xs group"
              >
                <div className="flex items-center gap-3.5 truncate">
                  <span
                    className="w-6 font-bold text-sm text-center flex-shrink-0"
                    style={{ color: idx < 3 ? activeAccent.hex : '#6B7280' }}
                  >
                    {idx + 1}
                  </span>
                  <div className="w-10 h-10 rounded-md overflow-hidden bg-black/40 flex-shrink-0">
                    {item.track.imageUrl ? (
                      <img src={item.track.imageUrl} alt="" className="w-full h-full object-cover" />
                    ) : (
                      <div className="w-full h-full flex items-center justify-center text-gray-500">
                        <Music size={14} />
                      </div>
                    )}
                  </div>
                  <div className="truncate">
                    <div className="font-bold text-white group-hover:text-white truncate">
                      {item.track.title}
                    </div>
                    <div className="text-[11px] text-gray-400 truncate">{item.track.artist}</div>
                  </div>
                </div>

                <div className="flex items-center gap-4">
                  <span className="font-mono text-[11px] text-gray-400 bg-[#22222C] px-2 py-0.5 rounded">
                    {item.count} {item.count === 1 ? 'play' : 'plays'}
                  </span>
                  <div className="w-8 h-8 rounded-full bg-white/10 group-hover:bg-white text-white group-hover:text-black flex items-center justify-center transition-all">
                    <Play size={13} fill="currentColor" className="ml-0.5" />
                  </div>
                </div>
              </div>
            ))}
          </div>
        )}
      </section>
    </div>
  );
}
