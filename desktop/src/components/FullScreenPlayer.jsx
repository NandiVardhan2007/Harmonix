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
  Loader2,
  Volume2,
  VolumeX,
  Volume1,
  Mic2,
  Heart,
  Sparkles,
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
    isLoading,
    playbackError,
    currentTime,
    duration,
    volume,
    isMuted,
    speed,
    shuffleMode,
    repeatMode,
    togglePlay,
    retryCurrentTrack,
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
    <div className="fixed inset-0 z-50 bg-[#121214] select-none flex flex-col overflow-hidden animate-in fade-in zoom-in-95 duration-200">
      {/* Dynamic ambient mesh gradient */}
      <div
        className="absolute inset-0 opacity-25 pointer-events-none transition-all duration-700 blur-3xl"
        style={{
          background: ambientColor
            ? `radial-gradient(circle at 25% 25%, ${ambientColor} 0%, transparent 60%), radial-gradient(circle at 75% 75%, ${activeAccent.hex} 0%, transparent 65%)`
            : `radial-gradient(circle at 50% 50%, ${activeAccent.hex}25 0%, transparent 70%)`,
        }}
      />

      {/* Header */}
      <header className="h-14 px-6 md:px-8 flex items-center justify-between z-10 border-b border-white/[0.06] flex-shrink-0">
        <button
          onClick={onClose}
          className="p-1.5 rounded-full hover:bg-white/[0.08] text-white/60 hover:text-white transition-colors cursor-pointer"
          title="Collapse"
        >
          <ChevronDown size={22} />
        </button>

        <div className="text-center truncate px-4">
          <div className="text-[10px] font-semibold text-white/40 uppercase tracking-wider">
            Playing From
          </div>
          <div className="text-xs font-medium text-white/90 tracking-tight truncate max-w-sm">
            {currentTrack.album || 'Harmonix Music'}
          </div>
        </div>

        <div className="flex items-center gap-2">
          {/* Lyrics toggle */}
          <button
            onClick={() => setShowLyricsSide(!showLyricsSide)}
            className={`flex items-center gap-1.5 px-3 py-1 rounded-full text-xs font-medium transition-all cursor-pointer ${
              showLyricsSide
                ? 'bg-white text-black font-semibold shadow-xs'
                : 'bg-white/[0.08] text-white/70 hover:text-white'
            }`}
          >
            <Mic2 size={13} style={{ color: showLyricsSide ? '#000000' : activeAccent.hex }} />
            <span>Lyrics</span>
          </button>

          {/* AI Insights toggle */}
          <button
            onClick={handleFetchInsight}
            className={`flex items-center gap-1.5 px-3 py-1 rounded-full text-xs font-medium transition-all cursor-pointer ${
              showSongInsights
                ? 'bg-white text-black font-semibold shadow-xs'
                : 'bg-white/[0.08] text-white/70 hover:text-white'
            }`}
          >
            <Sparkles size={13} style={{ color: showSongInsights ? '#000000' : activeAccent.hex }} />
            <span>AI Breakdown</span>
          </button>
        </div>
      </header>

      {/* Main Content Area */}
      <div className="flex-1 flex overflow-hidden z-10">
        {/* Left / Center: Artwork, Metadata & Playback Controls */}
        <div
          className={`flex-1 flex flex-col items-center justify-center p-6 md:p-8 max-w-2xl mx-auto overflow-y-auto pb-12 scrollbar-none ${
            showLyricsSide ? 'hidden md:flex' : 'flex'
          }`}
        >
          {/* Cover Artwork Squircle */}
          <div className="relative w-64 h-64 md:w-80 md:h-80 max-h-[36vh] aspect-square rounded-2xl overflow-hidden shadow-2xl mb-6 group flex-shrink-0 border border-white/[0.10]">
            {currentTrack.imageUrl ? (
              <img
                src={currentTrack.imageUrl}
                alt={currentTrack.title}
                className="w-full h-full object-cover"
              />
            ) : (
              <div className="w-full h-full bg-white/[0.04] flex items-center justify-center text-white/40">
                <Music size={64} />
              </div>
            )}
          </div>

          {/* Song Metadata & Heart */}
          <div className="w-full flex items-center justify-between mb-4">
            <div className="truncate pr-4">
              <h1 className="text-xl md:text-2xl font-bold text-white tracking-tight truncate">
                {currentTrack.title}
              </h1>
              <p className="text-sm md:text-base text-white/60 font-medium truncate mt-0.5">
                {currentTrack.artist}
              </p>
              {playbackError && (
                <div role="alert" aria-live="assertive" className="flex items-center gap-2 mt-2 text-xs text-[#FF8794]">
                  <span className="truncate" title={playbackError}>{playbackError}</span>
                  <button
                    type="button"
                    onClick={retryCurrentTrack}
                    className="min-w-[44px] h-8 px-2 rounded-md text-[11px] font-semibold text-white bg-white/[0.10] hover:bg-white/[0.16] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#FF7183]"
                    aria-label="Retry playback"
                  >
                    Retry
                  </button>
                </div>
              )}
              {currentTrack.year && (
                <span className="text-xs text-white/40 font-mono mt-0.5 inline-block">
                  {currentTrack.year}
                </span>
              )}
            </div>

            <button
              onClick={handleToggleLike}
              className="p-2.5 rounded-full hover:bg-white/[0.08] transition-all cursor-pointer flex-shrink-0"
            >
              <Heart
                size={22}
                style={{
                  color: isLiked ? activeAccent.hex : 'rgba(255, 255, 255, 0.4)',
                  fill: isLiked ? activeAccent.hex : 'transparent',
                }}
              />
            </button>
          </div>

          {/* Credits box if available */}
          {(currentTrack.singers || currentTrack.composers || currentTrack.lyricists) && (
            <div className="w-full bg-white/[0.04] border border-white/[0.06] rounded-xl p-3 mb-4 text-xs text-white/70 space-y-1">
              {currentTrack.singers && (
                <div>
                  <span className="text-white/40 font-medium mr-1.5">Singers:</span>
                  {currentTrack.singers}
                </div>
              )}
              {currentTrack.composers && (
                <div>
                  <span className="text-white/40 font-medium mr-1.5">Music:</span>
                  {currentTrack.composers}
                </div>
              )}
              {currentTrack.lyricists && (
                <div>
                  <span className="text-white/40 font-medium mr-1.5">Lyrics:</span>
                  {currentTrack.lyricists}
                </div>
              )}
            </div>
          )}

          {/* AI Insights Sheet */}
          {showSongInsights && (
            <div className="w-full apple-glass-modal rounded-2xl p-4 mb-4 text-xs text-white/80 shadow-xl animate-in fade-in duration-200">
              <div className="flex items-center gap-2 mb-2 font-semibold text-sm text-white">
                <Sparkles size={15} style={{ color: activeAccent.hex }} />
                <span>AI Lyric &amp; Cultural Breakdown</span>
              </div>
              {loadingInsight ? (
                <div className="py-3 text-center text-white/40">Analyzing track metadata...</div>
              ) : (
                <div className="whitespace-pre-line leading-relaxed text-white/70">{insightText}</div>
              )}
            </div>
          )}

          {/* Scrubber Bar */}
          <div className="w-full mb-4">
            <div className="relative flex items-center group py-2">
              <input
                type="range"
                min={0}
                max={duration || 100}
                value={currentTime}
                onChange={(e) => seek(parseFloat(e.target.value))}
                className="w-full h-1.5 bg-white/[0.14] rounded-full outline-none cursor-pointer range-accent"
                style={{
                  background: `linear-gradient(to right, ${activeAccent.hex} 0%, ${activeAccent.hex} ${progressPercent}%, rgba(255, 255, 255, 0.14) ${progressPercent}%, rgba(255, 255, 255, 0.14) 100%)`,
                }}
              />
            </div>
            <div className="flex items-center justify-between text-xs text-white/40 font-mono mt-0.5">
              <span>{formatTime(currentTime)}</span>
              <span>{formatTime(duration)}</span>
            </div>
          </div>

          {/* Transport Controls */}
          <div className="flex items-center justify-between w-full max-w-sm mb-4">
            <button
              onClick={toggleShuffle}
              className="p-2 text-white/50 hover:text-white transition-colors cursor-pointer"
              title={`Shuffle: ${shuffleMode}`}
            >
              <Shuffle
                size={18}
                style={{ color: shuffleMode !== SHUFFLE_MODES.OFF ? activeAccent.hex : undefined }}
              />
            </button>

            <button
              onClick={prev}
              className="p-2 text-white hover:opacity-80 active:scale-95 transition-all cursor-pointer"
              title="Previous"
            >
              <SkipBack size={24} fill="currentColor" strokeWidth={0} />
            </button>

            <button
              onClick={togglePlay}
              disabled={isLoading && !isPlaying}
              className="w-13 h-13 rounded-full flex items-center justify-center text-white shadow-xl hover:scale-105 active:scale-95 transition-all cursor-pointer"
              style={{ background: activeAccent.hex }}
              title={isPlaying ? 'Pause' : 'Play'}
              aria-label={isPlaying ? 'Pause playback' : playbackError ? 'Retry playback' : 'Start playback'}
            >
              {isLoading ? (
                <Loader2 size={24} className="animate-spin text-white" />
              ) : isPlaying ? (
                <Pause size={24} fill="white" strokeWidth={0} />
              ) : (
                <Play size={24} fill="white" strokeWidth={0} className="ml-0.5" />
              )}
            </button>

            <button
              onClick={next}
              className="p-2 text-white hover:opacity-80 active:scale-95 transition-all cursor-pointer"
              title="Next"
            >
              <SkipForward size={24} fill="currentColor" strokeWidth={0} />
            </button>

            <button
              onClick={toggleRepeat}
              className="p-2 text-white/50 hover:text-white transition-colors cursor-pointer"
              title={`Repeat: ${repeatMode}`}
            >
              {repeatMode === REPEAT_MODES.ONE ? (
                <Repeat1 size={18} style={{ color: activeAccent.hex }} />
              ) : (
                <Repeat
                  size={18}
                  style={{ color: repeatMode === REPEAT_MODES.ALL ? activeAccent.hex : undefined }}
                />
              )}
            </button>
          </div>

          {/* Speed & Volume bar */}
          <div className="flex items-center justify-between w-full max-w-sm pt-3 border-t border-white/[0.08] text-xs text-white/40">
            {/* Speed selector */}
            <div className="flex items-center gap-1.5">
              <span>Speed:</span>
              {[0.75, 1.0, 1.25, 1.5].map((s) => (
                <button
                  key={s}
                  onClick={() => setPlaybackSpeed(s)}
                  className={`px-2 py-0.5 rounded text-[11px] font-mono transition-colors cursor-pointer ${
                    speed === s ? 'bg-white text-black font-semibold' : 'hover:bg-white/10 text-white/60'
                  }`}
                >
                  {s}x
                </button>
              ))}
            </div>

            {/* Volume */}
            <div className="flex items-center gap-2">
              <button onClick={toggleMute} className="text-white/50 hover:text-white cursor-pointer" title={isMuted ? 'Unmute' : 'Mute'}>
                {isMuted || volume === 0 ? <VolumeX size={15} /> : <Volume2 size={15} />}
              </button>
              <input
                type="range"
                min={0}
                max={1}
                step={0.01}
                value={isMuted ? 0 : volume}
                onChange={(e) => setVolume(parseFloat(e.target.value))}
                className="w-20 h-1 bg-white/[0.14] rounded-full cursor-pointer range-accent outline-none"
                style={{
                  background: `linear-gradient(to right, #FFFFFF 0%, #FFFFFF ${
                    (isMuted ? 0 : volume) * 100
                  }%, rgba(255, 255, 255, 0.14) ${(isMuted ? 0 : volume) * 100}%, rgba(255, 255, 255, 0.14) 100%)`,
                }}
              />
            </div>
          </div>
        </div>

        {/* Right side: Apple Synced Live Lyrics Panel */}
        {showLyricsSide && (
          <div className="flex-1 md:flex-initial md:w-96 lg:w-[440px] h-full border-l border-white/[0.08] bg-black/20 backdrop-blur-xl">
            <LyricsPanel onClose={() => setShowLyricsSide(false)} />
          </div>
        )}
      </div>
    </div>
  );
}
