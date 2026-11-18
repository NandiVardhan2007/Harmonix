import React, { useState, useEffect, useRef } from 'react';
import {
  Mic2,
  Globe,
  Share2,
  Minus,
  Plus,
  RefreshCw,
  X,
  AlertCircle,
} from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';
import { useTheme } from '../context/ThemeContext';
import { LyricsService } from '../services/lyrics';
import { TranslatorService, SUPPORTED_LANGUAGES } from '../services/translator';
import LyricsQuoteCardModal from './LyricsQuoteCardModal';

export default function LyricsPanel({ onClose }) {
  const { currentTrack, currentTime, seek } = usePlayer();
  const { activeAccent, settings, updateSettings, ambientColor } = useTheme();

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
    <div className="w-full md:w-96 lg:w-[420px] apple-glass-sidebar border-l border-white/[0.08] flex flex-col h-full flex-shrink-0 z-30 select-none animate-in slide-in-from-right duration-200 relative overflow-hidden">
      {/* Dynamic ambient blur background */}
      <div
        className="absolute inset-0 opacity-20 pointer-events-none blur-3xl transition-all duration-700"
        style={{
          background: ambientColor
            ? `radial-gradient(circle at 50% 30%, ${ambientColor} 0%, transparent 70%)`
            : `radial-gradient(circle at 50% 30%, ${activeAccent.hex} 0%, transparent 70%)`,
        }}
      />

      {/* Header */}
      <div className="h-13 px-4 border-b border-white/[0.06] flex items-center justify-between z-10">
        <div className="flex items-center gap-2">
          <Mic2 size={16} style={{ color: activeAccent.hex }} />
          <span className="font-semibold text-sm text-white">Live Lyrics</span>
          {lyricsData?.isSynced && (
            <span
              className="text-[9px] font-bold px-1.5 py-0.2 rounded-full text-white"
              style={{ background: activeAccent.hex }}
            >
              SYNCED
            </span>
          )}
        </div>

        <div className="flex items-center gap-1">
          <button
            onClick={handleOpenQuoteCard}
            className="p-1.5 rounded-lg text-white/60 hover:text-white hover:bg-white/[0.08] transition-colors cursor-pointer"
            title="Create Lyrics Card"
          >
            <Share2 size={15} />
          </button>
          {onClose && (
            <button
              onClick={onClose}
              className="p-1.5 rounded-lg text-white/60 hover:text-white hover:bg-white/[0.08] transition-colors cursor-pointer"
            >
              <X size={15} />
            </button>
          )}
        </div>
      </div>

      {/* Toolbar: Language selector & timing calibration */}
      <div className="px-3.5 py-2 bg-white/[0.03] border-b border-white/[0.06] flex items-center justify-between gap-2 text-xs z-10">
        {/* Language selector */}
        <div className="flex items-center gap-1.5 flex-1 min-w-0">
          <Globe size={13} className="text-white/40 flex-shrink-0" />
          <select
            value={targetLang}
            onChange={(e) => handleLanguageChange(e.target.value)}
            className="bg-white/[0.06] text-white/80 hover:text-white text-xs rounded-md px-2 py-1 outline-none border border-white/[0.08] cursor-pointer truncate w-full"
          >
            {SUPPORTED_LANGUAGES.map((lang) => (
              <option key={lang.code} value={lang.code} className="bg-[#1C1C20] text-white">
                {lang.native} ({lang.name})
              </option>
            ))}
          </select>
        </div>

        {/* Sync Offset Calibration */}
        <div className="flex items-center gap-1 flex-shrink-0 bg-white/[0.06] rounded-md px-1.5 py-0.5 border border-white/[0.08]">
          <button
            onClick={() => handleAdjustOffset(-100)}
            className="p-0.5 text-white/60 hover:text-white cursor-pointer"
            title="Delay lyrics (-100ms)"
          >
            <Minus size={11} />
          </button>
          <span className="font-mono text-[10px] text-white/70 w-11 text-center">
            {offsetMs > 0 ? `+${offsetMs}` : offsetMs}ms
          </span>
          <button
            onClick={() => handleAdjustOffset(100)}
            className="p-0.5 text-white/60 hover:text-white cursor-pointer"
            title="Advance lyrics (+100ms)"
          >
            <Plus size={11} />
          </button>
        </div>
      </div>

      {/* Lyrics Content Stream */}
      <div ref={containerRef} className="flex-1 overflow-y-auto px-6 py-12 space-y-6 scrollbar-none z-10">
        {loading ? (
          <div className="flex flex-col items-center justify-center h-full text-white/40 gap-3">
            <RefreshCw size={22} className="animate-spin" style={{ color: activeAccent.hex }} />
            <div className="text-xs">Connecting to synced lyrics...</div>
          </div>
        ) : !lyricsData || transliteratedLines.length === 0 ? (
          <div className="flex flex-col items-center justify-center h-full text-center text-white/40 gap-2.5">
            <AlertCircle size={26} className="text-white/30" />
            <div className="text-sm font-semibold text-white/70">No Lyrics Available</div>
            <div className="text-xs text-white/40 max-w-xs">
              Synchronized lyrics could not be found for this track.
            </div>
          </div>
        ) : (
          transliteratedLines.map((line, idx) => {
            const isActive = idx === activeIndex;

            return (
              <div
                key={idx}
                ref={isActive ? activeLineRef : null}
                onClick={() => handleLineClick(line)}
                className={`cursor-pointer transition-all duration-300 leading-snug tracking-tight ${
                  isActive
                    ? 'text-white text-2xl font-bold scale-[1.02] origin-left opacity-100'
                    : 'text-white/30 text-lg font-medium hover:text-white/60 opacity-60 hover:opacity-100'
                }`}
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
