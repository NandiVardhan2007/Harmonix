import React, { createContext, useContext, useState, useEffect } from 'react';
import { StorageService } from '../services/storage';

export const ACCENT_PALETTES = [
  { name: 'Harmonix Coral', hex: '#FA2D48', warm: '#DC1F3A', glow: 'rgba(250, 45, 72, 0.4)' },
  { name: 'Harmonix Red', hex: '#FF0033', warm: '#E50914', glow: 'rgba(255, 0, 51, 0.4)' },
  { name: 'Pacific Blue', hex: '#0A84FF', warm: '#0071E3', glow: 'rgba(10, 132, 255, 0.4)' },
  { name: 'Mint Green', hex: '#30D158', warm: '#28CD41', glow: 'rgba(48, 209, 88, 0.4)' },
  { name: 'Amber Gold', hex: '#FF9F0A', warm: '#FF9500', glow: 'rgba(255, 159, 10, 0.4)' },
  { name: 'Electric Purple', hex: '#BF5AF2', warm: '#AF52DE', glow: 'rgba(191, 90, 242, 0.4)' },
  { name: 'Spotify Green', hex: '#1ED760', warm: '#169C46', glow: 'rgba(30, 215, 96, 0.4)' },
];

export const HARMONIX_LOGOS = [
  { id: 'vermilion', name: 'Vermilion', file: 'vermilion.png' },
  { id: 'ice_glass', name: 'Ice Glass', file: 'ice_glass.png' },
  { id: 'chalk', name: 'Chalk', file: 'chalk.png' },
  { id: 'ink', name: 'Ink', file: 'ink.png' },
  { id: 'ultramarine', name: 'Ultramarine', file: 'ultramarine.png' },
  { id: 'pistachio', name: 'Pistachio', file: 'pistachio.png' },
  { id: 'lagoon', name: 'Lagoon', file: 'lagoon.png' },
  { id: 'sunset', name: 'Sunset', file: 'sunset.png' },
  { id: 'orchid', name: 'Orchid', file: 'orchid.png' },
  { id: 'copper', name: 'Copper', file: 'copper.png' },
  { id: 'glacier', name: 'Glacier', file: 'glacier.png' },
  { id: 'midnight', name: 'Midnight', file: 'midnight.png' },
];

