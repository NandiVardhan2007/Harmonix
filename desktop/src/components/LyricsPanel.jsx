import React, { useState, useEffect, useRef } from 'react';
import {
  Mic2,
  Globe,
  Share2,
  Minus,
  Plus,
  RefreshCw,
  X,
  Sparkles,
  AlertCircle,
} from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';
import { useTheme } from '../context/ThemeContext';
import { LyricsService } from '../services/lyrics';
import { TranslatorService, SUPPORTED_LANGUAGES } from '../services/translator';
import LyricsQuoteCardModal from './LyricsQuoteCardModal';

export default function LyricsPanel({ onClose }) {
  const { currentTrack, currentTime, seek } = usePlayer();
  const { activeAccent, settings, updateSettings } = useTheme();

  const [lyricsData, setLyricsData] = useState(null);
  const [loading, setLoading] = useState(false);
  const [targetLang, setTargetLang] = useState(settings.lyricsLanguage || 'original');
  const [transliteratedLines, setTransliteratedLines] = useState([]);
  const [isTranslating, setIsTranslating] = useState(false);

  const [offsetMs, setOffsetMs] = useState(0);
  const [showQuoteModal, setShowQuoteModal] = useState(false);
  const [selectedLinesForQuote, setSelectedLinesForQuote] = useState([]);

  const activeLineRef = useRef(null);
  const containerRef = useRef(null);

  // Fetch lyrics whenever current track changes
  useEffect(() => {
    if (!currentTrack) {
      setLyricsData(null);
      return;
    }

    setLoading(true);
    const offset = LyricsService.getOffset(currentTrack.artist, currentTrack.title);
    setOffsetMs(offset);

    LyricsService.fetchLyrics(currentTrack.artist, currentTrack.title, currentTrack.durationMs)
      .then((data) => {
        setLyricsData(data);
        setLoading(false);
      })
      .catch(() => {
        setLyricsData(null);
        setLoading(false);
      });
  }, [currentTrack]);

  // Transliterate lyrics when language changes or lyrics arrive
  useEffect(() => {
    if (!lyricsData || !lyricsData.lines || lyricsData.lines.length === 0) {
      setTransliteratedLines([]);
      return;
    }

    if (targetLang === 'original') {
      setTransliteratedLines(lyricsData.lines.map((l) => ({ ...l, displayText: l.text })));
      return;
    }

    setIsTranslating(true);
    Promise.all(
      lyricsData.lines.map(async (line) => {
        const transliterated = await TranslatorService.transliterate(line.text, targetLang);
        return {
          ...line,
          displayText: transliterated,
        };
      })
    ).then((res) => {
      setTransliteratedLines(res);
      setIsTranslating(false);
    });
  }, [lyricsData, targetLang]);

  // Find active line index based on currentTime in milliseconds
  const currentMs = currentTime * 1000;
  let activeIndex = -1;
  if (transliteratedLines.length > 0) {
    for (let i = 0; i < transliteratedLines.length; i++) {
      if (currentMs >= transliteratedLines[i].timeMs) {
        activeIndex = i;
      } else {
        break;
      }
    }
  }

  // Smooth auto-scroll to keep active line centered
  useEffect(() => {
    if (activeLineRef.current && containerRef.current) {
      activeLineRef.current.scrollIntoView({
        behavior: 'smooth',
        block: 'center',
      });
    }
  }, [activeIndex]);

  const handleAdjustOffset = (delta) => {
    if (!currentTrack) return;
    const newOffset = offsetMs + delta;
    setOffsetMs(newOffset);
    LyricsService.setOffset(currentTrack.artist, currentTrack.title, newOffset);

    // Re-shift existing lines
    if (lyricsData && lyricsData.lines) {
      const shifted = lyricsData.lines.map((l) => ({
        ...l,
        timeMs: l.timeMs + delta,
      }));
      setLyricsData({ ...lyricsData, lines: shifted });
    }
  };

  const handleLanguageChange = (code) => {
    setTargetLang(code);
    updateSettings({ lyricsLanguage: code });
  };

  const handleLineClick = (line) => {
    seek(line.timeMs / 1000);
  };

  const handleOpenQuoteCard = () => {
    if (transliteratedLines.length > 0) {
      const startIdx = Math.max(0, activeIndex);
      const sample = transliteratedLines.slice(startIdx, startIdx + 3).map((l) => l.displayText);
      setSelectedLinesForQuote(sample.length > 0 ? sample : [transliteratedLines[0]?.displayText]);
      setShowQuoteModal(true);
    }
  };

  return (
    <div className="w-full md:w-96 lg:w-[420px] bg-[#16161A]/95 backdrop-blur-2xl border-l border-[#262632] flex flex-col h-full flex-shrink-0 z-30 select-none animate-in slide-in-from-right duration-200">
      {/* Top Header */}
      <div className="h-14 px-4 border-b border-[#262632] flex items-center justify-between">
        <div className="flex items-center gap-2">
          <Mic2 size={18} style={{ color: activeAccent.hex }} />
          <span className="font-bold text-sm text-white">Live Lyrics</span>
          {lyricsData?.isSynced && (
            <span
              className="text-[9px] font-bold px-1.5 py-0.5 rounded text-white"
              style={{ background: activeAccent.hex }}
            >
              SYNCED
            </span>
          )}
        </div>

        <div className="flex items-center gap-1">
          <button
            onClick={handleOpenQuoteCard}
            className="p-1.5 rounded-lg text-gray-400 hover:text-white hover:bg-[#252530] transition-colors cursor-pointer"
            title="Create Lyric Quote Card"
          >
            <Share2 size={16} />
          </button>
          {onClose && (
            <button
              onClick={onClose}
              className="p-1.5 rounded-lg text-gray-400 hover:text-white hover:bg-[#252530] transition-colors cursor-pointer"
            >
              <X size={16} />
            </button>
          )}
        </div>
      </div>

      {/* Toolbar: Language selector & timing calibration */}
      <div className="p-3 bg-[#1B1B22] border-b border-[#262632] flex items-center justify-between gap-2 text-xs">
        {/* Language dropdown */}
        <div className="flex items-center gap-1.5 flex-1 min-w-0">
          <Globe size={14} className="text-gray-400 flex-shrink-0" />
          <select
            value={targetLang}
            onChange={(e) => handleLanguageChange(e.target.value)}
            className="bg-[#24242E] text-gray-200 hover:text-white text-xs rounded px-2 py-1 outline-none border border-[#333342] cursor-pointer truncate w-full"
          >
            {SUPPORTED_LANGUAGES.map((lang) => (
              <option key={lang.code} value={lang.code}>
                {lang.native} ({lang.name})
              </option>
            ))}
          </select>
        </div>

        {/* Sync Offset Calibration */}
        <div className="flex items-center gap-1 flex-shrink-0 bg-[#24242E] rounded px-1.5 py-0.5 border border-[#333342]">
          <button
            onClick={() => handleAdjustOffset(-100)}
            className="p-1 text-gray-400 hover:text-white cursor-pointer"
            title="Delay lyrics (-100ms)"
          >
            <Minus size={12} />
          </button>
          <span className="font-mono text-[10px] text-gray-300 w-11 text-center">
            {offsetMs > 0 ? `+${offsetMs}` : offsetMs}ms
          </span>
          <button
            onClick={() => handleAdjustOffset(100)}
            className="p-1 text-gray-400 hover:text-white cursor-pointer"
            title="Speed up lyrics (+100ms)"
          >
            <Plus size={12} />
          </button>
        </div>
      </div>

      {/* Lyrics Content */}
      <div ref={containerRef} className="flex-1 overflow-y-auto px-6 py-12 space-y-6">
        {loading ? (
          <div className="flex flex-col items-center justify-center h-full text-gray-500 gap-3">
            <RefreshCw size={24} className="animate-spin text-gray-400" />
            <div className="text-xs">Finding synchronized lyrics...</div>
          </div>
        ) : !lyricsData || transliteratedLines.length === 0 ? (
          <div className="flex flex-col items-center justify-center h-full text-center text-gray-500 gap-3">
            <AlertCircle size={28} className="text-gray-600" />
            <div className="text-sm font-semibold text-gray-400">No Lyrics Available</div>
            <div className="text-xs text-gray-600 max-w-xs">
              We couldn't find synchronized lyrics for this song. Try another track or check back later.
            </div>
          </div>
        ) : (
          transliteratedLines.map((line, idx) => {
            const isActive = idx === activeIndex;
            const isPast = idx < activeIndex;

            return (
              <div
                key={idx}
                ref={isActive ? activeLineRef : null}
                onClick={() => handleLineClick(line)}
                className={`cursor-pointer transition-all duration-300 font-semibold leading-relaxed ${
                  isActive
                    ? 'text-white text-xl scale-105 origin-left'
                    : isPast
                    ? 'text-gray-500 text-base hover:text-gray-300'
                    : 'text-gray-600 text-base hover:text-gray-400'
                }`}
                style={{
                  color: isActive ? '#FFFFFF' : undefined,
                  textShadow: isActive ? `0 0 20px ${activeAccent.hex}88` : 'none',
                }}
              >
                {line.displayText}
              </div>
            );
          })
        )}
      </div>

      {/* Quote card modal */}
      {showQuoteModal && (
        <LyricsQuoteCardModal
          track={currentTrack}
          lines={selectedLinesForQuote}
          onClose={() => setShowQuoteModal(false)}
        />
      )}
    </div>
  );
}
