import React, { useState } from 'react';
import { Sparkles, Play, Loader2, ArrowRight } from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';
import { useTheme } from '../context/ThemeContext';
import { AiService } from '../services/ai';
import TrackRow from '../components/TrackRow';

const PROMPT_IDEAS = [
  'Rainy night highway drive in Hyderabad with nostalgic Telugu melodies',
  'High-voltage hero intro mass tracks & dance beats for workout',
  'Soothing acoustic Malayalam coffee shop melodies for reading',
  'Golden 2000s Tollywood nostalgic feel-good hits by DSP & Mani Sharma',
  'Late night soulful love songs by Sid Sriram & Anurag Kulkarni',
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
    <div className="flex-1 overflow-y-auto px-7 lg:px-9 py-6 pb-28 space-y-7 select-none scrollbar-none">
      {/* Header */}
      <div className="max-w-2xl border-b border-white/[0.06] pb-5">
        <h1 className="text-2xl lg:text-3xl font-bold text-white tracking-tight">
          AI Playlist Maker
        </h1>
        <p className="text-[12px] text-white/50 mt-0.5">
          Describe any vibe, memory, or artist combination to generate a custom lossless soundtrack.
        </p>
      </div>

      {/* Input Box */}
      <div className="max-w-3xl bg-white/[0.03] border border-white/[0.08] focus-within:border-white/[0.22] rounded-2xl p-4 shadow-sm transition-all space-y-3">
        <textarea
          rows={3}
          value={prompt}
          onChange={(e) => setPrompt(e.target.value)}
          placeholder="e.g. Acoustic rainy evening songs with soft acoustic guitar and soothing Telugu vocals..."
          className="w-full bg-transparent text-sm text-white placeholder-white/40 outline-none resize-none leading-relaxed"
        />

        <div className="flex items-center justify-between pt-2 border-t border-white/[0.06]">
          <span className="text-[11px] text-white/40">
            Powered by Groq, OpenRouter &amp; Harmonix AI
          </span>
          <button
            onClick={() => handleGenerate()}
            disabled={loading || !prompt.trim()}
            className="flex items-center gap-2 px-4 py-1.5 rounded-lg text-xs font-semibold text-white shadow-xs transition-all hover:brightness-110 active:scale-95 disabled:opacity-40 cursor-pointer"
            style={{ background: activeAccent.hex }}
          >
            {loading ? (
              <>
                <Loader2 size={13} className="animate-spin" />
                <span>Curating...</span>
              </>
            ) : (
              <>
                <Sparkles size={13} />
                <span>Generate</span>
              </>
            )}
          </button>
        </div>
      </div>

      {/* Suggested Inspiration Chips */}
      <div className="space-y-2.5 max-w-3xl">
        <span className="text-[11px] font-semibold text-white/40 uppercase tracking-wider">
          Suggested Prompts
        </span>
        <div className="flex flex-wrap gap-2">
          {PROMPT_IDEAS.map((idea, i) => (
            <button
              key={i}
              onClick={() => {
                setPrompt(idea);
                handleGenerate(idea);
              }}
              className="px-3 py-1.5 rounded-lg bg-white/[0.04] hover:bg-white/[0.08] border border-white/[0.06] text-xs font-normal text-white/70 hover:text-white transition-all text-left flex items-center gap-1.5 cursor-pointer shadow-xs"
            >
              <span>{idea}</span>
              <ArrowRight size={11} className="text-white/40 flex-shrink-0" />
            </button>
          ))}
        </div>
      </div>

      {/* Generated Results Table */}
      {generatedTracks.length > 0 && (
        <div className="space-y-3">
          <div className="flex items-center justify-between">
            <div>
              <h2 className="text-[17px] font-semibold text-white tracking-tight">
                Curated Tracklist
              </h2>
              <p className="text-[11px] text-white/50 truncate max-w-xl">
                "{currentPrompt}"
              </p>
            </div>
            <button
              onClick={() => playQueue(generatedTracks, 0)}
              className="flex items-center gap-1.5 px-4 py-1.5 rounded-lg text-xs font-semibold text-white shadow-xs hover:brightness-110 active:scale-95 transition-all cursor-pointer"
              style={{ background: activeAccent.hex }}
            >
              <Play size={13} fill="white" strokeWidth={0} />
              <span>Play All</span>
            </button>
          </div>

          <div className="bg-white/[0.03] border border-white/[0.06] rounded-xl p-1.5 divide-y divide-white/[0.04]">
            {generatedTracks.map((track, i) => (
              <TrackRow
                key={track.id || i}
                track={track}
                index={i}
                onPlay={() => playQueue(generatedTracks, i)}
              />
            ))}
          </div>
        </div>
      )}
    </div>
  );
}
