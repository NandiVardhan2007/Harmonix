import React, { useState, useEffect } from 'react';
import {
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
  Sliders,
  Moon,
  Maximize2,
  Heart,
  Download,
  Loader2,
  Music,
} from 'lucide-react';
import { usePlayer, SHUFFLE_MODES, REPEAT_MODES } from '../context/PlayerContext';
import { useAuth } from '../context/AuthContext';
import { useTheme } from '../context/ThemeContext';
import { StorageService } from '../services/storage';

function formatTime(seconds) {
  if (isNaN(seconds) || seconds < 0) return '0:00';
  const mins = Math.floor(seconds / 60);
  const secs = Math.floor(seconds % 60);
  return `${mins}:${secs < 10 ? '0' : ''}${secs}`;
}

export default function MiniPlayer() {
  const {
    currentTrack,
    isPlaying,
    isLoading,
    currentTime,
    duration,
    volume,
    isMuted,
    shuffleMode,
    repeatMode,
    togglePlay,
    seek,
    setVolume,
    toggleMute,
    next,
    prev,
    toggleShuffle,
    toggleRepeat,
    isLyricsOpen,
    setIsLyricsOpen,
    isQueueOpen,
    setIsQueueOpen,
    isEqualizerOpen,
    setIsEqualizerOpen,
    isSleepTimerOpen,
    setIsSleepTimerOpen,
    sleepTimerRemaining,
    setIsFullScreenNowPlaying,
  } = usePlayer();

  const { isAuthenticated, triggerAuthRequired } = useAuth();
  const { activeAccent } = useTheme();
  const [isLiked, setIsLiked] = useState(false);
  const [isDownloading, setIsDownloading] = useState(false);

  useEffect(() => {
    if (currentTrack) {
      setIsLiked(StorageService.isLiked(currentTrack.id));
    }
  }, [currentTrack]);

  const handleToggleLike = (e) => {
    e.stopPropagation();
    if (!currentTrack) return;
    const nextState = StorageService.toggleLike(currentTrack);
    setIsLiked(nextState);
  };

  const handleDownload = async (e) => {
    e.stopPropagation();
    if (!currentTrack || isDownloading) return;
    setIsDownloading(true);

    try {
      if (window.harmonixDesktop?.downloadTrack) {
        const res = await window.harmonixDesktop.downloadTrack({ track: currentTrack });
        if (res.success) {
          StorageService.recordDownload(currentTrack, res.path);
        }
      }
    } catch (err) {
      console.warn('Download failed:', err);
    } finally {
      setIsDownloading(false);
    }
  };

  const hasTrack = !!currentTrack;
  const progressPercent = duration > 0 ? (currentTime / duration) * 100 : 0;
  const displayTitle = currentTrack?.title || (isAuthenticated ? 'Harmonix Ready' : 'Sign In Required');
  const displayArtist =
    currentTrack?.artist ||
    (isAuthenticated
      ? 'Select any track from Home, Discover or Library to listen'
      : 'Connect your phone or sign in to stream lossless audio & lyrics');

  return (
    <footer className="h-20 bg-[#101014]/98 backdrop-blur-2xl border-t border-[#1E1E26] px-4 md:px-6 flex items-center justify-between z-40 select-none relative shadow-2xl">
      {/* Pinned Android-style Linear Progress Indicator */}
      <div className="absolute top-0 left-0 right-0 h-[2.5px] bg-[#1E1E28] overflow-hidden">
        <div
          className="h-full transition-all duration-150"
          style={{
            width: `${progressPercent}%`,
            background: activeAccent.hex,
            boxShadow: `0 0 10px ${activeAccent.hex}80`,
          }}
        />
      </div>

      {/* Dynamic ambient highlight glow */}
      <div
        className="absolute top-[2.5px] left-0 right-0 h-[1px] opacity-30 pointer-events-none"
        style={{
          background: `linear-gradient(90deg, transparent 0%, ${activeAccent.hex} 50%, transparent 100%)`,
        }}
      />

      {/* Left: Track Info & Quick Actions */}
      <div className="flex items-center gap-3.5 w-1/4 min-w-[220px]">
        <div
          onClick={() => hasTrack && setIsFullScreenNowPlaying(true)}
          className={`relative w-12 h-12 rounded-xl overflow-hidden flex-shrink-0 group shadow-md ${
            hasTrack ? 'cursor-pointer' : 'cursor-default'
          }`}
        >
          {currentTrack?.imageUrl ? (
            <img
              src={currentTrack.imageUrl}
              alt={displayTitle}
              className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-200"
            />
          ) : (
            <div
              className="w-full h-full flex items-center justify-center text-white/80 shadow-inner"
              style={{ background: `linear-gradient(135deg, ${activeAccent.hex}40, #181822)` }}
            >
              <Music size={18} style={{ color: activeAccent.hex }} />
            </div>
          )}
          {hasTrack && (
            <div className="absolute inset-0 bg-black/40 opacity-0 group-hover:opacity-100 flex items-center justify-center transition-opacity">
              <Maximize2 size={16} className="text-white" />
            </div>
          )}
        </div>

        <div className="truncate flex-1 min-w-0">
          <div
            onClick={() => hasTrack && setIsFullScreenNowPlaying(true)}
            className={`font-bold text-xs text-white truncate ${
              hasTrack ? 'hover:underline cursor-pointer' : ''
            }`}
            title={displayTitle}
          >
            {displayTitle}
          </div>
          <div className="text-[11px] text-gray-400 truncate mt-0.5" title={displayArtist}>
            {displayArtist}
          </div>
        </div>

        {hasTrack && (
          <>
            <button
              onClick={handleToggleLike}
              className="p-1.5 rounded-full hover:bg-[#20202A] text-gray-400 hover:text-white transition-colors cursor-pointer"
              title={isLiked ? 'Remove from Liked Songs' : 'Save to Liked Songs'}
            >
              <Heart
                size={17}
                style={{
                  color: isLiked ? activeAccent.hex : undefined,
                  fill: isLiked ? activeAccent.hex : 'transparent',
                }}
              />
            </button>

            <button
              onClick={handleDownload}
              disabled={isDownloading}
              className="p-1.5 rounded-full hover:bg-[#20202A] text-gray-400 hover:text-white transition-colors hidden sm:block cursor-pointer"
              title="Download 320kbps MP3 + LRC"
            >
              {isDownloading ? (
                <Loader2 size={15} className="animate-spin text-gray-300" />
              ) : (
                <Download size={15} />
              )}
            </button>
          </>
        )}
      </div>

      {/* Center: Playback Controls & Progress Bar */}
      <div className="flex flex-col items-center justify-center w-2/4 max-w-xl px-4">
        {/* Buttons */}
        <div className="flex items-center gap-4 mb-1">
          {/* Shuffle Button */}
          <button
            onClick={toggleShuffle}
            disabled={!hasTrack}
            className={`p-1.5 rounded-full transition-colors relative cursor-pointer disabled:opacity-40 disabled:cursor-not-allowed ${
              shuffleMode !== SHUFFLE_MODES.OFF ? 'text-white' : 'text-gray-400 hover:text-white'
            }`}
            title={`Shuffle: ${shuffleMode}`}
          >
            <Shuffle
              size={15}
              style={{ color: shuffleMode !== SHUFFLE_MODES.OFF ? activeAccent.hex : undefined }}
            />
          </button>

          {/* Previous Button */}
          <button
            onClick={prev}
            disabled={!hasTrack}
            className="p-1.5 rounded-full text-gray-300 hover:text-white hover:bg-[#20202A] transition-colors cursor-pointer disabled:opacity-40 disabled:cursor-not-allowed"
            title="Previous (Ctrl+Left)"
          >
            <SkipBack size={19} />
          </button>

          {/* Play / Pause with dynamic spinner when buffering */}
          <button
            onClick={togglePlay}
            disabled={isLoading && !isPlaying}
            className="w-9 h-9 rounded-full flex items-center justify-center text-white shadow-xl transition-all duration-150 hover:brightness-110 active:scale-[0.96] cursor-pointer"
            style={{ background: activeAccent.hex }}
            title={isPlaying ? 'Pause (Space)' : 'Play (Space)'}
          >
            {isLoading ? (
              <Loader2 size={17} className="animate-spin text-white" />
            ) : isPlaying ? (
              <Pause size={17} fill="white" />
            ) : (
              <Play size={17} fill="white" className="ml-0.5" />
            )}
          </button>

          {/* Next Button */}
          <button
            onClick={next}
            disabled={!hasTrack}
            className="p-1.5 rounded-full text-gray-300 hover:text-white hover:bg-[#20202A] transition-colors cursor-pointer disabled:opacity-40 disabled:cursor-not-allowed"
            title="Next (Ctrl+Right)"
          >
            <SkipForward size={19} />
          </button>

          {/* Repeat Button */}
          <button
            onClick={toggleRepeat}
            disabled={!hasTrack}
            className={`p-1.5 rounded-full transition-colors cursor-pointer disabled:opacity-40 disabled:cursor-not-allowed ${
              repeatMode !== REPEAT_MODES.OFF ? 'text-white' : 'text-gray-400 hover:text-white'
            }`}
            title={`Repeat: ${repeatMode}`}
          >
            {repeatMode === REPEAT_MODES.ONE ? (
              <Repeat1 size={16} style={{ color: activeAccent.hex }} />
            ) : (
              <Repeat
                size={15}
                style={{ color: repeatMode === REPEAT_MODES.ALL ? activeAccent.hex : undefined }}
              />
            )}
          </button>
        </div>

        {/* Progress Bar with timestamps */}
        <div className="w-full flex items-center gap-2.5 text-[10px] text-gray-400 font-mono">
          <span className="w-8 text-right tabular-nums">{formatTime(currentTime)}</span>
          <div className="relative flex-1 flex items-center group py-1">
            <input
              type="range"
              min={0}
              max={duration || 100}
              value={currentTime}
              disabled={!hasTrack}
              onChange={(e) => seek(parseFloat(e.target.value))}
              className="w-full h-1 bg-[#242430] rounded-full outline-none cursor-pointer range-accent disabled:opacity-50"
              style={{
                background: `linear-gradient(to right, ${activeAccent.hex} 0%, ${activeAccent.hex} ${progressPercent}%, #242430 ${progressPercent}%, #242430 100%)`,
              }}
            />
          </div>
          <span className="w-8 text-left tabular-nums">{formatTime(duration)}</span>
        </div>
      </div>

      {/* Right: Auxiliary Controls (Lyrics, Queue, EQ, Timer, Volume, Fullscreen) */}
      <div className="flex items-center justify-end gap-2 w-1/4 min-w-[200px]">
        {/* Synced Lyrics toggle */}
        <button
          onClick={() => {
            setIsLyricsOpen((prev) => {
              if (!prev) setIsQueueOpen(false);
              return !prev;
            });
          }}
          className={`p-2 rounded-full transition-colors cursor-pointer ${
            isLyricsOpen ? 'bg-[#282834] text-white' : 'text-gray-400 hover:text-white hover:bg-[#1E1E24]'
          }`}
          title="Live Synced Lyrics & AI Sing-Along"
        >
          <Mic2 size={17} style={{ color: isLyricsOpen ? activeAccent.hex : undefined }} />
        </button>

        {/* Queue toggle */}
        <button
          onClick={() => {
            setIsQueueOpen((prev) => {
              if (!prev) setIsLyricsOpen(false);
              return !prev;
            });
          }}
          className={`p-2 rounded-full transition-colors cursor-pointer ${
            isQueueOpen ? 'bg-[#282834] text-white' : 'text-gray-400 hover:text-white hover:bg-[#1E1E24]'
          }`}
          title="Play Queue"
        >
          <ListMusic size={17} style={{ color: isQueueOpen ? activeAccent.hex : undefined }} />
        </button>

        {/* Equalizer toggle */}
        <button
          onClick={() => setIsEqualizerOpen(!isEqualizerOpen)}
          className={`p-2 rounded-full transition-colors cursor-pointer ${
            isEqualizerOpen ? 'bg-[#282834] text-white' : 'text-gray-400 hover:text-white hover:bg-[#1E1E24]'
          }`}
          title="10-Band Equalizer & Bass Boost"
        >
          <Sliders size={17} style={{ color: isEqualizerOpen ? activeAccent.hex : undefined }} />
        </button>

        {/* Sleep Timer toggle */}
        <button
          onClick={() => setIsSleepTimerOpen(!isSleepTimerOpen)}
          className={`p-2 rounded-full transition-colors relative cursor-pointer ${
            sleepTimerRemaining !== null ? 'text-white' : 'text-gray-400 hover:text-white hover:bg-[#1E1E24]'
          }`}
          title={
            sleepTimerRemaining !== null
              ? `Sleep timer active: ${Math.ceil(sleepTimerRemaining / 60)} min`
              : 'Sleep Timer'
          }
        >
          <Moon size={17} style={{ color: sleepTimerRemaining !== null ? activeAccent.hex : undefined }} />
          {sleepTimerRemaining !== null && (
            <span
              className="absolute -top-1 -right-1 text-[8px] font-bold px-1 rounded-full text-white"
              style={{ background: activeAccent.hex }}
            >
              {Math.ceil(sleepTimerRemaining / 60)}m
            </span>
          )}
        </button>

        {/* Volume Controls */}
        <div className="flex items-center gap-1.5 ml-1">
          <button
            onClick={toggleMute}
            className="p-1.5 text-gray-400 hover:text-white transition-colors cursor-pointer"
            title={isMuted ? 'Unmute' : 'Mute'}
          >
            {isMuted || volume === 0 ? (
              <VolumeX size={17} />
            ) : volume < 0.5 ? (
              <Volume1 size={17} />
            ) : (
              <Volume2 size={17} />
            )}
          </button>
          <input
            type="range"
            min={0}
            max={1}
            step={0.01}
            value={isMuted ? 0 : volume}
            onChange={(e) => setVolume(parseFloat(e.target.value))}
            className="w-16 h-1 bg-[#2C2C35] rounded-full outline-none cursor-pointer"
            style={{
              background: `linear-gradient(to right, ${activeAccent.hex} 0%, ${activeAccent.hex} ${
                (isMuted ? 0 : volume) * 100
              }%, #2C2C35 ${(isMuted ? 0 : volume) * 100}%, #2C2C35 100%)`,
            }}
          />
        </div>

        {/* Fullscreen Expand */}
        <button
          onClick={() => setIsFullScreenNowPlaying(true)}
          className="p-2 text-gray-400 hover:text-white hover:bg-[#1E1E24] rounded-full transition-colors ml-1 cursor-pointer"
          title="Full Screen Now Playing"
        >
          <Maximize2 size={16} />
        </button>
      </div>
    </footer>
  );
}
