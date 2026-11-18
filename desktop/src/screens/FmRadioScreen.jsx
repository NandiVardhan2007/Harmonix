import React, { useState } from 'react';
import { Radio, Play, Pause, ChevronLeft, ChevronRight, Volume2 } from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';
import { useTheme } from '../context/ThemeContext';
import { FmRadioService, FM_STATIONS } from '../services/radio';

export default function FmRadioScreen() {
  const { playTrack, currentTrack, isPlaying, togglePlay } = usePlayer();
  const { activeAccent } = useTheme();

  const [frequency, setFrequency] = useState(98.3);
  const activeStation = FmRadioService.getClosestStation(frequency);

  const isRadioPlaying =
    currentTrack &&
    currentTrack.source === 'radio' &&
    isPlaying;

  const handleTune = (freq) => {
    const clamped = Math.round(freq * 10) / 10;
    setFrequency(clamped);
    const station = FmRadioService.getClosestStation(clamped);
    if (station) {
      playTrack({
        id: `radio_${station.freq}`,
        title: station.name,
        artist: `${station.freq} MHz • ${station.city}`,
        album: station.genre,
        streamUrl: station.streamUrl,
        imageUrl: null,
        source: 'radio',
      });
    }
  };

  const stepUp = () => {
    const next = frequency + 0.1;
    handleTune(next > 108.0 ? 87.5 : next);
  };

  const stepDown = () => {
    const prev = frequency - 0.1;
    handleTune(prev < 87.5 ? 108.0 : prev);
  };

  return (
    <div className="flex-1 overflow-y-auto px-7 lg:px-9 py-6 pb-28 space-y-7 select-none scrollbar-none">
      {/* Header */}
      <div className="border-b border-white/[0.06] pb-5">
        <h1 className="text-2xl lg:text-3xl font-bold text-white tracking-tight">
          Radio
        </h1>
        <p className="text-[12px] text-white/50 mt-0.5">
          Live FM broadcasting stations streamed over the air
        </p>
      </div>

      {/* Apple Radio Dial Tuner Card */}
      <div className="max-w-2xl bg-white/[0.03] border border-white/[0.08] rounded-2xl p-6 shadow-sm space-y-6">
        <div className="text-center space-y-1">
          <span className="text-[10px] font-semibold tracking-wider text-white/40 uppercase">
            Current Station
          </span>
          <div className="text-4xl lg:text-5xl font-mono font-bold text-white tracking-tight">
            {frequency.toFixed(1)} <span className="text-lg font-sans font-medium text-white/40">MHz</span>
          </div>
          <div className="text-sm font-semibold text-white/90">
            {activeStation?.name || 'Tuning...'}
          </div>
          <div className="text-xs text-white/50">
            {activeStation?.city} • {activeStation?.genre}
          </div>
        </div>

        {/* Dial Controls */}
        <div className="flex items-center justify-center gap-4">
          <button
            onClick={stepDown}
            className="w-10 h-10 rounded-full bg-white/[0.08] hover:bg-white/[0.14] text-white flex items-center justify-center transition-all cursor-pointer active:scale-95"
            title="Step Down (-0.1 MHz)"
          >
            <ChevronLeft size={20} />
          </button>

          <button
            onClick={() => {
              if (isRadioPlaying) {
                togglePlay();
              } else {
                handleTune(frequency);
              }
            }}
            className="w-14 h-14 rounded-full flex items-center justify-center text-white shadow-xl hover:scale-105 active:scale-95 transition-all cursor-pointer"
            style={{ background: activeAccent.hex }}
          >
            {isRadioPlaying ? (
              <Pause size={24} fill="white" strokeWidth={0} />
            ) : (
              <Play size={24} fill="white" strokeWidth={0} className="ml-1" />
            )}
          </button>

          <button
            onClick={stepUp}
            className="w-10 h-10 rounded-full bg-white/[0.08] hover:bg-white/[0.14] text-white flex items-center justify-center transition-all cursor-pointer active:scale-95"
            title="Step Up (+0.1 MHz)"
          >
            <ChevronRight size={20} />
          </button>
        </div>

        {/* Frequency Slider */}
        <div className="space-y-2">
          <input
            type="range"
            min={87.5}
            max={108.0}
            step={0.1}
            value={frequency}
            onChange={(e) => handleTune(parseFloat(e.target.value))}
            className="w-full h-1.5 bg-white/[0.12] rounded-full outline-none cursor-pointer range-accent"
          />
          <div className="flex justify-between text-[11px] font-mono text-white/30">
            <span>87.5 MHz</span>
            <span>98.0 MHz</span>
            <span>108.0 MHz</span>
          </div>
        </div>
      </div>

      {/* Preset Stations Grid */}
      <div className="space-y-3">
        <h2 className="text-[17px] font-semibold text-white tracking-tight">
          Featured Stations
        </h2>
        <div className="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-3 gap-2.5">
          {FM_STATIONS.map((station) => {
            const isThisStation = Math.abs(frequency - station.freq) < 0.05;
            return (
              <div
                key={station.freq}
                onClick={() => handleTune(station.freq)}
                className={`p-3.5 rounded-xl border transition-all cursor-pointer flex items-center justify-between shadow-xs ${
                  isThisStation
                    ? 'bg-white/[0.08] border-white/[0.20] text-white'
                    : 'bg-white/[0.03] border-white/[0.06] hover:bg-white/[0.06] text-white/80'
                }`}
              >
                <div className="truncate pr-2">
                  <div className="font-semibold text-xs text-white truncate">{station.name}</div>
                  <div className="text-[11px] text-white/50 truncate mt-0.5">
                    {station.city} • {station.genre}
                  </div>
                </div>
                <div className="font-mono text-xs font-semibold text-white/70 px-2 py-0.5 rounded-md bg-white/[0.06] flex-shrink-0">
                  {station.freq}
                </div>
              </div>
            );
          })}
        </div>
      </div>
    </div>
  );
}
