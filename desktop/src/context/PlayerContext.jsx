import React, { createContext, useContext, useState, useEffect, useRef } from 'react';
import { SaavnService } from '../services/saavn';
import { YouTubeService } from '../services/youtube';
import { AudiusService } from '../services/audius';
import { StorageService } from '../services/storage';
import { EqualizerEngine } from '../services/equalizer';
import { AuthService } from '../services/auth';
import { useTheme } from './ThemeContext';

const PlayerContext = createContext();

export const REPEAT_MODES = {
  OFF: 'OFF',
  ALL: 'ALL',
  ONE: 'ONE',
};

export const SHUFFLE_MODES = {
  OFF: 'OFF',
  ON: 'ON',
  SMART: 'SMART',
};

export function PlayerProvider({ children }) {
  const { setCurrentArtworkUrl, settings } = useTheme();

  const [currentTrack, setCurrentTrack] = useState(null);
  const [queue, setQueue] = useState([]);
  const [originalQueue, setOriginalQueue] = useState([]);
  const [currentIndex, setCurrentIndex] = useState(-1);

  const [isPlaying, setIsPlaying] = useState(false);
  const [isLoading, setIsLoading] = useState(false);
  const [currentTime, setCurrentTime] = useState(0);
  const [duration, setDuration] = useState(0);
  const [bufferedTime, setBufferedTime] = useState(0);

  const [volume, setVolumeState] = useState(1.0);
  const [isMuted, setIsMuted] = useState(false);
  const [speed, setSpeedState] = useState(1.0);

  const [shuffleMode, setShuffleMode] = useState(SHUFFLE_MODES.OFF);
  const [repeatMode, setRepeatMode] = useState(REPEAT_MODES.OFF);

  // Modals & Panels state
  const [isFullScreenNowPlaying, setIsFullScreenNowPlaying] = useState(false);
  const [isLyricsOpen, setIsLyricsOpen] = useState(false);
  const [isQueueOpen, setIsQueueOpen] = useState(false);
  const [isEqualizerOpen, setIsEqualizerOpen] = useState(false);
  const [isSleepTimerOpen, setIsSleepTimerOpen] = useState(false);
  const [sleepTimerRemaining, setSleepTimerRemaining] = useState(null);

  const audioRef = useRef(null);
  const sleepTimerRef = useRef(null);
  const prefetchCache = useRef(new Map());

  // Setup HTML5 audio element attached to document DOM
  useEffect(() => {
    let audio = document.getElementById('harmonix-audio-player');
    if (!audio) {
      audio = document.createElement('audio');
      audio.id = 'harmonix-audio-player';
      audio.style.display = 'none';
      audio.crossOrigin = 'anonymous';
      audio.preload = 'auto';
      document.body.appendChild(audio);
    }
    audioRef.current = audio;

    const handlePlay = () => {
      setIsPlaying(true);
      if (EqualizerEngine.isInitialized) {
        EqualizerEngine.resume();
      }
      if ('mediaSession' in navigator) {
        navigator.mediaSession.playbackState = 'playing';
      }
    };

    const handlePause = () => {
      setIsPlaying(false);
      if ('mediaSession' in navigator) {
        navigator.mediaSession.playbackState = 'paused';
      }
    };

    const handleTimeUpdate = () => {
      setCurrentTime(audio.currentTime);
      if (audio.buffered.length > 0) {
        setBufferedTime(audio.buffered.end(audio.buffered.length - 1));
      }
    };

    const handleLoadedMetadata = () => {
      const dur = audio.duration || 0;
      setDuration(dur);
      setIsLoading(false);
      if ('mediaSession' in navigator && typeof navigator.mediaSession.setPositionState === 'function' && dur > 0) {
        try {
          navigator.mediaSession.setPositionState({
            duration: Math.max(0, dur),
            playbackRate: audio.playbackRate || 1.0,
            position: Math.min(Math.max(0, audio.currentTime), dur),
          });
        } catch (e) {}
      }
    };

    const handleWaiting = () => setIsLoading(true);
    const handleCanPlay = () => setIsLoading(false);
    const handleEnded = () => handleTrackEnd();
    const handleError = (e) => {
      console.warn('Audio playback error:', e);
      setIsLoading(false);
      setTimeout(() => next(), 500);
    };

    audio.addEventListener('play', handlePlay);
    audio.addEventListener('pause', handlePause);
    audio.addEventListener('timeupdate', handleTimeUpdate);
    audio.addEventListener('loadedmetadata', handleLoadedMetadata);
    audio.addEventListener('waiting', handleWaiting);
    audio.addEventListener('canplay', handleCanPlay);
    audio.addEventListener('ended', handleEnded);
    audio.addEventListener('error', handleError);

    return () => {
      audio.removeEventListener('play', handlePlay);
      audio.removeEventListener('pause', handlePause);
      audio.removeEventListener('timeupdate', handleTimeUpdate);
      audio.removeEventListener('loadedmetadata', handleLoadedMetadata);
      audio.removeEventListener('waiting', handleWaiting);
      audio.removeEventListener('canplay', handleCanPlay);
      audio.removeEventListener('ended', handleEnded);
      audio.removeEventListener('error', handleError);
      audio.pause();
      audio.src = '';
      if (audio.parentNode) {
        audio.parentNode.removeChild(audio);
      }
    };
  }, []);

  // Update MediaSession & Document Title for Windows SMTC, Control Center, and Notch detection
  useEffect(() => {
    if (!('mediaSession' in navigator)) return;

    if (!currentTrack) {
      navigator.mediaSession.metadata = null;
      navigator.mediaSession.playbackState = 'none';
      document.title = 'Harmonix';
      return;
    }

    // Set Window Title so Notch apps tracking window names detect Harmonix instantly
    document.title = `${currentTrack.title || 'Harmonix'} · ${currentTrack.artist || 'Artist'}`;

    // Update MediaMetadata for Windows 10/11 Control Center and SMTC
    navigator.mediaSession.metadata = new MediaMetadata({
      title: currentTrack.title || 'Harmonix Music',
      artist: currentTrack.artist || 'Harmonix',
      album: currentTrack.album || currentTrack.title || 'Harmonix',
      artwork: currentTrack.imageUrl
        ? [
            { src: currentTrack.imageUrl, sizes: '96x96', type: 'image/jpeg' },
            { src: currentTrack.imageUrl, sizes: '128x128', type: 'image/jpeg' },
            { src: currentTrack.imageUrl, sizes: '256x256', type: 'image/jpeg' },
            { src: currentTrack.imageUrl, sizes: '512x512', type: 'image/jpeg' },
          ]
        : [],
    });

    try {
      navigator.mediaSession.setActionHandler('play', () => {
        if (audioRef.current && audioRef.current.paused) {
          audioRef.current.play().catch(() => {});
        } else {
          togglePlay();
        }
      });
      navigator.mediaSession.setActionHandler('pause', () => {
        if (audioRef.current && !audioRef.current.paused) {
          audioRef.current.pause();
        } else {
          togglePlay();
        }
      });
      navigator.mediaSession.setActionHandler('previoustrack', () => prev());
      navigator.mediaSession.setActionHandler('nexttrack', () => next());
      navigator.mediaSession.setActionHandler('seekto', (details) => {
        if (details.seekTime !== undefined) seek(details.seekTime);
      });
      navigator.mediaSession.setActionHandler('seekbackward', (details) => {
        const skip = details.seekOffset || 10;
        seek(Math.max(0, (audioRef.current?.currentTime || 0) - skip));
      });
      navigator.mediaSession.setActionHandler('seekforward', (details) => {
        const skip = details.seekOffset || 10;
        seek(Math.min(duration || 0, (audioRef.current?.currentTime || 0) + skip));
      });
      navigator.mediaSession.setActionHandler('stop', () => {
        if (audioRef.current) {
          audioRef.current.pause();
          audioRef.current.currentTime = 0;
        }
      });
    } catch (e) {
      console.warn('MediaSession handler registration notice:', e);
    }
  }, [currentTrack]);

  // Synchronize playback state with Windows SMTC Control Center & Notch
  useEffect(() => {
    if ('mediaSession' in navigator) {
      navigator.mediaSession.playbackState = isPlaying
        ? 'playing'
        : currentTrack
        ? 'paused'
        : 'none';
    }
  }, [isPlaying, currentTrack]);

  // Synchronize timeline position state with Windows SMTC Control Center & Notch
  useEffect(() => {
    if (
      'mediaSession' in navigator &&
      typeof navigator.mediaSession.setPositionState === 'function' &&
      duration > 0 &&
      currentTime >= 0
    ) {
      try {
        navigator.mediaSession.setPositionState({
          duration: Math.max(0, duration),
          playbackRate: speed || 1.0,
          position: Math.min(Math.max(0, currentTime), duration),
        });
      } catch (e) {}
    }
  }, [currentTime, duration, speed]);

  // Keep theme artwork updated
  useEffect(() => {
    if (currentTrack) {
      setCurrentArtworkUrl(currentTrack.imageUrl);
      StorageService.addToHistory(currentTrack);
    }
  }, [currentTrack]);

  // Pre-resolve next track ahead of time for 0ms gapless start
  useEffect(() => {
    if (currentIndex >= 0 && currentIndex < queue.length - 1) {
      const nextTrack = queue[currentIndex + 1];
      if (nextTrack && !nextTrack.streamUrl) {
        resolveTrack(nextTrack).then((resolved) => {
          if (resolved.streamUrl) {
            prefetchCache.current.set(resolved.id, resolved.streamUrl);
          }
        });
      }
    }
  }, [currentIndex, queue]);

  const resolveTrack = async (track) => {
    if (!track) return track;
    if (prefetchCache.current.has(track.id)) {
      return { ...track, streamUrl: prefetchCache.current.get(track.id) };
    }
    if (track.source === 'audius') {
      return await AudiusService.resolve(track);
    } else if (track.source === 'youtube') {
      return await YouTubeService.resolve(track);
    } else {
      return await SaavnService.resolve(track, settings.streamingQuality === '96');
    }
  };

  const ensureAuthenticated = () => {
    if (!AuthService.getCurrentUser()) {
      window.dispatchEvent(
        new CustomEvent('harmonix:auth-required', {
          detail: { message: 'Sign in or link your phone to stream music and lyrics.' },
        })
      );
      return false;
    }
    return true;
  };

  const playTrackInternal = async (track) => {
    if (!track) return;
    if (!ensureAuthenticated()) return;
    setIsLoading(true);
    setCurrentTrack(track);

    const resolved = await resolveTrack(track);
    setCurrentTrack(resolved);

    if (resolved.streamUrl && audioRef.current) {
      audioRef.current.src = resolved.streamUrl;
      audioRef.current.playbackRate = speed;
      audioRef.current
        .play()
        .then(() => {
          setIsLoading(false);
          setIsPlaying(true);
          if ('mediaSession' in navigator) {
            navigator.mediaSession.playbackState = 'playing';
          }
        })
        .catch((err) => {
          console.warn('Playback start error:', err);
          setIsLoading(false);
        });
    } else {
      setIsLoading(false);
    }
  };

  const playTrack = (track) => {
    if (!ensureAuthenticated()) return;
    setQueue([track]);
    setOriginalQueue([track]);
    setCurrentIndex(0);
    playTrackInternal(track);
  };

  const playQueue = (tracks, startIndex = 0) => {
    if (!ensureAuthenticated()) return;
    if (!tracks || tracks.length === 0) return;
    const clampedIndex = Math.max(0, Math.min(startIndex, tracks.length - 1));

    if (shuffleMode !== SHUFFLE_MODES.OFF) {
      const selected = tracks[clampedIndex];
      const others = tracks.filter((_, i) => i !== clampedIndex);
      const shuffled = [selected, ...shuffleArray(others)];
      setOriginalQueue(tracks);
      setQueue(shuffled);
      setCurrentIndex(0);
      playTrackInternal(selected);
    } else {
      setOriginalQueue(tracks);
      setQueue(tracks);
      setCurrentIndex(clampedIndex);
      playTrackInternal(tracks[clampedIndex]);
    }
  };

  const togglePlay = () => {
    if (!ensureAuthenticated()) return;
    if (!audioRef.current) return;
    if (isPlaying) {
      audioRef.current.pause();
    } else {
      if (!audioRef.current.src && currentTrack) {
        playTrackInternal(currentTrack);
      } else {
        audioRef.current.play().catch(() => {});
      }
    }
  };

  const seek = (seconds) => {
    if (audioRef.current) {
      audioRef.current.currentTime = Math.max(0, Math.min(seconds, duration || 0));
      setCurrentTime(audioRef.current.currentTime);
    }
  };

  const setVolume = (val) => {
    const clamped = Math.max(0, Math.min(1, val));
    setVolumeState(clamped);
    setIsMuted(clamped === 0);
    if (audioRef.current) audioRef.current.volume = clamped;
  };

  const toggleMute = () => {
    if (!audioRef.current) return;
    if (isMuted) {
      const restoreVol = volume || 0.8;
      audioRef.current.volume = restoreVol;
      setIsMuted(false);
    } else {
      audioRef.current.volume = 0;
      setIsMuted(true);
    }
  };

  const setPlaybackSpeed = (val) => {
    setSpeedState(val);
    if (audioRef.current) audioRef.current.playbackRate = val;
  };

  const next = async () => {
    if (repeatMode === REPEAT_MODES.ONE && audioRef.current) {
      audioRef.current.currentTime = 0;
      audioRef.current.play().catch(() => {});
      return;
    }

    if (currentIndex < queue.length - 1) {
      const nextIdx = currentIndex + 1;
      setCurrentIndex(nextIdx);
      playTrackInternal(queue[nextIdx]);
    } else {
      // End of queue: Autoplay recommendations!
      if (currentTrack) {
        setIsLoading(true);
        const related = await SaavnService.search(`${currentTrack.artist} top hits`, 10);
        const existingIds = new Set(queue.map((t) => t.id));
        const filtered = related.filter((t) => !existingIds.has(t.id));

        if (filtered.length > 0) {
          const nextIdx = queue.length;
          const newQueue = [...queue, ...filtered];
          setQueue(newQueue);
          setCurrentIndex(nextIdx);
          playTrackInternal(newQueue[nextIdx]);
          return;
        }
      }

      if (repeatMode === REPEAT_MODES.ALL && queue.length > 0) {
        setCurrentIndex(0);
        playTrackInternal(queue[0]);
      } else {
        setIsPlaying(false);
      }
    }
  };

  const prev = () => {
    if (audioRef.current && audioRef.current.currentTime > 3) {
      seek(0);
      return;
    }

    if (currentIndex > 0) {
      const prevIdx = currentIndex - 1;
      setCurrentIndex(prevIdx);
      playTrackInternal(queue[prevIdx]);
    } else if (repeatMode === REPEAT_MODES.ALL && queue.length > 0) {
      const lastIdx = queue.length - 1;
      setCurrentIndex(lastIdx);
      playTrackInternal(queue[lastIdx]);
    } else {
      seek(0);
    }
  };

  const handleTrackEnd = () => {
    next();
  };

  const toggleShuffle = () => {
    if (shuffleMode === SHUFFLE_MODES.OFF) {
      setShuffleMode(SHUFFLE_MODES.ON);
      if (currentTrack && queue.length > 1) {
        const others = originalQueue.filter((t) => t.id !== currentTrack.id);
        setQueue([currentTrack, ...shuffleArray(others)]);
        setCurrentIndex(0);
      }
    } else if (shuffleMode === SHUFFLE_MODES.ON) {
      setShuffleMode(SHUFFLE_MODES.SMART);
      // Smart shuffle: inject similar recommended tracks into queue
      if (currentTrack) {
        SaavnService.search(`${currentTrack.artist} latest`, 5).then((recs) => {
          const seen = new Set(queue.map((t) => t.id));
          const newItems = recs.filter((t) => !seen.has(t.id));
          if (newItems.length > 0) {
            setQueue((q) => [...q, ...newItems]);
          }
        });
      }
    } else {
      setShuffleMode(SHUFFLE_MODES.OFF);
      const originalIdx = originalQueue.findIndex((t) => t.id === currentTrack?.id);
      setQueue(originalQueue);
      setCurrentIndex(originalIdx >= 0 ? originalIdx : 0);
    }
  };

  const toggleRepeat = () => {
    if (repeatMode === REPEAT_MODES.OFF) {
      setRepeatMode(REPEAT_MODES.ALL);
    } else if (repeatMode === REPEAT_MODES.ALL) {
      setRepeatMode(REPEAT_MODES.ONE);
    } else {
      setRepeatMode(REPEAT_MODES.OFF);
    }
  };

  const addToQueue = (track) => {
    setQueue((q) => [...q, track]);
    setOriginalQueue((oq) => [...oq, track]);
  };

  const playNext = (track) => {
    setQueue((q) => {
      const copy = [...q];
      copy.splice(currentIndex + 1, 0, track);
      return copy;
    });
  };

  const removeFromQueue = (index) => {
    setQueue((q) => q.filter((_, i) => i !== index));
    if (index < currentIndex) {
      setCurrentIndex((idx) => idx - 1);
    }
  };

  const clearQueue = () => {
    if (currentTrack) {
      setQueue([currentTrack]);
      setOriginalQueue([currentTrack]);
      setCurrentIndex(0);
    } else {
      setQueue([]);
      setOriginalQueue([]);
      setCurrentIndex(-1);
    }
  };

  // Sleep Timer
  const setSleepTimer = (minutes) => {
    if (sleepTimerRef.current) clearInterval(sleepTimerRef.current);
    if (!minutes || minutes <= 0) {
      setSleepTimerRemaining(null);
      return;
    }

    let remainingSeconds = minutes * 60;
    setSleepTimerRemaining(remainingSeconds);

    sleepTimerRef.current = setInterval(() => {
      remainingSeconds--;
      setSleepTimerRemaining(remainingSeconds);
      if (remainingSeconds <= 0) {
        clearInterval(sleepTimerRef.current);
        if (audioRef.current) audioRef.current.pause();
        setIsPlaying(false);
        setSleepTimerRemaining(null);
      }
    }, 1000);
  };

  return (
    <PlayerContext.Provider
      value={{
        currentTrack,
        queue,
        currentIndex,
        isPlaying,
        isLoading,
        currentTime,
        duration,
        bufferedTime,
        volume,
        isMuted,
        speed,
        shuffleMode,
        repeatMode,
        playTrack,
        playQueue,
        togglePlay,
        seek,
        setVolume,
        toggleMute,
        setPlaybackSpeed,
        next,
        prev,
        toggleShuffle,
        toggleRepeat,
        addToQueue,
        playNext,
        removeFromQueue,
        clearQueue,
        // UI states
        isFullScreenNowPlaying,
        setIsFullScreenNowPlaying,
        isLyricsOpen,
        setIsLyricsOpen,
        isQueueOpen,
        setIsQueueOpen,
        isEqualizerOpen,
        setIsEqualizerOpen,
        isSleepTimerOpen,
        setIsSleepTimerOpen,
        sleepTimerRemaining,
        setSleepTimer,
      }}
    >
      {children}
    </PlayerContext.Provider>
  );
}

export function usePlayer() {
  return useContext(PlayerContext);
}

function shuffleArray(arr) {
  const result = [...arr];
  for (let i = result.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1));
    [result[i], result[j]] = [result[j], result[i]];
  }
  return result;
}