export const FONT_OPTIONS = [
  { id: 'default', name: 'System Sans (Platform Default)', family: "-apple-system, BlinkMacSystemFont, 'Segoe UI Variable', 'Segoe UI', Roboto, sans-serif" },
  { id: 'montserrat', name: 'Montserrat (Clean & Geometric)', family: "'Montserrat', sans-serif", googleFont: 'Montserrat:wght@400;500;600;700' },
  { id: 'syne', name: 'Syne (Avant-Garde & Stylish)', family: "'Syne', sans-serif", googleFont: 'Syne:wght@500;700;800' },
  { id: 'caveat', name: 'Caveat (Playful & Handwritten)', family: "'Caveat', cursive", googleFont: 'Caveat:wght@500;700' },
  { id: 'press_start_2p', name: 'Press Start 2P (Retro 8-Bit)', family: "'Press Start 2P', monospace", googleFont: 'Press+Start+2P' },
  { id: 'silkscreen', name: 'Silkscreen (Cyberpunk Pixel)', family: "'Silkscreen', monospace", googleFont: 'Silkscreen:wght@400;700' },
  { id: 'rubik_glitch', name: 'Rubik Glitch (Distorted Digital)', family: "'Rubik Glitch', cursive", googleFont: 'Rubik+Glitch' },
  { id: 'bungee', name: 'Bungee (Urban Pop Display)', family: "'Bungee', cursive", googleFont: 'Bungee' },
  { id: 'playfair', name: 'Playfair Display (Luxury Editorial)', family: "'Playfair Display', serif", googleFont: 'Playfair+Display:ital,wght@0,500;0,700;1,400' },
  { id: 'ubuntu', name: 'Ubuntu (Clean & Modern)', family: "'Ubuntu', sans-serif", googleFont: 'Ubuntu:wght@400;500;700' },
  { id: 'dynapuff', name: 'DynaPuff (Bubbly & Playful)', family: "'DynaPuff', cursive", googleFont: 'DynaPuff:wght@500;700' },
  { id: 'righteous', name: 'Righteous (Retro Synthwave)', family: "'Righteous', cursive", googleFont: 'Righteous' },
  { id: 'comfortaa', name: 'Comfortaa (Smooth & Rounded)', family: "'Comfortaa', cursive", googleFont: 'Comfortaa:wght@400;600;700' },
  { id: 'fredoka', name: 'Fredoka (Cute & Bouncy)', family: "'Fredoka', sans-serif", googleFont: 'Fredoka:wght@400;600;700' },
  { id: 'orbitron', name: 'Orbitron (Futuristic Sci-Fi)', family: "'Orbitron', sans-serif", googleFont: 'Orbitron:wght@500;700;900' },
  { id: 'cinzel', name: 'Cinzel (Cinematic Elegance)', family: "'Cinzel', serif", googleFont: 'Cinzel:wght@500;700' },
  { id: 'pacifico', name: 'Pacifico (Vintage Brush Script)', family: "'Pacifico', cursive", googleFont: 'Pacifico' },
  { id: 'black_ops_one', name: 'Black Ops One (Heavy Stencil)', family: "'Black Ops One', cursive", googleFont: 'Black+Ops+One' },
  { id: 'creepster', name: 'Creepster (Spooky Expressive)', family: "'Creepster', cursive", googleFont: 'Creepster' },
  { id: 'henny_penny', name: 'Henny Penny (Whimsical Carnival)', family: "'Henny Penny', cursive", googleFont: 'Henny+Penny' },
];

const ThemeContext = createContext();

export function ThemeProvider({ children }) {
  const [settings, setSettings] = useState(() => StorageService.getSettings());
  const [currentArtworkUrl, setCurrentArtworkUrl] = useState(null);
  const [ambientColor, setAmbientColor] = useState(null);

  const activeAccent = ACCENT_PALETTES[settings.appAccentIndex] || ACCENT_PALETTES[0];
  const activeLogo =
    HARMONIX_LOGOS.find((logo) => logo.id === (settings.appLogo || 'vermilion')) || HARMONIX_LOGOS[0];

  const setAccentIndex = (index) => {
    const next = { ...settings, appAccentIndex: index };
    setSettings(next);
    StorageService.saveSettings(next);
  };

  const setAppLogo = (logoId) => {
    const next = { ...settings, appLogo: logoId };
    setSettings(next);
    StorageService.saveSettings(next);
  };

  useEffect(() => {
    window.harmonixDesktop?.setAppLogo?.(activeLogo.file);
  }, [activeLogo.file]);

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

  // Apply Font Style dynamically across the entire desktop interface
  useEffect(() => {
    const fontId = settings.fontStyle || 'default';
    const found = FONT_OPTIONS.find((f) => f.id === fontId) || FONT_OPTIONS[0];

    if (found.googleFont) {
      let linkEl = document.getElementById('harmonix-custom-font');
      if (!linkEl) {
        linkEl = document.createElement('link');
        linkEl.id = 'harmonix-custom-font';
        linkEl.rel = 'stylesheet';
        document.head.appendChild(linkEl);
      }
      linkEl.href = `https://fonts.googleapis.com/css2?family=${found.googleFont}&display=swap`;
    }

    if (found.id === 'default') {
      document.body.style.fontFamily = '';
    } else {
      document.body.style.fontFamily = found.family;
    }
  }, [settings.fontStyle]);

  return (
    <ThemeContext.Provider
      value={{
        settings,
        activeAccent,
        activeLogo,
        setAccentIndex,
        setAppLogo,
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
