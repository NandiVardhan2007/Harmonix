import React, { createContext, useContext, useState, useEffect } from 'react';
import { StorageService } from '../services/storage';

export const ACCENT_PALETTES = [
  { name: 'Harmonix Red', hex: '#FF0033', warm: '#E50914', glow: 'rgba(255, 0, 51, 0.4)' },
  { name: 'Spotify Green', hex: '#1ED760', warm: '#169C46', glow: 'rgba(30, 215, 96, 0.4)' },
  { name: 'Electric Cyan', hex: '#00E5FF', warm: '#00B4D8', glow: 'rgba(0, 229, 255, 0.4)' },
  { name: 'Emerald Wave', hex: '#00E676', warm: '#00C853', glow: 'rgba(0, 230, 118, 0.4)' },
  { name: 'Solar Amber', hex: '#FFD600', warm: '#FFAB00', glow: 'rgba(255, 214, 0, 0.4)' },
  { name: 'Neon Rose', hex: '#FF4081', warm: '#F50057', glow: 'rgba(255, 64, 129, 0.4)' },
  { name: 'Royal Violet', hex: '#7C4DFF', warm: '#651FFF', glow: 'rgba(124, 77, 255, 0.4)' },
];

const ThemeContext = createContext();

export function ThemeProvider({ children }) {
  const [settings, setSettings] = useState(() => StorageService.getSettings());
  const [currentArtworkUrl, setCurrentArtworkUrl] = useState(null);
  const [ambientColor, setAmbientColor] = useState(null);

  const activeAccent = ACCENT_PALETTES[settings.appAccentIndex] || ACCENT_PALETTES[0];

  const setAccentIndex = (index) => {
    const next = { ...settings, appAccentIndex: index };
    setSettings(next);
    StorageService.saveSettings(next);
  };

  const updateSettings = (partial) => {
    const next = { ...settings, ...partial };
    setSettings(next);
    StorageService.saveSettings(next);
  };

  // Dynamic artwork color extraction
  useEffect(() => {
    if (!settings.dynamicArtworkTheme || !currentArtworkUrl) {
      setAmbientColor(null);
      return;
    }

    const img = new Image();
    img.crossOrigin = 'Anonymous';
    img.src = currentArtworkUrl;

    img.onload = () => {
      try {
        const canvas = document.createElement('canvas');
        const ctx = canvas.getContext('2d');
        canvas.width = 40;
        canvas.height = 40;
        ctx.drawImage(img, 0, 0, 40, 40);

        const data = ctx.getImageData(0, 0, 40, 40).data;
        let r = 0, g = 0, b = 0, count = 0;

        for (let i = 0; i < data.length; i += 16) {
          const red = data[i];
          const green = data[i + 1];
          const blue = data[i + 2];
          const brightness = (red * 299 + green * 587 + blue * 114) / 1000;
          // Favor vibrant non-black non-white pixels
          if (brightness > 25 && brightness < 235) {
            r += red;
            g += green;
            b += blue;
            count++;
          }
        }

        if (count > 0) {
          const avgR = Math.round(r / count);
          const avgG = Math.round(g / count);
          const avgB = Math.round(b / count);
          setAmbientColor(`rgb(${avgR}, ${avgG}, ${avgB})`);
        }
      } catch (err) {
        setAmbientColor(null);
      }
    };

    img.onerror = () => setAmbientColor(null);
  }, [currentArtworkUrl, settings.dynamicArtworkTheme]);

  // Apply CSS custom variables
  useEffect(() => {
    const root = document.documentElement;
    root.style.setProperty('--accent', activeAccent.hex);
    root.style.setProperty('--accent-warm', activeAccent.warm);
    root.style.setProperty('--accent-glow', activeAccent.glow);
    root.style.setProperty('--ambient-art', ambientColor || 'rgba(255, 0, 51, 0.15)');
  }, [activeAccent, ambientColor]);

  return (
    <ThemeContext.Provider
      value={{
        settings,
        activeAccent,
        setAccentIndex,
        updateSettings,
        setCurrentArtworkUrl,
        ambientColor,
      }}
    >
      {children}
    </ThemeContext.Provider>
  );
}

export function useTheme() {
  return useContext(ThemeContext);
}
