import React from 'react';
import { HARMONIX_LOGOS, useTheme } from '../context/ThemeContext';

/** Renders the user's selected Harmonix logo artwork (or a specified logo id). */
export default function HarmonixLogo({
  logoId = null,
  className = 'w-6 h-6 rounded-lg',
  alt = 'Harmonix',
}) {
  const theme = useTheme();
  const resolved =
    (logoId ? HARMONIX_LOGOS.find((item) => item.id === logoId) : theme?.activeLogo) ||
    HARMONIX_LOGOS[0];

  return (
    <img
      src={`./logos/${resolved.file}`}
      alt={alt}
      draggable={false}
      className={`object-cover select-none ${className}`}
    />
  );
}
