import React, { useState, useEffect } from 'react';
import { X, Sliders, RotateCcw } from 'lucide-react';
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
    <div className="fixed inset-0 bg-black/60 backdrop-blur-xl flex items-center justify-center z-50 p-4 select-none animate-in fade-in duration-150">
      <div className="apple-glass-modal rounded-2xl w-full max-w-2xl overflow-hidden shadow-2xl flex flex-col">
        {/* Header */}
        <div className="px-6 py-4 border-b border-white/[0.06] flex items-center justify-between">
          <div className="flex items-center gap-2.5">
            <Sliders size={18} style={{ color: activeAccent.hex }} />
            <div>
              <h2 className="font-semibold text-sm text-white">Equalizer</h2>
              <p className="text-[11px] text-white/50">10-Band Parametric Audio Processor</p>
            </div>
          </div>
          <div className="flex items-center gap-2">
            <button
              onClick={handleReset}
              className="flex items-center gap-1 px-2.5 py-1 rounded-md bg-white/[0.06] hover:bg-white/[0.10] text-[11px] font-medium text-white/70 hover:text-white transition-colors cursor-pointer"
              title="Reset to Flat"
            >
              <RotateCcw size={12} />
              <span>Reset</span>
            </button>
            <button
              onClick={onClose}
              className="p-1 rounded-md text-white/40 hover:text-white hover:bg-white/[0.08] transition-colors cursor-pointer"
            >
              <X size={16} />
            </button>
          </div>
        </div>

        {/* Content */}
        <div className="p-6 space-y-6">
          {/* Preset Buttons */}
          <div>
            <div className="flex items-center justify-between mb-2">
              <label className="text-[11px] font-semibold text-white/40 uppercase tracking-wider">
                Presets
              </label>
              <span className="text-[11px] font-medium text-white/50">
                Active: <span className="text-white font-semibold">{selectedPreset}</span>
              </span>
            </div>
            <div className="flex flex-wrap gap-1.5">
              {Object.keys(EQ_PRESETS).map((p) => (
                <button
                  key={p}
                  onClick={() => handlePresetSelect(p)}
                  className={`px-3 py-1 rounded-md text-xs font-medium transition-all cursor-pointer ${
                    selectedPreset === p
                      ? 'bg-white text-black font-semibold shadow-xs'
                      : 'bg-white/[0.06] text-white/70 hover:text-white hover:bg-white/[0.10]'
                  }`}
                >
                  {p}
                </button>
              ))}
            </div>
          </div>

          {/* 10 Vertical Sliders */}
          <div className="bg-white/[0.03] border border-white/[0.06] rounded-xl p-4">
            <div className="grid grid-cols-10 gap-2 h-44 items-center">
              {bands.map((gain, idx) => (
                <div key={idx} className="flex flex-col items-center justify-between h-full">
                  <span className="text-[10px] font-mono text-white/40 tabular-nums">
                    {gain > 0 ? `+${gain}` : gain}dB
                  </span>

                  <div className="h-28 flex items-center justify-center my-1">
                    <input
                      type="range"
                      min={-12}
                      max={12}
                      step={0.5}
                      value={gain}
                      onChange={(e) => handleBandChange(idx, e.target.value)}
                      className="eq-slider -rotate-90 w-24 h-1 bg-white/[0.12] rounded-full outline-none cursor-pointer"
                    />
                  </div>

                  <span className="text-[10px] font-mono text-white/60 tabular-nums">
                    {EQ_FREQUENCIES[idx] >= 1000
                      ? `${EQ_FREQUENCIES[idx] / 1000}k`
                      : EQ_FREQUENCIES[idx]}
                  </span>
                </div>
              ))}
            </div>
          </div>

          {/* Bass Boost & Sound Normalization Controls */}
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            {/* Bass Boost */}
            <div className="p-3.5 rounded-xl bg-white/[0.03] border border-white/[0.06] space-y-2">
              <div className="flex items-center justify-between text-xs">
                <span className="font-medium text-white/80">Bass Boost</span>
                <span className="font-mono text-[11px] text-white/50">{bassBoost.toFixed(1)} dB</span>
              </div>
              <input
                type="range"
                min={0}
                max={10}
                step={0.5}
                value={bassBoost}
                onChange={(e) => handleBassBoostChange(e.target.value)}
                className="w-full h-1 bg-white/[0.12] rounded-full outline-none cursor-pointer"
                style={{
                  background: `linear-gradient(to right, ${activeAccent.hex} 0%, ${activeAccent.hex} ${
                    (bassBoost / 10) * 100
                  }%, rgba(255, 255, 255, 0.12) ${(bassBoost / 10) * 100}%, rgba(255, 255, 255, 0.12) 100%)`,
                }}
              />
            </div>

            {/* Sound Normalization */}
            <div className="p-3.5 rounded-xl bg-white/[0.03] border border-white/[0.06] flex items-center justify-between">
              <div>
                <div className="text-xs font-medium text-white/80">Sound Check</div>
                <div className="text-[10px] text-white/40">Normalize volume across tracks</div>
              </div>
              <button
                onClick={handleToggleNormalization}
                className={`w-11 h-6 rounded-full transition-colors relative cursor-pointer ${
                  normalization ? 'bg-[#30D158]' : 'bg-white/[0.14]'
                }`}
              >
                <div
                  className={`w-5 h-5 rounded-full bg-white transition-transform duration-150 absolute top-0.5 shadow-sm ${
                    normalization ? 'translate-x-5' : 'translate-x-0.5'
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
