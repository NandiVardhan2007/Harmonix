import React, { useState, useEffect } from 'react';
import { X, Sliders, Volume2, ShieldCheck, RotateCcw } from 'lucide-react';
import {
  EqualizerEngine,
  EQ_FREQUENCIES,
  EQ_PRESETS,
} from '../services/equalizer';
import { useTheme } from '../context/ThemeContext';

export default function EqualizerModal({ onClose }) {
  const { activeAccent } = useTheme();
  const [bands, setBands] = useState([...EqualizerEngine.bands]);
  const [bassBoost, setBassBoost] = useState(EqualizerEngine.bassBoostAmount);
  const [normalization, setNormalization] = useState(EqualizerEngine.normalizationEnabled);
  const [selectedPreset, setSelectedPreset] = useState('Flat');

  useEffect(() => {
    const audio = document.getElementById('harmonix-audio-player');
    if (audio && !EqualizerEngine.isInitialized) {
      EqualizerEngine.init(audio);
    }
  }, []);

  const handleBandChange = (index, value) => {
    const val = parseFloat(value);
    const newBands = [...bands];
    newBands[index] = val;
    setBands(newBands);
    EqualizerEngine.setBandGain(index, val);
    setSelectedPreset('Custom');
  };

  const handlePresetSelect = (name) => {
    setSelectedPreset(name);
    EqualizerEngine.setPreset(name);
    setBands([...EqualizerEngine.bands]);
  };

  const handleReset = () => {
    handlePresetSelect('Flat');
    handleBassBoostChange(0);
  };

  const handleBassBoostChange = (val) => {
    const amount = parseFloat(val);
    setBassBoost(amount);
    EqualizerEngine.setBassBoost(amount);
  };

  const handleToggleNormalization = () => {
    const next = !normalization;
    setNormalization(next);
    EqualizerEngine.setNormalization(next);
  };

  return (
    <div className="fixed inset-0 bg-black/80 backdrop-blur-md flex items-center justify-center z-50 p-4 select-none animate-in fade-in duration-150">
      <div className="bg-[#16161C] border border-[#2A2A38] rounded-2xl w-full max-w-2xl overflow-hidden shadow-2xl flex flex-col">
        {/* Header */}
        <div className="px-6 py-4 border-b border-[#242430] flex items-center justify-between">
          <div className="flex items-center gap-2.5">
            <Sliders size={20} style={{ color: activeAccent.hex }} />
            <div>
              <h2 className="font-bold text-sm text-white">10-Band Parametric Equalizer</h2>
              <p className="text-[11px] text-gray-400">Hardware Web Audio DSP & Dynamics Processor</p>
            </div>
          </div>
          <div className="flex items-center gap-2">
            <button
              onClick={handleReset}
              className="flex items-center gap-1 px-2.5 py-1 rounded-lg bg-[#22222E] hover:bg-[#2C2C3A] text-[11px] font-semibold text-gray-300 hover:text-white transition-colors cursor-pointer"
              title="Reset to Flat"
            >
              <RotateCcw size={12} />
              <span>Reset</span>
            </button>
            <button
              onClick={onClose}
              className="p-1.5 rounded-lg text-gray-400 hover:text-white hover:bg-[#252530] transition-colors cursor-pointer"
            >
              <X size={18} />
            </button>
          </div>
        </div>

        {/* Content */}
        <div className="p-6 space-y-6">
          {/* Preset Buttons */}
          <div>
            <div className="flex items-center justify-between mb-2">
              <label className="text-[11px] font-bold text-gray-400 uppercase tracking-wider">
                Sound Profiles
              </label>
              <span className="text-[11px] font-semibold text-gray-400">
                Preset: <span className="text-white font-bold">{selectedPreset}</span>
              </span>
            </div>
            <div className="flex flex-wrap gap-2">
              {Object.keys(EQ_PRESETS).map((p) => (
                <button
                  key={p}
                  onClick={() => handlePresetSelect(p)}
                  className={`px-3 py-1 rounded-full text-xs font-semibold transition-all cursor-pointer ${
                    selectedPreset === p
                      ? 'text-white shadow-md scale-105'
                      : 'bg-[#22222B] text-gray-400 hover:text-white hover:bg-[#2C2C38]'
                  }`}
                  style={{
                    background: selectedPreset === p ? activeAccent.hex : undefined,
                  }}
                >
                  {p}
                </button>
              ))}
            </div>
          </div>

          {/* 10 Vertical Band Sliders */}
          <div className="bg-[#101014] border border-[#22222C] rounded-2xl p-5 shadow-inner">
            <div className="grid grid-cols-10 gap-1 h-56">
              {EQ_FREQUENCIES.map((freq, i) => (
                <div key={freq} className="flex flex-col items-center justify-between h-full py-1">
                  {/* dB Label */}
                  <span className="text-[10px] font-mono font-semibold text-gray-400">
                    {bands[i] > 0 ? `+${bands[i]}` : bands[i]}
                  </span>

                  {/* Vertical Slider Area */}
                  <div className="w-8 h-36 flex items-center justify-center relative">
                    {/* Center zero line indicator */}
                    <div className="absolute w-full h-[1px] bg-white/10 pointer-events-none" />

                    <input
                      type="range"
                      min={-12}
                      max={12}
                      step={1}
                      value={bands[i]}
                      onChange={(e) => handleBandChange(i, e.target.value)}
                      className="cursor-pointer range-accent eq-slider"
                      style={{
                        width: '120px',
                        transform: 'rotate(-90deg)',
                        transformOrigin: 'center center',
                      }}
                    />
                  </div>

                  {/* Frequency Label */}
                  <span className="text-[11px] font-bold text-gray-300 font-mono">
                    {freq >= 1000 ? `${freq / 1000}k` : `${freq}`}
                  </span>
                </div>
              ))}
            </div>
          </div>

          {/* Additional Effects: Bass Boost & Loudness Normalization */}
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            {/* Bass Boost */}
            <div className="bg-[#1A1A22] border border-[#2A2A38] rounded-2xl p-4 space-y-2">
              <div className="flex items-center justify-between">
                <span className="text-xs font-bold text-white">Sub-Bass Boost</span>
                <span className="text-xs font-mono text-emerald-400 font-semibold">
                  +{bassBoost * 1.5} dB
                </span>
              </div>
              <input
                type="range"
                min={0}
                max={10}
                step={0.5}
                value={bassBoost}
                onChange={(e) => handleBassBoostChange(e.target.value)}
                className="w-full range-accent cursor-pointer"
              />
              <p className="text-[10px] text-gray-500">
                Low-shelf acoustic sub-bass filter enhancement
              </p>
            </div>

            {/* Audio Normalization (Spotify standard) */}
            <div className="bg-[#1A1A22] border border-[#2A2A38] rounded-2xl p-4 flex items-center justify-between">
              <div>
                <div className="flex items-center gap-1.5 font-bold text-xs text-white">
                  <ShieldCheck size={16} className="text-emerald-400" />
                  <span>Volume Normalization</span>
                </div>
                <div className="text-[10px] text-gray-400 mt-1 max-w-[200px]">
                  Equalize volume across all songs (-14 LUFS standard)
                </div>
              </div>

              <button
                type="button"
                onClick={handleToggleNormalization}
                className={`w-11 h-6 rounded-full transition-colors relative p-0.5 cursor-pointer ${
                  normalization ? 'bg-emerald-500' : 'bg-gray-700'
                }`}
              >
                <div
                  className={`w-5 h-5 rounded-full bg-white shadow-md transition-transform ${
                    normalization ? 'translate-x-5' : 'translate-x-0'
                  }`}
                />
              </button>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
