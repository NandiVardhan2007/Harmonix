import React, { useState } from 'react';
import { Award, Flame, Play, Clock, Music, Share2 } from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';
import { useTheme } from '../context/ThemeContext';
import { StorageService } from '../services/storage';

export default function StatsScreen() {
  const { playQueue } = usePlayer();
  const { activeAccent } = useTheme();

  const [stats] = useState(() => StorageService.getPlayStats());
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
    const text = `My Harmonix Replay:\n• ${totalPlays} Total Listens\n• ${estimatedMinutes} Minutes of Music\n• Top Song: ${topSong}\n• Top Artist: ${topArtist}\n\nStreamed via Harmonix Desktop`;
    navigator.clipboard.writeText(text);
    setCopied(true);
    setTimeout(() => setCopied(false), 2000);
  };

  return (
    <div className="flex-1 overflow-y-auto px-7 lg:px-9 py-6 pb-28 space-y-7 select-none scrollbar-none">
      {/* Header */}
      <div className="flex items-center justify-between border-b border-white/[0.06] pb-5">
        <div>
          <h1 className="text-2xl lg:text-3xl font-bold text-white tracking-tight">
            Harmonix Replay '26
          </h1>
          <p className="text-[12px] text-white/50 mt-0.5">
            Your personal listening insights and top music replay history
          </p>
        </div>

        <button
          onClick={handleShareWrapped}
          className="flex items-center gap-1.5 px-3.5 py-1.5 rounded-lg text-xs font-semibold text-white shadow-xs transition-all hover:brightness-110 active:scale-95 cursor-pointer"
          style={{ background: activeAccent.hex }}
        >
          <Share2 size={13} />
          <span>{copied ? 'Copied' : 'Share Replay'}</span>
        </button>
      </div>

      {/* Metrics Row */}
      <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
        <div className="bg-white/[0.04] border border-white/[0.08] p-5 rounded-2xl flex items-center gap-4 shadow-xs">
          <div className="w-11 h-11 rounded-xl bg-orange-500/10 text-orange-400 flex items-center justify-center">
            <Flame size={22} />
          </div>
          <div>
            <div className="text-2xl font-bold text-white tracking-tight font-mono">{totalPlays}</div>
            <div className="text-xs text-white/50 font-normal">Songs Played</div>
          </div>
        </div>

        <div className="bg-white/[0.04] border border-white/[0.08] p-5 rounded-2xl flex items-center gap-4 shadow-xs">
          <div className="w-11 h-11 rounded-xl bg-emerald-500/10 text-emerald-400 flex items-center justify-center">
            <Clock size={22} />
          </div>
          <div>
            <div className="text-2xl font-bold text-white tracking-tight font-mono">{estimatedMinutes}</div>
            <div className="text-xs text-white/50 font-normal">Minutes Listened</div>
          </div>
        </div>

        <div className="bg-white/[0.04] border border-white/[0.08] p-5 rounded-2xl flex items-center gap-4 shadow-xs">
          <div className="w-11 h-11 rounded-xl bg-purple-500/10 text-purple-400 flex items-center justify-center">
            <Award size={22} />
          </div>
          <div className="truncate">
            <div className="text-xl font-bold text-white tracking-tight truncate">
              {topArtists[0]?.name?.split(',')[0] || 'Discovery'}
            </div>
            <div className="text-xs text-white/50 font-normal">Top Artist</div>
          </div>
        </div>
      </div>

      {/* Top 5 Artists Shelf */}
      {topArtists.length > 0 && (
        <section className="space-y-3">
          <h2 className="text-[17px] font-semibold text-white tracking-tight">Top Artists</h2>
          <div className="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-5 gap-2.5">
            {topArtists.map((artist, idx) => (
              <div
                key={artist.name}
                className="bg-white/[0.03] border border-white/[0.06] p-3.5 rounded-xl flex items-center gap-3 shadow-xs"
              >
                <div
                  className="w-7 h-7 rounded-lg flex items-center justify-center text-xs font-bold text-white shadow-xs flex-shrink-0"
                  style={{ background: activeAccent.hex }}
                >
                  {idx + 1}
                </div>
                <div className="truncate">
                  <div className="font-semibold text-xs text-white truncate">{artist.name}</div>
                  <div className="text-[11px] text-white/40 font-mono">{artist.count} plays</div>
                </div>
              </div>
            ))}
          </div>
        </section>
      )}

      {/* Top 10 Most Played Songs List */}
      <section className="space-y-3">
        <div className="flex items-center justify-between">
          <h2 className="text-[17px] font-semibold text-white tracking-tight">Most Replayed Songs</h2>
          {topTracks.length > 0 && (
            <button
              onClick={() => playQueue(topTracks.map((s) => s.track), 0)}
              className="text-xs font-medium text-white/50 hover:text-white transition-colors cursor-pointer"
            >
              Play All
            </button>
          )}
        </div>

        {topTracks.length === 0 ? (
          <div className="py-12 bg-white/[0.02] border border-white/[0.06] rounded-xl text-center text-xs text-white/40">
            No listen stats recorded yet. Play songs to see your replay rankings.
          </div>
        ) : (
          <div className="bg-white/[0.03] border border-white/[0.06] rounded-xl overflow-hidden divide-y divide-white/[0.04]">
            {topTracks.map((item, idx) => (
              <div
                key={item.track.id || idx}
                onClick={() => playQueue(topTracks.map((t) => t.track), idx)}
                className="flex items-center justify-between px-3.5 py-2.5 hover:bg-white/[0.05] transition-colors cursor-pointer text-xs group"
              >
                <div className="flex items-center gap-3 truncate">
                  <span
                    className="w-5 font-mono text-xs text-center flex-shrink-0 font-semibold"
                    style={{ color: idx < 3 ? activeAccent.hex : 'rgba(255, 255, 255, 0.4)' }}
                  >
                    {idx + 1}
                  </span>
                  <div className="w-9 h-9 rounded-md overflow-hidden bg-white/10 flex-shrink-0 shadow-xs">
                    {item.track.imageUrl ? (
                      <img src={item.track.imageUrl} alt="" className="w-full h-full object-cover" />
                    ) : (
                      <div className="w-full h-full flex items-center justify-center text-white/40">
                        <Music size={14} />
                      </div>
                    )}
                  </div>
                  <div className="truncate">
                    <div className="font-semibold text-white group-hover:text-white truncate">
                      {item.track.title}
                    </div>
                    <div className="text-[11px] text-white/50 truncate">{item.track.artist}</div>
                  </div>
                </div>

                <div className="flex items-center gap-3">
                  <span className="font-mono text-[11px] text-white/40 bg-white/[0.06] px-2 py-0.5 rounded-md tabular-nums">
                    {item.count} {item.count === 1 ? 'play' : 'plays'}
                  </span>
                  <div className="w-7 h-7 rounded-full bg-white/[0.08] group-hover:bg-white text-white group-hover:text-black flex items-center justify-center transition-all shadow-xs">
                    <Play size={12} fill="currentColor" strokeWidth={0} className="ml-0.5" />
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
