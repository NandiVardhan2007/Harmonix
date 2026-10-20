import React, { useState, useEffect } from 'react';
import { Radio, Play, Pause, ChevronLeft, ChevronRight, Volume2, Sparkles } from 'lucide-react';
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
    <div className="flex-1 overflow-y-auto px-8 py-7 pb-36 space-y-7 select-none">
      {/* Header */}
      <div>
        <div className="flex items-center gap-2 mb-1">
          <Radio size={24} style={{ color: activeAccent.hex }} />
          <h1 className="text-3xl font-extrabold text-white tracking-tight">
            FM Radio Live Tuner
          </h1>
        </div>
        <p className="text-xs text-gray-400">
          Over-the-air digital radio streaming directly on your desktop.
        </p>
      </div>

      {/* Retro-Futuristic Radio Tuner Dial */}
      <div className="bg-[#16161C] border border-[#282836] rounded-3xl p-8 max-w-2xl mx-auto shadow-2xl flex flex-col items-center relative overflow-hidden">
        {/* Glow backdrop */}
        <div
          className="absolute -top-20 w-72 h-72 rounded-full blur-3xl opacity-20 pointer-events-none"
          style={{ background: activeAccent.hex }}
        />

        {/* Digital Frequency Display */}
        <div className="mb-6 text-center">
          <div className="text-6xl md:text-7xl font-extrabold font-mono text-white tracking-wider drop-shadow-md">
            {frequency.toFixed(1)}
            <span className="text-xl font-sans font-bold text-gray-400 ml-2">MHz</span>
          </div>

          <div className="mt-3 h-8 flex items-center justify-center">
            {activeStation ? (
              <div className="flex items-center gap-2">
                <span
                  className="w-2.5 h-2.5 rounded-full animate-ping"
                  style={{ background: activeAccent.hex }}
                />
                <span className="font-bold text-lg text-white">{activeStation.name}</span>
                <span className="text-xs text-gray-400 font-medium">({activeStation.city})</span>
              </div>
            ) : (
              <span className="text-xs text-gray-500 font-mono tracking-widest">
                [ SCANNING FREQUENCY... ]
              </span>
            )}
          </div>
        </div>

        {/* Tuning Wheel Slider */}
        <div className="w-full max-w-lg mb-8 space-y-2">
          <input
            type="range"
            min={87.5}
            max={108.0}
            step={0.1}
            value={frequency}
            onChange={(e) => handleTune(parseFloat(e.target.value))}
            className="w-full h-2 bg-[#262632] rounded-full range-accent"
          />
          <div className="flex items-center justify-between text-[11px] font-mono text-gray-500 px-1">
            <span>87.5 FM</span>
            <span>95.0 FM</span>
            <span>100.0 FM</span>
            <span>108.0 FM</span>
          </div>
        </div>

        {/* Tuning Step Buttons */}
        <div className="flex items-center gap-6">
          <button
            onClick={stepDown}
            className="w-12 h-12 rounded-full bg-[#20202A] hover:bg-[#2C2C3A] text-white flex items-center justify-center shadow transition-all active:scale-95"
            title="Step Down (-0.1 MHz)"
          >
            <ChevronLeft size={24} />
          </button>

          <button
            onClick={() => {
              if (activeStation) {
                if (isRadioPlaying) {
                  togglePlay();
                } else {
                  handleTune(activeStation.freq);
                }
              }
            }}
            disabled={!activeStation}
            className="w-16 h-16 rounded-full flex items-center justify-center text-white shadow-2xl hover:scale-105 active:scale-95 transition-all disabled:opacity-50"
            style={{ background: activeAccent.hex }}
          >
            {isRadioPlaying ? (
              <Pause size={28} fill="white" />
            ) : (
              <Play size={28} fill="white" className="ml-1" />
            )}
          </button>

          <button
            onClick={stepUp}
            className="w-12 h-12 rounded-full bg-[#20202A] hover:bg-[#2C2C3A] text-white flex items-center justify-center shadow transition-all active:scale-95"
            title="Step Up (+0.1 MHz)"
          >
            <ChevronRight size={24} />
          </button>
        </div>
      </div>

      {/* Preset Stations Grid */}
      <div className="space-y-4">
        <h2 className="text-lg font-bold text-white tracking-tight">Popular FM Station Presets</h2>
        <div className="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-3 lg:grid-cols-4 gap-3">
          {FM_STATIONS.map((station) => {
            const isSelected = activeStation && activeStation.freq === station.freq;
            return (
              <div
                key={station.freq}
                onClick={() => handleTune(station.freq)}
                className={`p-4 rounded-xl border transition-all cursor-pointer select-none flex items-center justify-between ${
                  isSelected
                    ? 'bg-[#22222E] border-red-500/60 shadow-lg'
                    : 'bg-[#18181E] border-[#262632] hover:bg-[#202028]'
                }`}
              >
                <div>
                  <div className="flex items-center gap-2">
                    <span
                      className="font-mono text-xs font-bold px-1.5 py-0.5 rounded text-white"
                      style={{ background: isSelected ? activeAccent.hex : '#333342' }}
                    >
                      {station.freq}
                    </span>
                    <span className="font-bold text-sm text-white">{station.name}</span>
                  </div>
                  <div className="text-[11px] text-gray-400 mt-1">{station.genre}</div>
                </div>

                <div className="w-8 h-8 rounded-full bg-[#262634] flex items-center justify-center text-gray-300">
                  <Play size={14} fill="currentColor" className="ml-0.5" />
                </div>
              </div>
            );
          })}
        </div>
      </div>
    </div>
  );
}
