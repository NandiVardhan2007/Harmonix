import React, { useState } from 'react';
import { Sparkles, Wand2, Play, Music, Loader2, ArrowRight } from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';
import { useTheme } from '../context/ThemeContext';
import { AiService } from '../services/ai';
import TrackRow from '../components/TrackRow';

const PROMPT_IDEAS = [
  'Rainy night highway long drive in Hyderabad with nostalgic Telugu melodies',
  'High-voltage hero intro mass tracks & Telugu/Tamil dance beats for gym workout',
  'Soothing acoustic Malayalam coffee shop melodies for peaceful reading',
  'Golden 2000s Tollywood nostalgic feel-good hits by DSP, Harris Jayaraj & Mani Sharma',
  'Late night soulful love songs by Sid Sriram, Anurag Kulkarni & Pradeep Kumar',
  'Upbeat Telugu celebration and wedding party chartbusters',
];

export default function AiScreen() {
  const { playQueue } = usePlayer();
  const { activeAccent, settings } = useTheme();

  const [prompt, setPrompt] = useState('');
  const [loading, setLoading] = useState(false);
  const [generatedTracks, setGeneratedTracks] = useState([]);
  const [currentPrompt, setCurrentPrompt] = useState('');

  const handleGenerate = async (targetPrompt) => {
    const p = targetPrompt || prompt;
    if (!p.trim()) return;

    setLoading(true);
    setCurrentPrompt(p.trim());
    try {
      const results = await AiService.generatePlaylist(p.trim(), settings);
      setGeneratedTracks(results);
    } catch (e) {
      console.warn('AI Playlist generation error:', e);
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="flex-1 overflow-y-auto px-8 py-7 pb-36 space-y-7 select-none">
      {/* Header */}
      <div className="max-w-2xl">
        <div className="flex items-center gap-2 mb-2">
          <Sparkles size={24} style={{ color: activeAccent.hex }} />
          <h1 className="text-3xl font-extrabold text-white tracking-tight">
            AI Playlist Generator
          </h1>
        </div>
        <p className="text-xs text-gray-400">
          Describe any mood, scenario, memory, or combination of artists in plain English. Harmonix AI will curate an authentic tracklist and resolve HD audio streams automatically.
        </p>
      </div>

      {/* Input Box */}
      <div className="max-w-3xl bg-[#181820] border border-[#2A2A38] focus-within:border-red-500 rounded-2xl p-4 shadow-xl transition-all">
        <textarea
          rows={3}
          value={prompt}
          onChange={(e) => setPrompt(e.target.value)}
          placeholder="e.g. Sunset terrace coffee in Bangalore listening to soothing Telugu and Tamil acoustic guitar melodies..."
          className="w-full bg-transparent text-sm text-white placeholder-gray-500 outline-none resize-none leading-relaxed"
        />
        <div className="flex items-center justify-between pt-3 border-t border-[#262632]">
          <span className="text-[11px] text-gray-500">
            Powered by {settings.aiProvider.toUpperCase()} AI Intelligence
          </span>
          <button
            onClick={() => handleGenerate()}
            disabled={loading || !prompt.trim()}
            className="flex items-center gap-2 px-6 py-2 rounded-xl text-xs font-bold text-white shadow-lg transition-all hover:scale-105 active:scale-95 disabled:opacity-50"
            style={{ background: activeAccent.hex }}
          >
            {loading ? (
              <Loader2 size={15} className="animate-spin text-white" />
            ) : (
              <Wand2 size={15} />
            )}
            <span>{loading ? 'Curating Tracks...' : 'Generate Playlist'}</span>
          </button>
        </div>
      </div>

      {/* Quick Prompt Ideas */}
      <div className="space-y-3 max-w-3xl">
        <div className="text-xs font-semibold text-gray-400 uppercase tracking-wider">
          Inspiration & Quick Curations
        </div>
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
          {PROMPT_IDEAS.map((idea, i) => (
            <button
              key={i}
              onClick={() => {
                setPrompt(idea);
                handleGenerate(idea);
              }}
              className="p-3 text-left rounded-xl bg-[#1A1A22] hover:bg-[#22222E] border border-[#282836] hover:border-[#383848] text-xs text-gray-300 hover:text-white transition-all flex items-center justify-between group"
            >
              <span className="truncate pr-2">{idea}</span>
              <ArrowRight size={13} className="text-gray-500 group-hover:text-white flex-shrink-0" />
            </button>
          ))}
        </div>
      </div>

      {/* Generated Tracklist Section */}
      {generatedTracks.length > 0 && (
        <section className="space-y-4 max-w-3xl">
          <div className="flex items-center justify-between">
            <div>
              <h2 className="text-lg font-bold text-white tracking-tight">Curated Tracklist</h2>
              <p className="text-xs text-gray-400 mt-0.5">"{currentPrompt}"</p>
            </div>
            <button
              onClick={() => playQueue(generatedTracks, 0)}
              className="flex items-center gap-2 px-5 py-2 rounded-full text-xs font-bold text-white shadow transition-all hover:scale-105"
              style={{ background: activeAccent.hex }}
            >
              <Play size={14} fill="white" />
              <span>Play All</span>
            </button>
          </div>

          <div className="bg-[#16161C] border border-[#262632] rounded-2xl overflow-hidden divide-y divide-[#22222E]">
            {generatedTracks.map((track, i) => (
              <TrackRow
                key={track.id || i}
                track={track}
                index={i}
                onPlay={() => playQueue(generatedTracks, i)}
              />
            ))}
          </div>
        </section>
      )}
    </div>
  );
}
