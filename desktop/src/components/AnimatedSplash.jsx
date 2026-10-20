import React, { useState, useEffect, useRef } from 'react';

/**
 * AnimatedSplash - Harmonix Google-style intro screen
 * Replicates the exact choreography from android-native AnimatedSplash.kt:
 * 1. Logo in (340ms) - Harmonix mark fades and spring-scales in (0.7 -> 1.0) on black.
 * 2. Wordmark out (560ms) - "Harmonix" reveals to the right of the mark; the pair stays optically centered.
 * 3. Hold (600ms) - Fully revealed state pause.
 * 4. Collapse (460ms) - Wordmark retracts smoothly back into the mark.
 * 5. Pop & Handoff (300ms) - Confident 1.1x pop on the mark while scene fades to 0.
 * 6. Swaps in the main application.
 */
export default function AnimatedSplash({ onFinished }) {
  // Animation phase states:
  // 'initial' -> 'logo-in' -> 'wordmark-out' -> 'hold' -> 'collapse' -> 'pop-fade' -> 'done'
  const [phase, setPhase] = useState('initial');
  const onFinishedRef = useRef(onFinished);
  onFinishedRef.current = onFinished;
  const hasFinishedRef = useRef(false);

  const completeSplash = () => {
    if (hasFinishedRef.current) return;
    hasFinishedRef.current = true;
    setPhase('done');
    if (onFinishedRef.current) {
      onFinishedRef.current();
    }
  };

  useEffect(() => {
    // Check if user prefers reduced motion
    const prefersReducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    if (prefersReducedMotion) {
      const t = setTimeout(() => {
        completeSplash();
      }, 650);
      return () => clearTimeout(t);
    }

    // Step 1: Start logo-in immediately after mount
    const t0 = setTimeout(() => {
      setPhase('logo-in');
    }, 40);

    // Step 2: Reveal wordmark after logo settles
    const t1 = setTimeout(() => {
      setPhase('wordmark-out');
    }, 400);

    // Step 3: Hold fully revealed lockup
    const t2 = setTimeout(() => {
      setPhase('hold');
    }, 980);

    // Step 4: Collapse wordmark back into mark
    const t3 = setTimeout(() => {
      setPhase('collapse');
    }, 1580);

    // Step 5: Confident pop and fade scene
    const t4 = setTimeout(() => {
      setPhase('pop-fade');
    }, 2060);

    // Step 6: Complete splash and reveal main app
    const t5 = setTimeout(() => {
      completeSplash();
    }, 2420);

    return () => {
      clearTimeout(t0);
      clearTimeout(t1);
      clearTimeout(t2);
      clearTimeout(t3);
      clearTimeout(t4);
      clearTimeout(t5);
    };
  }, []);

  // Click or keypress to skip
  const handleSkip = () => {
    completeSplash();
  };

  if (phase === 'done') return null;

  // Compute animated style properties
  const isLogoVisible = phase !== 'initial';
  const isWordmarkRevealed = phase === 'wordmark-out' || phase === 'hold';
  const isPopping = phase === 'pop-fade';

  return (
    <div
      onClick={handleSkip}
      className={`fixed inset-0 z-[99999] bg-black flex items-center justify-center select-none cursor-pointer overflow-hidden transition-opacity duration-300 ${
        isPopping ? 'opacity-0 pointer-events-none' : 'opacity-100'
      }`}
      style={{
        transitionTimingFunction: 'cubic-bezier(0.215, 0.61, 0.355, 1)',
      }}
    >
      {/* Centered Group Container */}
      <div
        className="flex items-center justify-center transition-transform duration-220 ease-out"
        style={{
          transform: isPopping ? 'scale(1.12)' : 'scale(1.0)',
          transitionTimingFunction: 'cubic-bezier(0.215, 0.61, 0.355, 1)',
        }}
      >
        {/* Harmonix Symbol Mark */}
        <div
          className="flex-shrink-0 transition-all duration-400"
          style={{
            opacity: isLogoVisible ? 1 : 0,
            transform: isLogoVisible ? 'scale(1)' : 'scale(0.68)',
            transitionTimingFunction: 'cubic-bezier(0.34, 1.56, 0.64, 1)', // Bouncy spring
          }}
        >
          <svg
            viewBox="20 23 60 54"
            className="w-16 h-14 md:w-20 md:h-[72px] drop-shadow-[0_4px_24px_rgba(255,45,45,0.35)]"
            fill="none"
            xmlns="http://www.w3.org/2000/svg"
          >
            {/* Left Pill (White) */}
            <rect x="20" y="23" width="14" height="54" rx="7" fill="#FFFFFF" />
            {/* Right Pill (White) */}
            <rect x="66" y="23" width="14" height="54" rx="7" fill="#FFFFFF" />
            {/* Play Triangle (Brand Red) */}
            <path
              d="M40 37L40 63L60 50Z"
              fill="#FF0033"
              stroke="#FF0033"
              strokeWidth="4"
              strokeLinejoin="round"
            />
          </svg>
        </div>

        {/* Wordmark Container (Slides out from behind mark and expands group) */}
        <div
          className="overflow-hidden flex items-center transition-all"
          style={{
            maxWidth: isWordmarkRevealed ? '260px' : '0px',
            opacity: isWordmarkRevealed ? 1 : 0,
            transform: isWordmarkRevealed ? 'translateX(0)' : 'translateX(-16px)',
            transitionDuration: isWordmarkRevealed ? '560ms' : '460ms',
            transitionTimingFunction: isWordmarkRevealed
              ? 'cubic-bezier(0.215, 0.61, 0.355, 1)' // easeOut
              : 'cubic-bezier(0.65, 0.05, 0.36, 1)', // easeInOut
          }}
        >
          <span
            className="pl-3.5 md:pl-4 text-3xl md:text-4xl font-extrabold tracking-tight text-white whitespace-nowrap"
            style={{
              fontFamily: "'Outfit', 'Plus Jakarta Sans', sans-serif",
              letterSpacing: '-0.04em',
            }}
          >
            Harmonix
          </span>
        </div>
      </div>
    </div>
  );
}
