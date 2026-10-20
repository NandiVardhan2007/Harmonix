import React, { useState, useEffect, useRef } from 'react';
import {
  Search,
  Film,
  Music,
  Disc,
  Flame,
  Sparkles,
  X,
  Play,
  Loader2,
  TrendingUp,
  SlidersHorizontal,
} from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';
import { useTheme } from '../context/ThemeContext';
import { SaavnService } from '../services/saavn';
import { YouTubeService } from '../services/youtube';
import { AudiusService } from '../services/audius';
import TrackRow from '../components/TrackRow';
import ShelfCard from '../components/ShelfCard';
import HorizontalShelf from '../components/HorizontalShelf';

const GENRE_CARDS = [
  { name: 'Telugu Blockbusters', color: 'from-red-600 to-rose-900', query: 'telugu hits' },
  { name: 'Tamil Mass & Melody', color: 'from-orange-600 to-amber-900', query: 'tamil hits' },
  { name: 'Tollywood 2026', color: 'from-emerald-600 to-teal-900', query: 'telugu songs 2026' },
  { name: 'Bollywood Top Hits', color: 'from-indigo-600 to-blue-900', query: 'bollywood hits' },
  { name: 'Malayalam Magic', color: 'from-purple-600 to-pink-900', query: 'malayalam hits' },
  { name: 'Kannada Chartbusters', color: 'from-yellow-600 to-orange-900', query: 'kannada hits' },
  { name: 'Chill & Acoustic', color: 'from-teal-600 to-emerald-950', query: 'acoustic chill' },
  { name: 'Lofi Midnight', color: 'from-blue-600 to-slate-900', query: 'lofi beats' },
];

