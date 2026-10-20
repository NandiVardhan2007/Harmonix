export const EQ_FREQUENCIES = [31, 63, 125, 250, 500, 1000, 2000, 4000, 8000, 16000];

export const EQ_PRESETS = {
  Flat: [0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
  'Bass Boost': [6, 5, 4, 2, 0, 0, 0, 0, 0, 0],
  'Treble Boost': [0, 0, 0, 0, 0, 1, 3, 5, 6, 7],
  Rock: [4, 3, 2, 0, -1, 1, 2, 3, 4, 4],
  Pop: [-1, 1, 3, 4, 3, 1, -1, 1, 2, 3],
  Jazz: [3, 2, 1, 2, -1, -1, 0, 1, 2, 3],
  Electronic: [5, 4, 2, 0, -2, 2, 1, 2, 4, 5],
  Vocal: [-2, -1, 0, 2, 4, 4, 3, 1, 0, -1],
  Acoustic: [3, 2, 1, 1, 2, 2, 3, 3, 3, 2],
};

class AudioEngine {
  constructor() {
    this.ctx = null;
    this.source = null;
    this.filters = [];
    this.compressor = null;
    this.bassBoostFilter = null;
    this.gainNode = null;
    this.isInitialized = false;

    this.bands = [0, 0, 0, 0, 0, 0, 0, 0, 0, 0];
    this.bassBoostAmount = 0; // 0 to 10
    this.normalizationEnabled = true;
  }

  init(audioElement) {
    if (this.isInitialized || !audioElement) return;

    try {
      const AudioCtx = window.AudioContext || window.webkitAudioContext;
      this.ctx = new AudioCtx();

      this.source = this.ctx.createMediaElementSource(audioElement);

      // Create 10 biquad peaking filters
      let lastNode = this.source;
      this.filters = EQ_FREQUENCIES.map((freq) => {
        const filter = this.ctx.createBiquadFilter();
        filter.type = 'peaking';
        filter.frequency.value = freq;
        filter.Q.value = 1.4;
        filter.gain.value = 0;

        lastNode.connect(filter);
        lastNode = filter;
        return filter;
      });

      // Bass Boost low-shelf filter
      this.bassBoostFilter = this.ctx.createBiquadFilter();
      this.bassBoostFilter.type = 'lowshelf';
      this.bassBoostFilter.frequency.value = 80;
      this.bassBoostFilter.gain.value = 0;
      lastNode.connect(this.bassBoostFilter);
      lastNode = this.bassBoostFilter;

      // Dynamics Compressor (Limiter / Spotify standard -14 LUFS loudness normalization)
      this.compressor = this.ctx.createDynamicsCompressor();
      this.compressor.threshold.value = -14.0;
      this.compressor.knee.value = 4.0;
      this.compressor.ratio.value = 10.0;
      this.compressor.attack.value = 0.002;
      this.compressor.release.value = 0.08;

      // Master Gain
      this.gainNode = this.ctx.createGain();
      this.gainNode.gain.value = 1.0;

      // Connect DSP chain
      lastNode.connect(this.compressor);
      this.compressor.connect(this.gainNode);
      this.gainNode.connect(this.ctx.destination);

      this.isInitialized = true;
    } catch (err) {
      console.warn('Web Audio API Equalizer initialization deferred:', err);
    }
  }

  resume() {
    if (this.ctx && this.ctx.state === 'suspended') {
      this.ctx.resume();
    }
  }

  setBandGain(index, gainDb) {
    this.bands[index] = gainDb;
    if (this.filters[index]) {
      this.filters[index].gain.value = gainDb;
    }
  }

  setPreset(name) {
    const preset = EQ_PRESETS[name];
    if (preset) {
      preset.forEach((gain, i) => this.setBandGain(i, gain));
    }
  }

  setBassBoost(level) {
    this.bassBoostAmount = level;
    if (this.bassBoostFilter) {
      this.bassBoostFilter.gain.value = level * 1.5; // Up to +15dB low-shelf
    }
  }

  setNormalization(enabled) {
    this.normalizationEnabled = enabled;
    if (this.compressor) {
      this.compressor.threshold.value = enabled ? -14.0 : 0.0;
    }
  }
}

export const EqualizerEngine = new AudioEngine();
