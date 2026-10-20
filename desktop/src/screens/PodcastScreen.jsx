import React, { useState, useEffect } from 'react';
import { Play, ArrowLeft, Headphones, Radio } from 'lucide-react';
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
    <div className="flex-1 overflow-y-auto px-8 py-7 pb-36 space-y-6 select-none">
      <button
        onClick={onBack}
        className="flex items-center gap-1.5 text-xs font-semibold text-gray-400 hover:text-white transition-colors"
      >
        <ArrowLeft size={16} />
        <span>Back</span>
      </button>

      {/* Podcast Banner */}
      <div className="flex flex-col md:flex-row items-center md:items-end gap-6 bg-gradient-to-t from-[#1C1C24] to-transparent p-6 rounded-2xl border border-white/5">
        <div className="w-48 h-48 rounded-xl overflow-hidden shadow-2xl flex-shrink-0 bg-black/40">
          {podcast.imageUrl ? (
            <img src={podcast.imageUrl} alt={podcast.title} className="w-full h-full object-cover" />
          ) : (
            <div className="w-full h-full bg-[#202028] flex items-center justify-center text-white">
              <Headphones size={48} />
            </div>
          )}
        </div>

        <div className="space-y-2 truncate flex-1 text-center md:text-left">
          <div className="text-xs font-bold text-emerald-400 uppercase tracking-widest flex items-center justify-center md:justify-start gap-1">
            <Radio size={14} />
            <span>Podcast & Audio Show</span>
          </div>
          <h1 className="text-3xl md:text-4xl font-extrabold text-white tracking-tight truncate">
            {podcast.title}
          </h1>
          <p className="text-sm text-gray-300 font-medium">
            {podcast.publisher || 'JioSaavn Original'}
          </p>
          <div className="flex items-center justify-center md:justify-start gap-2 text-xs text-gray-400 font-mono">
            <span>{episodes.length} episodes available</span>
          </div>
        </div>
      </div>

      {/* Episode List */}
      <div className="bg-[#16161C] border border-[#262632] rounded-2xl overflow-hidden divide-y divide-[#22222E]">
        {loading ? (
          <div className="py-12 text-center text-xs text-gray-400">Loading episodes...</div>
        ) : episodes.length === 0 ? (
          <div className="py-12 text-center text-xs text-gray-400">No episodes found.</div>
        ) : (
          episodes.map((ep, i) => (
            <TrackRow
              key={ep.id || i}
              track={ep}
              index={i}
              onPlay={() => playQueue(episodes, i)}
            />
          ))
        )}
      </div>
    </div>
  );
}
