import React, { useState, useEffect } from 'react';
import {
  ChevronDown,
  Play,
  Pause,
  SkipBack,
  SkipForward,
  Shuffle,
  Repeat,
  Repeat1,
  Volume2,
  VolumeX,
  Volume1,
  Mic2,
  ListMusic,
  Heart,
  Download,
  Sparkles,
  Info,
  Sliders,
  Moon,
  Music,
} from 'lucide-react';
import { usePlayer, SHUFFLE_MODES, REPEAT_MODES } from '../context/PlayerContext';
import { useTheme } from '../context/ThemeContext';
import { StorageService } from '../services/storage';
import { AiService } from '../services/ai';
import LyricsPanel from './LyricsPanel';

function formatTime(seconds) {
  if (isNaN(seconds) || seconds < 0) return '0:00';
  const mins = Math.floor(seconds / 60);
  const secs = Math.floor(seconds % 60);
  return `${mins}:${secs < 10 ? '0' : ''}${secs}`;
}

export default function FullScreenPlayer({ onClose }) {
  const {
    currentTrack,
    isPlaying,
    currentTime,
    duration,
    volume,
    isMuted,
    speed,
    shuffleMode,
    repeatMode,
    togglePlay,
    seek,
    setVolume,
    toggleMute,
    setPlaybackSpeed,
    next,
    prev,
    toggleShuffle,
    toggleRepeat,
  } = usePlayer();

  const { activeAccent, ambientColor, settings } = useTheme();
  const [isLiked, setIsLiked] = useState(false);
  const [showLyricsSide, setShowLyricsSide] = useState(true);
  const [showSongInsights, setShowSongInsights] = useState(false);
  const [insightText, setInsightText] = useState(null);
  const [loadingInsight, setLoadingInsight] = useState(false);

  useEffect(() => {
    if (currentTrack) {
      setIsLiked(StorageService.isLiked(currentTrack.id));
      setInsightText(null);
    }
  }, [currentTrack]);

  const handleToggleLike = () => {
    if (!currentTrack) return;
    const nextState = StorageService.toggleLike(currentTrack);
    setIsLiked(nextState);
  };

  const handleFetchInsight = async () => {
    if (insightText) {
      setShowSongInsights(!showSongInsights);
      return;
    }
    setLoadingInsight(true);
    setShowSongInsights(true);
    const result = await AiService.getSongInsight(currentTrack, settings);
    setInsightText(result || 'Song insights unavailable.');
    setLoadingInsight(false);
  };

  if (!currentTrack) return null;

  const progressPercent = duration > 0 ? (currentTime / duration) * 100 : 0;

  return (
    <div className="fixed inset-0 z-50 bg-[#0E0E12] select-none flex flex-col overflow-hidden animate-in fade-in zoom-in-95 duration-200">
      {/* Dynamic ambient gradient background */}
      <div
        className="absolute inset-0 opacity-25 pointer-events-none transition-all duration-700 blur-3xl"
        style={{
          background: ambientColor
            ? `radial-gradient(circle at 30% 30%, ${ambientColor} 0%, transparent 60%), radial-gradient(circle at 70% 70%, ${activeAccent.hex} 0%, transparent 60%)`
            : `radial-gradient(circle at 50% 50%, ${activeAccent.hex}22 0%, transparent 70%)`,
        }}
      />

      {/* Top Header */}
      <header className="h-16 px-6 md:px-8 flex items-center justify-between z-10 border-b border-white/5 flex-shrink-0">
        <button
          onClick={onClose}
          className="p-2 rounded-full hover:bg-white/10 text-gray-300 hover:text-white transition-colors cursor-pointer"
          title="Collapse Player"
        >
          <ChevronDown size={24} />
        </button>

        <div className="text-center truncate px-4">
          <div className="text-[10px] font-bold text-gray-400 uppercase tracking-widest">
            Playing From
          </div>
          <div className="text-xs font-bold text-white tracking-wide truncate max-w-sm">
            {currentTrack.album || 'Harmonix Music'}
          </div>
        </div>

        <div className="flex items-center gap-2">
          {/* Lyrics toggle button */}
          <button
            onClick={() => setShowLyricsSide(!showLyricsSide)}
            className={`flex items-center gap-1.5 px-3 py-1.5 rounded-full text-xs font-semibold transition-all cursor-pointer ${
              showLyricsSide ? 'bg-white text-black' : 'bg-white/10 text-white hover:bg-white/20'
            }`}
            title="Toggle Live Synced Lyrics"
          >
            <Mic2 size={14} style={{ color: showLyricsSide ? '#000000' : activeAccent.hex }} />
            <span>Lyrics</span>
          </button>

          {/* AI Song Insights Button */}
          <button
            onClick={handleFetchInsight}
            className={`flex items-center gap-1.5 px-3 py-1.5 rounded-full text-xs font-semibold transition-all cursor-pointer ${
              showSongInsights ? 'bg-white text-black' : 'bg-white/10 text-white hover:bg-white/20'
            }`}
            title="Song Meaning & Insights via Harmonix AI"
          >
            <Sparkles size={14} style={{ color: showSongInsights ? '#000000' : activeAccent.hex }} />
            <span>AI Insights</span>
          </button>
        </div>
      </header>

      {/* Main Body: Center Album & Controls + Optional Lyrics Panel */}
      <div className="flex-1 flex overflow-hidden z-10">
        {/* Left / Center: Artwork and Controls */}
        <div
          className={`flex-1 flex flex-col items-center justify-center p-6 md:p-8 max-w-2xl mx-auto overflow-y-auto pb-12 ${
            showLyricsSide ? 'hidden md:flex' : 'flex'
          }`}
        >
          {/* Cover Artwork */}
          <div className="relative w-64 h-64 md:w-80 md:h-80 max-h-[38vh] aspect-square rounded-2xl overflow-hidden shadow-2xl mb-6 group flex-shrink-0">
            {currentTrack.imageUrl ? (
              <img
                src={currentTrack.imageUrl}
                alt={currentTrack.title}
                className="w-full h-full object-cover shadow-2xl"
              />
            ) : (
              <div className="w-full h-full bg-[#202028] flex items-center justify-center text-gray-500">
                <Music size={72} />
              </div>
            )}
          </div>

          {/* Song Metadata & Heart */}
          <div className="w-full flex items-center justify-between mb-4">
            <div className="truncate pr-4">
              <h1 className="text-xl md:text-2xl font-bold text-white tracking-tight truncate">
                {currentTrack.title}
              </h1>
              <p className="text-sm md:text-base text-gray-400 font-medium truncate mt-0.5">
                {currentTrack.artist}
              </p>
              {currentTrack.year && (
                <span className="text-xs text-gray-500 font-mono mt-0.5 inline-block">
                  {currentTrack.year}
                </span>
              )}
            </div>

            <button
              onClick={handleToggleLike}
              className="p-3 rounded-full hover:bg-white/10 transition-colors cursor-pointer flex-shrink-0"
            >
              <Heart
                size={24}
                style={{
                  color: isLiked ? activeAccent.hex : '#9CA3AF',
                  fill: isLiked ? activeAccent.hex : 'transparent',
                }}
              />
            </button>
          </div>

          {/* Song Credits if available */}
          {(currentTrack.singers || currentTrack.composers || currentTrack.lyricists) && (
            <div className="w-full bg-white/5 border border-white/10 rounded-xl p-3 mb-4 text-xs text-gray-300 space-y-1">
              {currentTrack.singers && (
                <div>
                  <span className="text-gray-500 font-semibold mr-1.5">Singers:</span>
                  {currentTrack.singers}
                </div>
              )}
              {currentTrack.composers && (
                <div>
                  <span className="text-gray-500 font-semibold mr-1.5">Music:</span>
                  {currentTrack.composers}
                </div>
              )}
              {currentTrack.lyricists && (
                <div>
                  <span className="text-gray-500 font-semibold mr-1.5">Lyrics:</span>
                  {currentTrack.lyricists}
                </div>
              )}
            </div>
          )}

          {/* AI Insights Box */}
          {showSongInsights && (
            <div className="w-full bg-[#181822]/95 border border-purple-500/30 rounded-2xl p-4 mb-4 text-xs text-gray-200 shadow-xl animate-in fade-in duration-200">
              <div className="flex items-center gap-2 mb-2 font-bold text-sm text-purple-300">
                <Sparkles size={16} />
                <span>AI Lyric & Cultural Breakdown</span>
              </div>
              {loadingInsight ? (
                <div className="py-4 text-center text-gray-400">Analyzing composition & lyrics...</div>
              ) : (
                <div className="whitespace-pre-line leading-relaxed text-gray-300">{insightText}</div>
              )}
            </div>
          )}

          {/* Progress Bar */}
          <div className="w-full mb-4">
            <div className="relative flex items-center group py-2">
              <input
                type="range"
                min={0}
                max={duration || 100}
                value={currentTime}
                onChange={(e) => seek(parseFloat(e.target.value))}
                className="w-full h-1.5 bg-white/20 rounded-full outline-none cursor-pointer range-accent"
                style={{
                  background: `linear-gradient(to right, ${activeAccent.hex} 0%, ${activeAccent.hex} ${progressPercent}%, rgba(255,255,255,0.2) ${progressPercent}%, rgba(255,255,255,0.2) 100%)`,
                }}
              />
            </div>
            <div className="flex items-center justify-between text-xs text-gray-400 font-mono mt-1">
              <span>{formatTime(currentTime)}</span>
              <span>{formatTime(duration)}</span>
            </div>
          </div>

          {/* Controls Row */}
          <div className="flex items-center justify-between w-full max-w-md mb-4">
            <button
              onClick={toggleShuffle}
              className="p-2 text-gray-400 hover:text-white transition-colors cursor-pointer"
              title={`Shuffle: ${shuffleMode}`}
            >
              <Shuffle
                size={20}
                style={{ color: shuffleMode !== SHUFFLE_MODES.OFF ? activeAccent.hex : undefined }}
              />
            </button>

            <button
              onClick={prev}
              className="p-2.5 text-white hover:brightness-110 active:scale-[0.96] transition-all duration-150 cursor-pointer"
              title="Previous Track"
            >
              <SkipBack size={26} />
            </button>

            <button
              onClick={togglePlay}
              className="w-14 h-14 rounded-full flex items-center justify-center text-white shadow-2xl hover:brightness-110 active:scale-[0.96] transition-all duration-150 cursor-pointer"
              style={{ background: activeAccent.hex }}
              title={isPlaying ? 'Pause' : 'Play'}
            >
              {isPlaying ? (
                <Pause size={26} fill="white" />
              ) : (
                <Play size={26} fill="white" className="ml-1" />
              )}
            </button>

            <button
              onClick={next}
              className="p-2.5 text-white hover:brightness-110 active:scale-[0.96] transition-all duration-150 cursor-pointer"
              title="Next Track"
            >
              <SkipForward size={26} />
            </button>

            <button
              onClick={toggleRepeat}
              className="p-2 text-gray-400 hover:text-white transition-colors cursor-pointer"
              title={`Repeat: ${repeatMode}`}
            >
              {repeatMode === REPEAT_MODES.ONE ? (
                <Repeat1 size={20} style={{ color: activeAccent.hex }} />
              ) : (
                <Repeat
                  size={20}
                  style={{ color: repeatMode === REPEAT_MODES.ALL ? activeAccent.hex : undefined }}
                />
              )}
            </button>
          </div>

          {/* Speed & Volume bar */}
          <div className="flex items-center justify-between w-full max-w-sm pt-2 border-t border-white/10 text-xs text-gray-400">
            {/* Speed selector */}
            <div className="flex items-center gap-1.5">
              <span>Speed:</span>
              {[0.75, 1.0, 1.25, 1.5].map((s) => (
                <button
                  key={s}
                  onClick={() => setPlaybackSpeed(s)}
                  className={`px-2 py-0.5 rounded text-[11px] font-mono transition-colors cursor-pointer ${
                    speed === s ? 'bg-white text-black font-bold' : 'hover:bg-white/10 text-gray-400'
                  }`}
                >
                  {s}x
                </button>
              ))}
            </div>

            {/* Volume */}
            <div className="flex items-center gap-2">
              <button onClick={toggleMute} className="text-gray-400 hover:text-white cursor-pointer" title={isMuted ? 'Unmute' : 'Mute'}>
                {isMuted || volume === 0 ? <VolumeX size={16} /> : <Volume2 size={16} />}
              </button>
              <input
                type="range"
                min={0}
                max={1}
                step={0.01}
                value={isMuted ? 0 : volume}
                onChange={(e) => setVolume(parseFloat(e.target.value))}
                className="w-20 h-1 bg-white/20 rounded-full cursor-pointer range-accent outline-none"
                style={{
                  background: `linear-gradient(to right, ${activeAccent.hex} 0%, ${activeAccent.hex} ${
                    (isMuted ? 0 : volume) * 100
                  }%, rgba(255,255,255,0.2) ${(isMuted ? 0 : volume) * 100}%, rgba(255,255,255,0.2) 100%)`,
                }}
              />
            </div>
          </div>
        </div>

        {/* Right side: Embedded Synced Live Lyrics */}
        {showLyricsSide && (
          <div className="flex-1 md:flex-initial md:w-96 lg:w-[420px] h-full border-l border-white/10 bg-[#121216]/60 backdrop-blur-md">
            <LyricsPanel onClose={() => setShowLyricsSide(false)} />
          </div>
        )}
      </div>
    </div>
  );
}
