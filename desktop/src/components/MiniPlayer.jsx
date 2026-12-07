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

function formatRemainingTime(currentTime, duration) {
  if (isNaN(currentTime) || isNaN(duration) || duration <= 0) return '-0:00';
  const remaining = Math.max(0, duration - currentTime);
  const mins = Math.floor(remaining / 60);
  const secs = Math.floor(remaining % 60);
  return `-${mins}:${secs < 10 ? '0' : ''}${secs}`;
}

export default function MiniPlayer() {
  const {
    currentTrack,
    isPlaying,
    isLoading,
    playbackError,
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
    retryCurrentTrack,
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

  const { isAuthenticated } = useAuth();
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
      ? 'Select any song to listen'
      : 'Connect your phone or sign in to stream lossless audio');

  return (
    <footer className="h-[76px] apple-glass-player border-t border-white/[0.08] px-5 flex items-center justify-between z-40 select-none relative shadow-xl">
      {/* Top Hairline Accent Indicator */}
      <div className="absolute top-0 left-0 right-0 h-[2px] bg-white/[0.04]">
        <div
          className="h-full transition-all duration-150"
          style={{
            width: `${progressPercent}%`,
            background: activeAccent.hex,
            boxShadow: `0 0 8px ${activeAccent.glow}`,
          }}
        />
      </div>

      {/* Left: Track Info & Quick Actions */}
      <div className="flex items-center gap-3 w-1/4 min-w-[210px] max-w-[320px]">
        {/* Album Artwork Squircle */}
        <div
          onClick={() => hasTrack && setIsFullScreenNowPlaying(true)}
          className={`relative w-12 h-12 rounded-lg overflow-hidden flex-shrink-0 group shadow-md border border-white/[0.08] bg-white/[0.04] ${
            hasTrack ? 'cursor-pointer' : 'cursor-default'
          }`}
        >
          {currentTrack?.imageUrl ? (
            <img
              src={currentTrack.imageUrl}
              alt={displayTitle}
              className="w-full h-full object-cover group-hover:scale-[1.03] transition-transform duration-300"
            />
          ) : (
            <div
              className="w-full h-full flex items-center justify-center text-white/50"
              style={{ background: `linear-gradient(135deg, ${activeAccent.hex}30, #1C1C20)` }}
            >
              <Music size={18} style={{ color: activeAccent.hex }} />
            </div>
          )}
          {hasTrack && (
            <div className="absolute inset-0 bg-black/40 opacity-0 group-hover:opacity-100 flex items-center justify-center transition-opacity">
              <Maximize2 size={15} className="text-white" />
            </div>
          )}
        </div>

        {/* Title & Artist */}
        <div className="truncate flex-1 min-w-0">
          <div
            onClick={() => hasTrack && setIsFullScreenNowPlaying(true)}
            className={`font-semibold text-[13px] text-white truncate ${
              hasTrack ? 'hover:underline cursor-pointer' : ''
            }`}
            title={displayTitle}
          >
            {displayTitle}
          </div>
          {playbackError ? (
            <div role="status" aria-live="polite" className="flex items-center gap-1 mt-0.5 min-w-0 text-[11px] text-[#FF8794]">
              <span className="truncate" title={playbackError}>{playbackError}</span>
              <button
                type="button"
                onClick={(e) => { e.stopPropagation(); retryCurrentTrack(); }}
                className="min-w-[44px] h-8 px-2 rounded-md text-[11px] font-semibold text-white bg-white/[0.10] hover:bg-white/[0.16] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#FF7183]"
                aria-label="Retry playback"
                title="Retry playback"
              >
                Retry
              </button>
            </div>
          ) : (
            <div className="text-[12px] text-white/70 truncate mt-0.5" title={displayArtist}>
              {displayArtist}
            </div>
          )}
        </div>

        {/* Like & Download Actions */}
        {hasTrack && (
          <div className="flex items-center gap-1 flex-shrink-0">
            <button
              onClick={handleToggleLike}
              className="min-w-9 min-h-9 p-2 rounded-full hover:bg-white/[0.08] text-white/60 hover:text-white transition-all cursor-pointer active:scale-95"
              title={isLiked ? 'Remove from Liked' : 'Add to Liked'}
              aria-label={isLiked ? 'Remove from Liked Songs' : 'Add to Liked Songs'}
            >
              <Heart
                size={16}
                style={{
                  color: isLiked ? activeAccent.hex : undefined,
                  fill: isLiked ? activeAccent.hex : 'transparent',
                }}
              />
            </button>

            <button
              onClick={handleDownload}
              disabled={isDownloading}
              className="min-w-9 min-h-9 p-2 rounded-full hover:bg-white/[0.08] text-white/60 hover:text-white transition-all hidden xl:block cursor-pointer"
              title="Download Lossless MP3"
              aria-label="Download track"
            >
              {isDownloading ? (
                <Loader2 size={15} className="animate-spin text-white/80" />
              ) : (
                <Download size={15} />
              )}
            </button>
          </div>
        )}
      </div>

      {/* Center: Playback Controls & Scrubber */}
      <div className="flex flex-col items-center justify-center w-2/4 max-w-xl px-4">
        {/* Buttons */}
        <div className="flex items-center gap-4 mb-1">
          {/* Shuffle Button */}
          <button
            onClick={toggleShuffle}
            disabled={!hasTrack}
            className={`p-1.5 rounded-full transition-colors relative cursor-pointer disabled:opacity-30 disabled:cursor-not-allowed ${
              shuffleMode !== SHUFFLE_MODES.OFF ? 'text-white' : 'text-white/50 hover:text-white'
            }`}
            title={`Shuffle: ${shuffleMode}`}
            aria-label={`Shuffle ${shuffleMode.toLowerCase()}`}
          >
            <Shuffle
              size={15}
              style={{ color: shuffleMode !== SHUFFLE_MODES.OFF ? activeAccent.hex : undefined }}
            />
            {shuffleMode !== SHUFFLE_MODES.OFF && (
              <span
                className="absolute bottom-0 left-1/2 -translate-x-1/2 w-1 h-1 rounded-full"
                style={{ background: activeAccent.hex }}
              />
            )}
          </button>

          {/* Previous Button */}
          <button
            onClick={prev}
            disabled={!hasTrack}
            className="p-1.5 rounded-full text-white/80 hover:text-white hover:bg-white/[0.08] transition-all cursor-pointer disabled:opacity-30 disabled:cursor-not-allowed active:scale-95"
            title="Previous (Ctrl+Left)"
            aria-label="Previous track"
          >
            <SkipBack size={18} fill="currentColor" />
          </button>

          {/* Primary Play/Pause Button */}
          <button
            onClick={togglePlay}
            disabled={isLoading && !isPlaying}
            className="w-9 h-9 rounded-full flex items-center justify-center text-white shadow-md transition-all hover:scale-105 active:scale-95 cursor-pointer"
            style={{ background: activeAccent.hex }}
            title={isPlaying ? 'Pause (Space)' : 'Play (Space)'}
            aria-label={isPlaying ? 'Pause playback' : playbackError ? 'Retry playback' : 'Start playback'}
          >
            {isLoading ? (
              <Loader2 size={16} className="animate-spin text-white" />
            ) : isPlaying ? (
              <Pause size={16} fill="white" strokeWidth={0} />
            ) : (
              <Play size={16} fill="white" strokeWidth={0} className="ml-0.5" />
            )}
          </button>

          {/* Next Button */}
          <button
            onClick={next}
            disabled={!hasTrack}
            className="p-1.5 rounded-full text-white/80 hover:text-white hover:bg-white/[0.08] transition-all cursor-pointer disabled:opacity-30 disabled:cursor-not-allowed active:scale-95"
            title="Next (Ctrl+Right)"
            aria-label="Next track"
          >
            <SkipForward size={18} fill="currentColor" />
          </button>

          {/* Repeat Button */}
          <button
            onClick={toggleRepeat}
            disabled={!hasTrack}
            className={`p-1.5 rounded-full transition-colors relative cursor-pointer disabled:opacity-30 disabled:cursor-not-allowed ${
              repeatMode !== REPEAT_MODES.OFF ? 'text-white' : 'text-white/50 hover:text-white'
            }`}
            title={`Repeat: ${repeatMode}`}
            aria-label={`Repeat ${repeatMode.toLowerCase()}`}
          >
            {repeatMode === REPEAT_MODES.ONE ? (
              <Repeat1 size={16} style={{ color: activeAccent.hex }} />
            ) : (
              <Repeat
                size={15}
                style={{ color: repeatMode === REPEAT_MODES.ALL ? activeAccent.hex : undefined }}
              />
            )}
            {repeatMode !== REPEAT_MODES.OFF && (
              <span
                className="absolute bottom-0 left-1/2 -translate-x-1/2 w-1 h-1 rounded-full"
                style={{ background: activeAccent.hex }}
              />
            )}
          </button>
        </div>

        {/* Apple Scrubber Bar with Elapsed & Remaining Time */}
        <div className="w-full flex items-center gap-2.5 text-[11px] text-white/40 font-mono">
          <span className="w-9 text-right tabular-nums">{formatTime(currentTime)}</span>
          <div className="relative flex-1 flex items-center group py-1">
            <input
              type="range"
              min={0}
              max={duration || 100}
              value={currentTime}
              disabled={!hasTrack}
              onChange={(e) => seek(parseFloat(e.target.value))}
              className="w-full h-1 bg-white/[0.12] rounded-full outline-none cursor-pointer range-accent disabled:opacity-30"
              aria-label="Track position"
              style={{
                background: `linear-gradient(to right, ${activeAccent.hex} 0%, ${activeAccent.hex} ${progressPercent}%, rgba(255, 255, 255, 0.12) ${progressPercent}%, rgba(255, 255, 255, 0.12) 100%)`,
              }}
            />
          </div>
          <span className="w-9 text-left tabular-nums">{formatRemainingTime(currentTime, duration)}</span>
        </div>
      </div>

      {/* Right: Auxiliary Controls */}
      <div className="flex items-center justify-end gap-1.5 w-1/4 min-w-[200px]">
        {/* Synced Lyrics toggle */}
        <button
          onClick={() => {
            setIsLyricsOpen((prev) => {
              if (!prev) setIsQueueOpen(false);
              return !prev;
            });
          }}
          className={`p-2 rounded-lg transition-all cursor-pointer ${
            isLyricsOpen ? 'bg-white/[0.14] text-white' : 'text-white/50 hover:text-white hover:bg-white/[0.06]'
          }`}
          title="Synced Lyrics"
        >
          <Mic2 size={16} style={{ color: isLyricsOpen ? activeAccent.hex : undefined }} />
        </button>

        {/* Play Queue toggle */}
        <button
          onClick={() => {
            setIsQueueOpen((prev) => {
              if (!prev) setIsLyricsOpen(false);
              return !prev;
            });
          }}
          className={`p-2 rounded-lg transition-all cursor-pointer ${
            isQueueOpen ? 'bg-white/[0.14] text-white' : 'text-white/50 hover:text-white hover:bg-white/[0.06]'
          }`}
          title="Playing Next Queue"
        >
          <ListMusic size={16} style={{ color: isQueueOpen ? activeAccent.hex : undefined }} />
        </button>

        {/* Equalizer toggle */}
        <button
          onClick={() => setIsEqualizerOpen(!isEqualizerOpen)}
          className={`p-2 rounded-lg transition-all cursor-pointer ${
            isEqualizerOpen ? 'bg-white/[0.14] text-white' : 'text-white/50 hover:text-white hover:bg-white/[0.06]'
          }`}
          title="Equalizer"
        >
          <Sliders size={16} style={{ color: isEqualizerOpen ? activeAccent.hex : undefined }} />
        </button>

        {/* Sleep Timer toggle */}
        <button
          onClick={() => setIsSleepTimerOpen(!isSleepTimerOpen)}
          className={`p-2 rounded-lg transition-all relative cursor-pointer ${
            sleepTimerRemaining !== null ? 'text-white bg-white/[0.14]' : 'text-white/50 hover:text-white hover:bg-white/[0.06]'
          }`}
          title={
            sleepTimerRemaining !== null
              ? `Sleep Timer: ${Math.ceil(sleepTimerRemaining / 60)}m`
              : 'Sleep Timer'
          }
        >
          <Moon size={16} style={{ color: sleepTimerRemaining !== null ? activeAccent.hex : undefined }} />
          {sleepTimerRemaining !== null && (
            <span
              className="absolute -top-1 -right-1 text-[8px] font-bold px-1 rounded-full text-white"
              style={{ background: activeAccent.hex }}
            >
              {Math.ceil(sleepTimerRemaining / 60)}m
            </span>
          )}
        </button>

        {/* Volume Slider with Apple style */}
        <div className="flex items-center gap-1.5 ml-1">
          <button
            onClick={toggleMute}
            className="p-1.5 text-white/50 hover:text-white transition-colors cursor-pointer"
            title={isMuted ? 'Unmute' : 'Mute'}
          >
            {isMuted || volume === 0 ? (
              <VolumeX size={16} />
            ) : volume < 0.5 ? (
              <Volume1 size={16} />
            ) : (
              <Volume2 size={16} />
            )}
          </button>
          <input
            type="range"
            min={0}
            max={1}
            step={0.01}
            value={isMuted ? 0 : volume}
            onChange={(e) => setVolume(parseFloat(e.target.value))}
            className="w-16 h-1 bg-white/[0.12] rounded-full outline-none cursor-pointer"
            style={{
              background: `linear-gradient(to right, #FFFFFF 0%, #FFFFFF ${
                (isMuted ? 0 : volume) * 100
              }%, rgba(255, 255, 255, 0.12) ${(isMuted ? 0 : volume) * 100}%, rgba(255, 255, 255, 0.12) 100%)`,
            }}
          />
        </div>

        {/* Fullscreen Player toggle */}
        <button
          onClick={() => setIsFullScreenNowPlaying(true)}
          className="p-2 text-white/50 hover:text-white hover:bg-white/[0.06] rounded-lg transition-colors ml-0.5 cursor-pointer"
          title="Full Screen View"
        >
          <Maximize2 size={15} />
        </button>
      </div>
    </footer>
  );
}
