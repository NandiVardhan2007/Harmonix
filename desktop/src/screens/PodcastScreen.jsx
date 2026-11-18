import React, { useState, useEffect } from 'react';
import { Play, ChevronLeft, Headphones, Radio } from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';
import { useTheme } from '../context/ThemeContext';
import { SaavnService } from '../services/saavn';
import TrackRow from '../components/TrackRow';

export default function PodcastScreen({ podcast, onBack }) {
  const { playQueue } = usePlayer();
  const { activeAccent } = useTheme();

  const [episodes, setEpisodes] = useState([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    if (podcast?.id) {
      setLoading(true);
      SaavnService.getPodcastEpisodes(podcast.id, podcast.title).then((list) => {
        setEpisodes(list);
        setLoading(false);
      });
    }
  }, [podcast]);

  return (
    <div className="flex-1 overflow-y-auto px-7 lg:px-9 py-6 pb-28 space-y-6 select-none scrollbar-none">
      <button
        onClick={onBack}
        className="flex items-center gap-1.5 text-xs font-medium text-white/50 hover:text-white transition-colors cursor-pointer"
      >
        <ChevronLeft size={16} />
        <span>Back</span>
      </button>

      {/* Podcast Header */}
      <div className="flex flex-col md:flex-row items-center md:items-end gap-6 pb-6 border-b border-white/[0.06]">
        <div className="w-44 h-44 lg:w-48 lg:h-48 rounded-2xl overflow-hidden shadow-2xl flex-shrink-0 bg-white/[0.04] border border-white/[0.08]">
          {podcast.imageUrl ? (
            <img src={podcast.imageUrl} alt={podcast.title} className="w-full h-full object-cover" />
          ) : (
            <div className="w-full h-full bg-white/[0.04] flex items-center justify-center text-white/40">
              <Headphones size={44} />
            </div>
          )}
        </div>

        <div className="space-y-2 truncate flex-1 text-center md:text-left">
          <div className="text-[10px] font-semibold text-white/50 uppercase tracking-wider flex items-center justify-center md:justify-start gap-1">
            <Radio size={12} />
            <span>Podcast Show</span>
          </div>
          <h1 className="text-2xl md:text-3xl lg:text-4xl font-bold text-white tracking-tight truncate">
            {podcast.title}
          </h1>
          <p className="text-sm text-white/80 font-medium">
            {podcast.publisher || 'Harmonix Podcasts'}
          </p>
          <div className="flex items-center justify-center md:justify-start gap-2 text-xs text-white/40 font-mono">
            <span>{episodes.length} episodes</span>
          </div>

          {episodes.length > 0 && (
            <div className="pt-2 flex items-center justify-center md:justify-start">
              <button
                onClick={() => playQueue(episodes, 0)}
                className="flex items-center gap-2 px-5 py-2 rounded-lg text-xs font-semibold text-white shadow-xs hover:scale-105 active:scale-95 transition-all cursor-pointer"
                style={{ background: activeAccent.hex }}
              >
                <Play size={13} fill="white" strokeWidth={0} />
                <span>Play Latest</span>
              </button>
            </div>
          )}
        </div>
      </div>

      {/* Episode List */}
      <div className="space-y-1">
        {loading ? (
          <div className="space-y-2">
            {[...Array(5)].map((_, i) => (
              <div key={i} className="h-12 bg-white/[0.04] rounded-lg animate-pulse" />
            ))}
          </div>
        ) : episodes.length === 0 ? (
          <div className="py-12 text-center text-xs text-white/40">No episodes available.</div>
        ) : (
          <div className="bg-white/[0.02] border border-white/[0.06] rounded-xl p-1 divide-y divide-white/[0.04]">
            {episodes.map((ep, i) => (
              <TrackRow
                key={ep.id || i}
                track={ep}
                index={i}
                onPlay={() => playQueue(episodes, i)}
              />
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