export default function DiscoverScreen({
  initialQuery = '',
  onSelectAlbum,
  onSelectPlaylist,
}) {
  const { playTrack, playQueue } = usePlayer();
  const { activeAccent } = useTheme();

  const [query, setQuery] = useState(initialQuery);
  const [filter, setFilter] = useState('ALL'); // 'ALL' | 'SONGS' | 'ALBUMS' | 'PLAYLISTS' | 'YOUTUBE' | 'AUDIUS'

  // Discover feed data (live songs & albums shown immediately)
  const [trendingSongs, setTrendingSongs] = useState([]);
  const [popularAlbums, setPopularAlbums] = useState([]);
  const [featuredPlaylists, setFeaturedPlaylists] = useState([]);
  const [loadingFeed, setLoadingFeed] = useState(true);

  // Search results data
  const [tracks, setTracks] = useState([]);
  const [albums, setAlbums] = useState([]);
  const [playlists, setPlaylists] = useState([]);
  const [ytTracks, setYtTracks] = useState([]);
  const [audiusTracks, setAudiusTracks] = useState([]);
  const [loadingSearch, setLoadingSearch] = useState(false);

  // Load live discover feed on mount
  useEffect(() => {
    let isMounted = true;
    const loadDiscoverFeed = async () => {
      try {
        const [trRes, albRes, plRes] = await Promise.allSettled([
          SaavnService.trending(25),
          SaavnService.searchAlbums('2026', 14),
          SaavnService.featuredPlaylists(14),
        ]);

        if (isMounted) {
          if (trRes.status === 'fulfilled' && trRes.value?.length) {
            setTrendingSongs(trRes.value);
          }
          if (albRes.status === 'fulfilled' && albRes.value?.length) {
            setPopularAlbums(albRes.value);
          }
          if (plRes.status === 'fulfilled' && plRes.value?.length) {
            setFeaturedPlaylists(plRes.value);
          }
        }
      } catch (err) {
        console.warn('Error loading discover feed:', err);
      } finally {
        if (isMounted) setLoadingFeed(false);
      }
    };

    loadDiscoverFeed();
    return () => {
      isMounted = false;
    };
  }, []);

  // Sync with initialQuery when prop updates
  useEffect(() => {
    if (initialQuery !== undefined && initialQuery !== query) {
      setQuery(initialQuery);
      if (initialQuery.trim()) {
        executeSearch(initialQuery);
      }
    }
  }, [initialQuery]);

  const executeSearch = async (q) => {
    if (!q || !q.trim()) {
      setTracks([]);
      setAlbums([]);
      setPlaylists([]);
      setYtTracks([]);
      setAudiusTracks([]);
      return;
    }

    setLoadingSearch(true);
    try {
      const [songsRes, albumsRes, plRes, ytRes, audRes] = await Promise.allSettled([
        SaavnService.search(q, 25),
        SaavnService.searchAlbums(q, 12),
        SaavnService.searchPlaylists(q, 10),
        YouTubeService.search(q, 10),
        AudiusService.search(q, 10),
      ]);

      if (songsRes.status === 'fulfilled') setTracks(songsRes.value || []);
      if (albumsRes.status === 'fulfilled') setAlbums(albumsRes.value || []);
      if (plRes.status === 'fulfilled') setPlaylists(plRes.value || []);
      if (ytRes.status === 'fulfilled') setYtTracks(ytRes.value || []);
      if (audRes.status === 'fulfilled') setAudiusTracks(audRes.value || []);
    } catch (e) {
      console.warn('Search error:', e);
    } finally {
      setLoadingSearch(false);
    }
  };

  const handleInputChange = (e) => {
    const val = e.target.value;
    setQuery(val);
    if (!val.trim()) {
      setTracks([]);
      setAlbums([]);
      setPlaylists([]);
      setYtTracks([]);
      setAudiusTracks([]);
    }
  };

  const handleKeyDown = (e) => {
    if (e.key === 'Enter') {
      executeSearch(query);
    }
  };

  const handleClear = () => {
    setQuery('');
    setTracks([]);
    setAlbums([]);
    setPlaylists([]);
    setYtTracks([]);
    setAudiusTracks([]);
  };

  const handleGenreClick = (genreQuery) => {
    setQuery(genreQuery);
    executeSearch(genreQuery);
  };

  const hasSearchQuery = query.trim().length > 0;

  return (
    <div className="flex-1 overflow-y-auto px-8 py-7 pb-36 space-y-7 select-none">
      {/* 1. Header & Dedicated Search Input Bar */}
      <div className="space-y-4">
        <div className="flex items-center justify-between">
          <div>
            <h1 className="text-3xl font-extrabold text-white tracking-tight">
              Discover & Search
            </h1>
            <p className="text-xs text-gray-400 mt-0.5 font-medium">
              Explore 320kbps HD music across JioSaavn, YouTube & Audius
            </p>
          </div>
        </div>

        {/* In-Page Interactive Search Input */}
        <div className="relative max-w-2xl">
          <div className="absolute inset-y-0 left-0 pl-3.5 flex items-center pointer-events-none text-gray-400">
            <Search size={18} />
          </div>
          <input
            type="text"
            value={query}
            onChange={handleInputChange}
            onKeyDown={handleKeyDown}
            placeholder="Search songs, albums, artists, soundtracks or paste YouTube links..."
            className="w-full bg-[#181824] hover:bg-[#1E1E2C] focus:bg-[#202030] text-sm text-white placeholder-gray-500 rounded-xl pl-11 pr-24 py-3 border border-[#2A2A3C] focus:border-red-500/80 outline-none transition-all shadow-inner"
            style={{
              borderColor: hasSearchQuery ? activeAccent.hex : undefined,
            }}
          />
          <div className="absolute inset-y-0 right-0 pr-2.5 flex items-center gap-1.5">
            {hasSearchQuery && (
              <button
                onClick={handleClear}
                className="p-1 rounded-full text-gray-400 hover:text-white hover:bg-white/10 transition cursor-pointer"
                title="Clear"
              >
                <X size={15} />
              </button>
            )}
            <button
              onClick={() => executeSearch(query)}
              className="px-3 py-1.5 rounded-lg text-xs font-bold text-white shadow transition cursor-pointer"
              style={{ background: activeAccent.hex }}
            >
              Search
            </button>
          </div>
        </div>

        {/* Filter Pills with Horizontal Smooth Scrolling */}
        {hasSearchQuery && (
          <HorizontalShelf innerClassName="flex items-center gap-2">
            {['ALL', 'SONGS', 'ALBUMS', 'PLAYLISTS', 'YOUTUBE', 'AUDIUS'].map((f) => (
              <button
                key={f}
                onClick={() => setFilter(f)}
                className={`px-3.5 py-1.5 rounded-full text-xs font-bold transition-all flex-shrink-0 cursor-pointer ${
                  filter === f
                    ? 'bg-white text-black shadow-md'
                    : 'bg-[#1C1C26] text-gray-400 hover:text-white hover:bg-[#282836] border border-[#2A2A38]'
                }`}
              >
                {f}
              </button>
            ))}
          </HorizontalShelf>
        )}
      </div>

      {/* 2. Loading State */}
      {loadingSearch ? (
        <div className="flex flex-col items-center justify-center py-20 text-gray-400 gap-3">
          <Loader2 size={32} className="animate-spin" style={{ color: activeAccent.hex }} />
          <div className="text-sm font-medium">Searching high-fidelity tracks across all platforms...</div>
        </div>
      ) : !hasSearchQuery ? (
        /* 3. DISCOVER FEED (When search query is empty) */
        <div className="space-y-9">
          {/* A. Trending Songs Right Now */}
          <section className="space-y-4">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2.5">
                <Flame size={20} className="text-orange-500" />
                <div>
                  <h2 className="text-xl font-bold text-white tracking-tight">
                    Trending Songs Right Now
                  </h2>
                  <p className="text-xs text-gray-400">
                    Most played tracks streaming in lossless 320kbps
                  </p>
                </div>
              </div>
              {trendingSongs.length > 0 && (
                <button
                  onClick={() => playQueue(trendingSongs, 0)}
                  className="flex items-center gap-1.5 px-3.5 py-1.5 rounded-full text-xs font-bold text-white shadow-md hover:scale-105 active:scale-95 transition cursor-pointer"
                  style={{ background: activeAccent.hex }}
                >
                  <Play size={13} fill="white" />
                  <span>Play All</span>
                </button>
              )}
            </div>

            {loadingFeed ? (
              <div className="space-y-2">
                {[...Array(5)].map((_, i) => (
                  <div key={i} className="h-14 bg-[#181824] rounded-xl animate-pulse" />
                ))}
              </div>
            ) : trendingSongs.length > 0 ? (
              <div className="bg-[#14141C] border border-[#222230] rounded-2xl p-2 divide-y divide-[#1F1F2C] shadow-lg">
                {trendingSongs.slice(0, 12).map((track, i) => (
                  <TrackRow
                    key={track.id || i}
                    track={track}
                    index={i}
                    onPlay={() => playQueue(trendingSongs, i)}
                  />
                ))}
              </div>
            ) : (
              <div className="text-center py-8 text-gray-500 text-sm">
                Connect to internet to load real-time trending tracks.
              </div>
            )}
          </section>

          {/* B. Popular Soundtracks & Movie Albums (Horizontal Shelf) */}
          {popularAlbums.length > 0 && (
            <section className="space-y-3.5">
              <div className="flex items-center gap-2">
                <Film size={20} style={{ color: activeAccent.hex }} />
                <h2 className="text-xl font-bold text-white tracking-tight">
                  Popular Soundtracks & Full Movie Albums
                </h2>
              </div>
              <HorizontalShelf>
                {popularAlbums.map((album) => (
                  <ShelfCard
                    key={album.id}
                    title={album.title}
                    subtitle={album.subtitle}
                    imageUrl={album.imageUrl}
                    onClick={() => onSelectAlbum && onSelectAlbum(album)}
                  />
                ))}
              </HorizontalShelf>
            </section>
          )}

          {/* C. Browse Categories & Genres Grid */}
          <section className="space-y-4">
            <div className="flex items-center gap-2">
              <Sparkles size={18} style={{ color: activeAccent.hex }} />
              <h2 className="text-xl font-bold text-white tracking-tight">
                Browse All Genres & Moods
              </h2>
            </div>
            <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 gap-4">
              {GENRE_CARDS.map((card) => (
                <div
                  key={card.name}
                  onClick={() => handleGenreClick(card.query)}
                  className={`h-28 rounded-2xl p-4 bg-gradient-to-br ${card.color} hover:scale-[1.03] active:scale-95 transition-all duration-200 cursor-pointer shadow-lg flex flex-col justify-between border border-white/10`}
                >
                  <div className="font-extrabold text-base text-white tracking-tight leading-snug">
                    {card.name}
                  </div>
                  <div className="text-[11px] font-bold text-white/80 flex items-center justify-between">
                    <span>Explore songs</span>
                    <span>→</span>
                  </div>
                </div>
              ))}
            </div>
          </section>

          {/* D. Featured Playlists & Charts (Horizontal Shelf) */}
          {featuredPlaylists.length > 0 && (
            <section className="space-y-3.5">
              <div className="flex items-center gap-2">
                <Disc size={20} style={{ color: activeAccent.hex }} />
                <h2 className="text-xl font-bold text-white tracking-tight">
                  Featured Playlists & Global Charts
                </h2>
              </div>
              <HorizontalShelf>
                {featuredPlaylists.map((pl) => (
                  <ShelfCard
                    key={pl.id}
                    title={pl.title}
                    subtitle={pl.subtitle}
                    imageUrl={pl.imageUrl}
                    onClick={() => onSelectPlaylist && onSelectPlaylist(pl)}
                  />
                ))}
              </HorizontalShelf>
            </section>
          )}
        </div>
      ) : (
        /* 4. SEARCH RESULTS (When user searched for something) */
        <div className="space-y-8">
          {/* Top Movie Albums Section */}
          {(filter === 'ALL' || filter === 'ALBUMS') && albums.length > 0 && (
            <section className="space-y-3.5">
              <div className="flex items-center gap-2">
                <Film size={20} style={{ color: activeAccent.hex }} />
                <h2 className="text-xl font-bold text-white tracking-tight">
                  Full Movie Soundtracks & Albums
                </h2>
              </div>
              <HorizontalShelf>
                {albums.map((album) => (
                  <ShelfCard
                    key={album.id}
                    title={album.title}
                    subtitle={album.subtitle}
                    imageUrl={album.imageUrl}
                    onClick={() => onSelectAlbum && onSelectAlbum(album)}
                  />
                ))}
              </HorizontalShelf>
            </section>
          )}

          {/* Songs Results */}
          {(filter === 'ALL' || filter === 'SONGS') && tracks.length > 0 && (
            <section className="space-y-4">
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-2">
                  <Music size={20} style={{ color: activeAccent.hex }} />
                  <h2 className="text-xl font-bold text-white tracking-tight">Songs (JioSaavn HD)</h2>
                </div>
                <button
                  onClick={() => playQueue(tracks, 0)}
                  className="flex items-center gap-1.5 px-3.5 py-1.5 rounded-full text-xs font-bold text-white shadow-md hover:scale-105 active:scale-95 transition cursor-pointer"
                  style={{ background: activeAccent.hex }}
                >
                  <Play size={13} fill="white" />
                  <span>Play All</span>
                </button>
              </div>
              <div className="bg-[#14141C] border border-[#222230] rounded-2xl p-2 divide-y divide-[#1F1F2C] shadow-lg">
                {tracks.map((track, i) => (
                  <TrackRow
                    key={track.id || i}
                    track={track}
                    index={i}
                    onPlay={() => playQueue(tracks, i)}
                  />
                ))}
              </div>
            </section>
          )}

          {/* Playlists Results */}
          {(filter === 'ALL' || filter === 'PLAYLISTS') && playlists.length > 0 && (
            <section className="space-y-3.5">
              <div className="flex items-center gap-2">
                <Disc size={20} style={{ color: activeAccent.hex }} />
                <h2 className="text-xl font-bold text-white tracking-tight">Curated Playlists</h2>
              </div>
              <HorizontalShelf>
                {playlists.map((pl) => (
                  <ShelfCard
                    key={pl.id}
                    title={pl.title}
                    subtitle={pl.subtitle}
                    imageUrl={pl.imageUrl}
                    onClick={() => onSelectPlaylist && onSelectPlaylist(pl)}
                  />
                ))}
              </HorizontalShelf>
            </section>
          )}

          {/* YouTube Results */}
          {(filter === 'ALL' || filter === 'YOUTUBE') && ytTracks.length > 0 && (
            <section className="space-y-4">
              <div className="flex items-center justify-between">
                <h2 className="text-xl font-bold text-white tracking-tight flex items-center gap-2">
                  <span className="text-red-500 font-black">▶</span> YouTube Music Streams
                </h2>
                <button
                  onClick={() => playQueue(ytTracks, 0)}
                  className="flex items-center gap-1.5 px-3.5 py-1.5 rounded-full text-xs font-bold text-white shadow-md hover:scale-105 active:scale-95 transition cursor-pointer"
                  style={{ background: activeAccent.hex }}
                >
                  <Play size={13} fill="white" />
                  <span>Play All</span>
                </button>
              </div>
              <div className="bg-[#14141C] border border-[#222230] rounded-2xl p-2 divide-y divide-[#1F1F2C] shadow-lg">
                {ytTracks.map((track, i) => (
                  <TrackRow
                    key={track.id || i}
                    track={track}
                    index={i}
                    onPlay={() => playQueue(ytTracks, i)}
                  />
                ))}
              </div>
            </section>
          )}

          {/* Audius Results */}
          {(filter === 'ALL' || filter === 'AUDIUS') && audiusTracks.length > 0 && (
            <section className="space-y-4">
              <div className="flex items-center justify-between">
                <h2 className="text-xl font-bold text-white tracking-tight flex items-center gap-2">
                  <span className="text-purple-400 font-black">◈</span> Audius Decentralized Tracks
                </h2>
                <button
                  onClick={() => playQueue(audiusTracks, 0)}
                  className="flex items-center gap-1.5 px-3.5 py-1.5 rounded-full text-xs font-bold text-white shadow-md hover:scale-105 active:scale-95 transition cursor-pointer"
                  style={{ background: activeAccent.hex }}
                >
                  <Play size={13} fill="white" />
                  <span>Play All</span>
                </button>
              </div>
              <div className="bg-[#14141C] border border-[#222230] rounded-2xl p-2 divide-y divide-[#1F1F2C] shadow-lg">
                {audiusTracks.map((track, i) => (
                  <TrackRow
                    key={track.id || i}
                    track={track}
                    index={i}
                    onPlay={() => playQueue(audiusTracks, i)}
                  />
                ))}
              </div>
            </section>
          )}

          {/* Empty search results fallback */}
          {tracks.length === 0 &&
            albums.length === 0 &&
            playlists.length === 0 &&
            ytTracks.length === 0 &&
            audiusTracks.length === 0 && (
              <div className="text-center py-16 text-gray-400 space-y-2">
                <div className="text-lg font-bold text-white">No results found for "{query}"</div>
                <div className="text-xs text-gray-500">
                  Try checking your spelling, searching another artist name, or explore one of the genres above.
                </div>
              </div>
            )}
        </div>
      )}
    </div>
  );
}
