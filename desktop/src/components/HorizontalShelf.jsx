import React, { useRef, useState, useEffect, useCallback } from 'react';
import { ChevronLeft, ChevronRight } from 'lucide-react';

export default function HorizontalShelf({
  children,
  className = '',
  innerClassName = 'flex items-center gap-4',
  step = 420,
}) {
  const containerRef = useRef(null);
  const [canScrollLeft, setCanScrollLeft] = useState(false);
  const [canScrollRight, setCanScrollRight] = useState(false);

  const checkScroll = useCallback(() => {
    const el = containerRef.current;
    if (!el) return;
    const { scrollLeft, scrollWidth, clientWidth } = el;
    setCanScrollLeft(scrollLeft > 4);
    setCanScrollRight(scrollLeft + clientWidth < scrollWidth - 6);
  }, []);

  useEffect(() => {
    const el = containerRef.current;
    if (!el) return;

    checkScroll();

    // Attach non-passive wheel listener to allow horizontal mouse-wheel scrolling on Windows
    const onWheel = (e) => {
      if (Math.abs(e.deltaY) > Math.abs(e.deltaX)) {
        const atLeft = el.scrollLeft <= 0;
        const atRight = el.scrollLeft + el.clientWidth >= el.scrollWidth - 1;
        if ((e.deltaY < 0 && !atLeft) || (e.deltaY > 0 && !atRight)) {
          e.preventDefault();
          el.scrollLeft += e.deltaY;
          checkScroll();
        }
      }
    };

    el.addEventListener('wheel', onWheel, { passive: false });
    el.addEventListener('scroll', checkScroll, { passive: true });
    window.addEventListener('resize', checkScroll);

    return () => {
      el.removeEventListener('wheel', onWheel);
      el.removeEventListener('scroll', checkScroll);
      window.removeEventListener('resize', checkScroll);
    };
  }, [checkScroll]);

  // Re-check when children update
  useEffect(() => {
    const timer = setTimeout(checkScroll, 150);
    return () => clearTimeout(timer);
  }, [children, checkScroll]);

  const scrollBy = (amount) => {
    if (containerRef.current) {
      containerRef.current.scrollBy({ left: amount, behavior: 'smooth' });
      setTimeout(checkScroll, 320);
    }
  };

  return (
    <div className={`relative group/shelf ${className}`}>
      {/* Left Scroll Button */}
      {canScrollLeft && (
        <button
          onClick={() => scrollBy(-step)}
          className="absolute -left-3 top-1/2 -translate-y-1/2 z-20 w-9 h-9 rounded-full bg-[#181824]/90 hover:bg-[#282838] border border-white/20 text-white shadow-2xl flex items-center justify-center transition-all opacity-0 group-hover/shelf:opacity-100 hover:scale-110 active:scale-95 cursor-pointer backdrop-blur-md"
          title="Scroll left"
          aria-label="Scroll left"
        >
          <ChevronLeft size={20} />
        </button>
      )}

      {/* Horizontal Scroll Area */}
      <div
        ref={containerRef}
        className="overflow-x-auto scroll-smooth pb-2 pt-1 scrollbar-none"
        style={{ scrollbarWidth: 'none', msOverflowStyle: 'none' }}
      >
        <div className={innerClassName}>
          {children}
        </div>
      </div>

      {/* Right Scroll Button */}
      {canScrollRight && (
        <button
          onClick={() => scrollBy(step)}
          className="absolute -right-3 top-1/2 -translate-y-1/2 z-20 w-9 h-9 rounded-full bg-[#181824]/90 hover:bg-[#282838] border border-white/20 text-white shadow-2xl flex items-center justify-center transition-all opacity-0 group-hover/shelf:opacity-100 hover:scale-110 active:scale-95 cursor-pointer backdrop-blur-md"
          title="Scroll right"
          aria-label="Scroll right"
        >
          <ChevronRight size={20} />
        </button>
      )}
    </div>
  );
}
