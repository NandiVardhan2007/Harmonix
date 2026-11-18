import React, { createContext, useContext, useState, useEffect, useRef } from 'react';
import { SaavnService } from '../services/saavn';
import { YouTubeService } from '../services/youtube';
import { AudiusService } from '../services/audius';
import { StorageService } from '../services/storage';
import { EqualizerEngine } from '../services/equalizer';
import { AuthService } from '../services/auth';
import { LyricsService } from '../services/lyrics';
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

  // Dynamic Island, Notch & SMTC live synchronized lyrics state
  const [currentLyricLine, setCurrentLyricLine] = useState('');
  const [trackLyrics, setTrackLyrics] = useState(null);
  const lyricsLinesRef = useRef([]);
  const currentLyricLineRef = useRef('');

  const audioRef = useRef(null);
  const sleepTimerRef = useRef(null);
  const prefetchCache = useRef(new Map());

  // Mutable refs for rock-solid event handling and zero stale closures
  const queueRef = useRef(queue);
  const currentIndexRef = useRef(currentIndex);
  const repeatModeRef = useRef(repeatMode);
  const shuffleModeRef = useRef(shuffleMode);
  const currentTrackRef = useRef(currentTrack);
  const isPlayingRef = useRef(isPlaying);
  const speedRef = useRef(speed);

  const nextRef = useRef();
  const prevRef = useRef();
  const togglePlayRef = useRef();
  const seekRef = useRef();

  // Sync state refs on every render
  useEffect(() => {
    queueRef.current = queue;
    currentIndexRef.current = currentIndex;
    repeatModeRef.current = repeatMode;
    shuffleModeRef.current = shuffleMode;
    currentTrackRef.current = currentTrack;
    isPlayingRef.current = isPlaying;
    speedRef.current = speed;
  });

  // Setup HTML5 audio element attached to document DOM
  useEffect(() => {
    let audio = document.getElementById('harmonix-audio-player');
    if (!audio) {
      audio = document.createElement('audio');
      audio.id = 'harmonix-audio-player';
      // Use fixed off-screen positioning instead of display:none so Chromium's layout engine
      // keeps the media element in the active render tree, enabling Windows SMTC & Control Center
      audio.style.position = 'fixed';
      audio.style.top = '-9999px';
      audio.style.left = '-9999px';
      audio.style.width = '1px';
      audio.style.height = '1px';
      audio.style.opacity = '0';
      audio.style.pointerEvents = 'none';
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

    let lastEndedTime = 0;
    const handleEnded = () => {
      const now = Date.now();
      if (now - lastEndedTime < 800) return;
      lastEndedTime = now;
      if (nextRef.current) {
        nextRef.current();
      } else {
        handleTrackEnd();
      }
    };

    let lastPositionUpdate = 0;
    const handleTimeUpdate = () => {
      setCurrentTime(audio.currentTime);
      if (audio.buffered.length > 0) {
        setBufferedTime(audio.buffered.end(audio.buffered.length - 1));
      }

      // Real-time Dynamic Island & live lyrics computation
      const lines = lyricsLinesRef.current;
      if (lines && lines.length > 0) {
        const curMs = audio.currentTime * 1000;
        let active = '';
        for (let i = 0; i < lines.length; i++) {
          if (curMs >= lines[i].timeMs) {
            active = lines[i].text;
          } else {
            break;
          }
        }
        if (active !== currentLyricLineRef.current) {
          currentLyricLineRef.current = active;
          setCurrentLyricLine(active);
        }
      } else if (currentLyricLineRef.current) {
        currentLyricLineRef.current = '';
        setCurrentLyricLine('');
      }

      // Safety guard: if audio ended or paused right at completion, advance track
      if (
        audio.duration > 0 &&
        audio.currentTime >= audio.duration - 0.25 &&
        (audio.ended || audio.paused)
      ) {
        handleEnded();
      }
      // Throttle setPositionState updates to at most once every 2 seconds to avoid flooding WinRT SMTC IPC bridge
      const now = Date.now();
      if (now - lastPositionUpdate >= 2000 && audio.duration > 0) {
        lastPositionUpdate = now;
        if ('mediaSession' in navigator && typeof navigator.mediaSession.setPositionState === 'function') {
          try {
            navigator.mediaSession.setPositionState({
              duration: Math.max(0, audio.duration),
              playbackRate: audio.playbackRate || 1.0,
              position: Math.min(Math.max(0, audio.currentTime), audio.duration),
            });
          } catch (e) {}
        }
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
    const handleError = (e) => {
      console.warn('Audio playback error:', e);
      setIsLoading(false);
      setTimeout(() => {
        if (nextRef.current) nextRef.current();
      }, 500);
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

  // Register OS MediaSession Action Handlers once on mount for Windows SMTC, Control Center & Dynamic Island
  useEffect(() => {
    if (!('mediaSession' in navigator)) return;

    try {
      navigator.mediaSession.setActionHandler('play', () => {
        if (audioRef.current && audioRef.current.paused) {
          audioRef.current.play().catch(() => {});
        } else if (togglePlayRef.current) {
          togglePlayRef.current();
        }
      });
      navigator.mediaSession.setActionHandler('pause', () => {
        if (audioRef.current && !audioRef.current.paused) {
          audioRef.current.pause();
        } else if (togglePlayRef.current) {
          togglePlayRef.current();
        }
      });
      navigator.mediaSession.setActionHandler('previoustrack', () => {
        if (prevRef.current) prevRef.current();
      });
      navigator.mediaSession.setActionHandler('nexttrack', () => {
        if (nextRef.current) nextRef.current();
      });
      navigator.mediaSession.setActionHandler('seekto', (details) => {
        if (details.seekTime !== undefined) {
          if (seekRef.current) seekRef.current(details.seekTime);
        }
      });
      navigator.mediaSession.setActionHandler('seekbackward', (details) => {
        const skip = details.seekOffset || 10;
        const target = Math.max(0, (audioRef.current?.currentTime || 0) - skip);
        if (seekRef.current) seekRef.current(target);
      });
      navigator.mediaSession.setActionHandler('seekforward', (details) => {
        const skip = details.seekOffset || 10;
        const dur = audioRef.current?.duration || 0;
        const target = Math.min(dur, (audioRef.current?.currentTime || 0) + skip);
        if (seekRef.current) seekRef.current(target);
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
  }, []);

  // Update MediaSession & Document Title for Windows SMTC, Control Center, and Dynamic Island / Notch detection
  useEffect(() => {
    if (!currentTrack) {
      if ('mediaSession' in navigator) {
        navigator.mediaSession.metadata = null;
        navigator.mediaSession.playbackState = 'none';
      }
      document.title = 'Harmonix';
      return;
    }

    // Set Window Title so Notch & Dynamic Island apps tracking window names detect Harmonix & display live lyrics
    if (currentLyricLine) {
      document.title = `🎶 ${currentLyricLine} · ${currentTrack.title || 'Harmonix'}`;
    } else {
      document.title = `${currentTrack.title || 'Harmonix'} · ${currentTrack.artist || 'Artist'}`;
    }

    if (!('mediaSession' in navigator)) return;

    // Ensure artwork uses HTTPS and supports any image type (JPEG, WebP, PNG)
    const secureImageUrl = currentTrack.imageUrl
      ? currentTrack.imageUrl.replace(/^http:\/\//i, 'https://')
      : null;

    const titleWithLyrics = currentLyricLine
      ? `${currentTrack.title || 'Harmonix Music'} • 🎶 ${currentLyricLine}`
      : (currentTrack.title || 'Harmonix Music');

    const albumWithLyrics = currentLyricLine
      ? `🎶 ${currentLyricLine}`
      : (currentTrack.album || currentTrack.title || 'Harmonix');

    // Update MediaMetadata for Windows 10/11 Control Center, Dynamic Island & SMTC
    navigator.mediaSession.metadata = new MediaMetadata({
      title: titleWithLyrics,
      artist: currentTrack.artist || 'Harmonix',
      album: albumWithLyrics,
      artwork: secureImageUrl
        ? [
            { src: secureImageUrl, sizes: '96x96' },
            { src: secureImageUrl, sizes: '128x128' },
            { src: secureImageUrl, sizes: '256x256' },
            { src: secureImageUrl, sizes: '512x512' },
          ]
        : [],
    });
  }, [currentTrack, currentLyricLine]);

  // Auto-fetch synchronized lyrics in background for Dynamic Island & SMTC live streaming
  useEffect(() => {
    if (!currentTrack || !currentTrack.title) {
      setTrackLyrics(null);
      lyricsLinesRef.current = [];
      setCurrentLyricLine('');
      currentLyricLineRef.current = '';
      return;
    }

    setCurrentLyricLine('');
    currentLyricLineRef.current = '';
    lyricsLinesRef.current = [];

    let isCancelled = false;
    const durMs = currentTrack.durationMs || (currentTrack.duration ? currentTrack.duration * 1000 : null);

    LyricsService.fetchLyrics(currentTrack.artist, currentTrack.title, durMs)
      .then((data) => {
        if (!isCancelled && data) {
          setTrackLyrics(data);
          lyricsLinesRef.current = data.lines || [];
        }
      })
      .catch((err) => {
        console.warn('Background lyrics fetch warning:', err);
      });

    return () => {
      isCancelled = true;
    };
  }, [currentTrack?.id, currentTrack?.title, currentTrack?.artist]);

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

  // Synchronize timeline duration/speed state with Windows SMTC Control Center & Notch
  useEffect(() => {
    if (
      'mediaSession' in navigator &&
      typeof navigator.mediaSession.setPositionState === 'function' &&
      duration > 0 &&
      audioRef.current
    ) {
      try {
        navigator.mediaSession.setPositionState({
          duration: Math.max(0, duration),
          playbackRate: speed || 1.0,
          position: Math.min(Math.max(0, audioRef.current.currentTime || 0), duration),
        });
      } catch (e) {}
    }
  }, [duration, speed]);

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
    return true;
  };

  const playTrackInternal = async (track) => {
    if (!track) return;
    setIsLoading(true);
    setCurrentTrack(track);
    currentTrackRef.current = track;

    try {
      const resolved = await resolveTrack(track);
      setCurrentTrack(resolved);
      currentTrackRef.current = resolved;

      if (resolved && resolved.streamUrl && audioRef.current) {
        audioRef.current.src = resolved.streamUrl;
        audioRef.current.playbackRate = speedRef.current || 1.0;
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
            setTimeout(() => {
              if (nextRef.current) nextRef.current();
            }, 800);
          });
      } else {
        console.warn('Playback error: missing streamUrl for', track?.title);
        setIsLoading(false);
        setTimeout(() => {
          if (nextRef.current) nextRef.current();
        }, 800);
      }
    } catch (err) {
      console.warn('Track resolution error:', err);
      setIsLoading(false);
      setTimeout(() => {
        if (nextRef.current) nextRef.current();
      }, 800);
    }
  };

  const playTrack = (track) => {
    if (!track) return;
    setQueue([track]);
    setOriginalQueue([track]);
    setCurrentIndex(0);
    queueRef.current = [track];
    currentIndexRef.current = 0;
    playTrackInternal(track);
  };

  const playQueue = (tracks, startIndex = 0) => {
    if (!tracks || tracks.length === 0) return;
    const clampedIndex = Math.max(0, Math.min(startIndex, tracks.length - 1));

    if (shuffleModeRef.current !== SHUFFLE_MODES.OFF) {
      const selected = tracks[clampedIndex];
      const others = tracks.filter((_, i) => i !== clampedIndex);
      const shuffled = [selected, ...shuffleArray(others)];
      setOriginalQueue(tracks);
      setQueue(shuffled);
      setCurrentIndex(0);
      queueRef.current = shuffled;
      currentIndexRef.current = 0;
      playTrackInternal(selected);
    } else {
      setOriginalQueue(tracks);
      setQueue(tracks);
      setCurrentIndex(clampedIndex);
      queueRef.current = tracks;
      currentIndexRef.current = clampedIndex;
      playTrackInternal(tracks[clampedIndex]);
    }
  };

  const togglePlay = () => {
    if (!audioRef.current) return;
    if (isPlaying) {
      audioRef.current.pause();
    } else {
      if (!audioRef.current.src && currentTrackRef.current) {
        playTrackInternal(currentTrackRef.current);
      } else {
        audioRef.current.play().catch(() => {});
      }
    }
  };

  const seek = (seconds) => {
    if (audioRef.current) {
      const target = Math.max(0, Math.min(seconds, duration || 0));
      audioRef.current.currentTime = target;
      setCurrentTime(target);
      if ('mediaSession' in navigator && typeof navigator.mediaSession.setPositionState === 'function' && (duration || 0) > 0) {
        try {
          navigator.mediaSession.setPositionState({
            duration: Math.max(0, duration),
            playbackRate: audioRef.current.playbackRate || 1.0,
            position: target,
          });
        } catch (e) {}
      }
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
    const curAudio = audioRef.current;
    const curRepeat = repeatModeRef.current;
    const curQueue = queueRef.current;
    const curIdx = currentIndexRef.current;
    const curTrack = currentTrackRef.current;

    if (curRepeat === REPEAT_MODES.ONE && curAudio) {
      curAudio.currentTime = 0;
      curAudio.play().catch(() => {});
      return;
    }

    if (curIdx < curQueue.length - 1) {
      const nextIdx = curIdx >= 0 ? curIdx + 1 : 0;
      setCurrentIndex(nextIdx);
      currentIndexRef.current = nextIdx;
      playTrackInternal(curQueue[nextIdx]);
    } else {
      // End of queue: Autoplay recommendations!
      if (curTrack) {
        setIsLoading(true);
        try {
          const query = curTrack.artist ? `${curTrack.artist} top hits` : `${curTrack.title} radio`;
          const related = await SaavnService.search(query, 10);
          const existingIds = new Set(curQueue.map((t) => t.id));
          const filtered = (related || []).filter((t) => !existingIds.has(t.id));

          if (filtered.length > 0) {
            const nextIdx = curQueue.length;
            const newQueue = [...curQueue, ...filtered];
            setQueue(newQueue);
            queueRef.current = newQueue;
            setCurrentIndex(nextIdx);
            currentIndexRef.current = nextIdx;
            playTrackInternal(newQueue[nextIdx]);
            return;
          }
        } catch (err) {
          console.warn('Autoplay recommendation fetch failed:', err);
        }
      }

      if (curRepeat === REPEAT_MODES.ALL && curQueue.length > 0) {
        setCurrentIndex(0);
        currentIndexRef.current = 0;
        playTrackInternal(curQueue[0]);
      } else {
        setIsPlaying(false);
      }
    }
  };

  const prev = () => {
    const curAudio = audioRef.current;
    if (curAudio && curAudio.currentTime > 3) {
      seek(0);
      return;
    }

    const curRepeat = repeatModeRef.current;
    const curQueue = queueRef.current;
    const curIdx = currentIndexRef.current;

    if (curIdx > 0) {
      const prevIdx = curIdx - 1;
      setCurrentIndex(prevIdx);
      currentIndexRef.current = prevIdx;
      playTrackInternal(curQueue[prevIdx]);
    } else if (curRepeat === REPEAT_MODES.ALL && curQueue.length > 0) {
      const lastIdx = curQueue.length - 1;
      setCurrentIndex(lastIdx);
      currentIndexRef.current = lastIdx;
      playTrackInternal(curQueue[lastIdx]);
    } else {
      seek(0);
    }
  };

  const handleTrackEnd = () => {
    if (nextRef.current) {
      nextRef.current();
    } else {
      next();
    }
  };

  // Keep navigation & playback function refs fresh on every render
  useEffect(() => {
    nextRef.current = next;
    prevRef.current = prev;
    togglePlayRef.current = togglePlay;
    seekRef.current = seek;
  });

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
        currentLyricLine,
        trackLyrics,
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
