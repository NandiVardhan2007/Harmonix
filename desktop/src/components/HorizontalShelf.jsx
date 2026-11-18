import React, { useRef, useState, useEffect, useCallback } from 'react';
import { ChevronLeft, ChevronRight } from 'lucide-react';

export default function HorizontalShelf({
  children,
  className = '',
  innerClassName = 'flex items-center gap-3',
  step = 440,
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
          className="absolute -left-2 top-1/2 -translate-y-1/2 z-20 w-8 h-8 rounded-full apple-glass-modal border border-white/10 text-white shadow-xl flex items-center justify-center transition-all opacity-0 group-hover/shelf:opacity-100 hover:scale-105 active:scale-95 cursor-pointer backdrop-blur-xl"
          title="Previous"
          aria-label="Previous"
        >
          <ChevronLeft size={16} />
        </button>
      )}

      {/* Horizontal Scroll Area */}
      <div
        ref={containerRef}
        className="overflow-x-auto scroll-smooth pb-1 pt-0.5 scrollbar-none"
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
          className="absolute -right-2 top-1/2 -translate-y-1/2 z-20 w-8 h-8 rounded-full apple-glass-modal border border-white/10 text-white shadow-xl flex items-center justify-center transition-all opacity-0 group-hover/shelf:opacity-100 hover:scale-105 active:scale-95 cursor-pointer backdrop-blur-xl"
          title="Next"
          aria-label="Next"
        >
          <ChevronRight size={16} />
        </button>
      )}
    </div>
  );
}
