import React, { useState, useEffect } from 'react';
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
  { name: 'Telugu Blockbusters', color: 'from-rose-800/80 to-red-950/90', query: 'telugu hits' },
  { name: 'Tamil Mass & Melody', color: 'from-orange-800/80 to-amber-950/90', query: 'tamil hits' },
  { name: 'Tollywood 2026', color: 'from-emerald-800/80 to-teal-950/90', query: 'telugu songs 2026' },
  { name: 'Bollywood Top Hits', color: 'from-blue-800/80 to-indigo-950/90', query: 'bollywood hits' },
  { name: 'Malayalam Magic', color: 'from-purple-800/80 to-pink-950/90', query: 'malayalam hits' },
  { name: 'Kannada Chartbusters', color: 'from-amber-700/80 to-orange-950/90', query: 'kannada hits' },
  { name: 'Chill & Acoustic', color: 'from-teal-800/80 to-emerald-950/90', query: 'acoustic chill' },
  { name: 'Lofi Midnight', color: 'from-slate-800/80 to-zinc-950/90', query: 'lofi beats' },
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

  const [trendingSongs, setTrendingSongs] = useState([]);
  const [popularAlbums, setPopularAlbums] = useState([]);
  const [featuredPlaylists, setFeaturedPlaylists] = useState([]);
  const [loadingFeed, setLoadingFeed] = useState(true);

  const [tracks, setTracks] = useState([]);
  const [albums, setAlbums] = useState([]);
  const [playlists, setPlaylists] = useState([]);
  const [ytTracks, setYtTracks] = useState([]);
  const [audiusTracks, setAudiusTracks] = useState([]);
  const [loadingSearch, setLoadingSearch] = useState(false);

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
    <div className="flex-1 overflow-y-auto px-7 lg:px-9 py-6 pb-28 space-y-7 select-none scrollbar-none">
      {/* 1. Header & Dedicated Search Input */}
      <div className="space-y-4">
        <div>
          <h1 className="text-2xl lg:text-3xl font-bold text-white tracking-tight">
            Browse
          </h1>
          <p className="text-[12px] text-white/50 mt-0.5">
            Discover music across Lossless JioSaavn, YouTube &amp; Audius
          </p>
        </div>

        {/* Search Field */}
        <div className="relative max-w-2xl">
          <div className="absolute inset-y-0 left-0 pl-3.5 flex items-center pointer-events-none text-white/40">
            <Search size={16} />
          </div>
          <input
            type="text"
            value={query}
            onChange={handleInputChange}
            onKeyDown={handleKeyDown}
            placeholder="Search songs, albums, artists, or paste links..."
            className="w-full bg-white/[0.06] hover:bg-white/[0.09] focus:bg-white/[0.12] text-sm text-white placeholder-white/40 rounded-xl pl-10 pr-24 py-2.5 border border-white/[0.08] focus:border-white/[0.24] outline-none transition-all"
          />
          <div className="absolute inset-y-0 right-0 pr-2 flex items-center gap-1">
            {hasSearchQuery && (
              <button
                onClick={handleClear}
                className="p-1 rounded-full text-white/40 hover:text-white transition cursor-pointer"
                title="Clear"
              >
                <X size={14} />
              </button>
            )}
            <button
              onClick={() => executeSearch(query)}
              className="px-3 py-1 rounded-lg text-xs font-semibold text-white shadow-xs transition hover:brightness-110 active:scale-95 cursor-pointer"
              style={{ background: activeAccent.hex }}
            >
              Search
            </button>
          </div>
        </div>

        {/* Filter Segmented Control */}
        {hasSearchQuery && (
          <div className="p-0.5 rounded-lg bg-white/[0.06] border border-white/[0.06] inline-flex items-center overflow-x-auto max-w-full scrollbar-none">
            {['ALL', 'SONGS', 'ALBUMS', 'PLAYLISTS', 'YOUTUBE', 'AUDIUS'].map((f) => (
              <button
                key={f}
                onClick={() => setFilter(f)}
                className={`px-3 py-1 rounded-md text-xs font-medium transition-all flex-shrink-0 cursor-pointer ${
                  filter === f
                    ? 'bg-white text-black font-semibold shadow-xs'
                    : 'text-white/60 hover:text-white'
                }`}
              >
                {f}
              </button>
            ))}
          </div>
        )}
      </div>

      {/* 2. Loading State */}
      {loadingSearch ? (
        <div className="flex flex-col items-center justify-center py-20 text-white/50 gap-3">
          <Loader2 size={28} className="animate-spin" style={{ color: activeAccent.hex }} />
          <div className="text-xs font-medium">Searching music across sources...</div>
        </div>
      ) : !hasSearchQuery ? (
        /* 3. BROWSE FEED */
        <div className="space-y-8">
          {/* Trending Songs Table */}
          <section className="space-y-3">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2">
                <Flame size={18} className="text-orange-500" />
                <h2 className="text-[17px] font-semibold text-white tracking-tight">
                  Top Trending Right Now
                </h2>
              </div>
              {trendingSongs.length > 0 && (
                <button
                  onClick={() => playQueue(trendingSongs, 0)}
                  className="text-xs font-medium text-white/50 hover:text-white transition-colors cursor-pointer"
                >
                  Play All
                </button>
              )}
            </div>

            {loadingFeed ? (
              <div className="space-y-2">
                {[...Array(5)].map((_, i) => (
                  <div key={i} className="h-12 bg-white/[0.04] rounded-lg animate-pulse" />
                ))}
              </div>
            ) : trendingSongs.length > 0 ? (
              <div className="bg-white/[0.03] border border-white/[0.06] rounded-xl p-1.5 divide-y divide-white/[0.04]">
                {trendingSongs.slice(0, 10).map((track, i) => (
                  <TrackRow
                    key={track.id || i}
                    track={track}
                    index={i}
                    onPlay={() => playQueue(trendingSongs, i)}
                  />
                ))}
              </div>
            ) : (
              <div className="text-center py-8 text-white/40 text-xs">
                No connection to load trending tracks.
              </div>
            )}
          </section>

          {/* Popular Soundtracks Shelf */}
          {popularAlbums.length > 0 && (
            <section className="space-y-3">
              <div className="flex items-center gap-2">
                <Film size={18} style={{ color: activeAccent.hex }} />
                <h2 className="text-[17px] font-semibold text-white tracking-tight">
                  Popular Soundtracks &amp; Albums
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

          {/* Browse Genres & Moods Grid */}
          <section className="space-y-3">
            <h2 className="text-[17px] font-semibold text-white tracking-tight">
              Browse by Category
            </h2>
            <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 gap-3">
              {GENRE_CARDS.map((card) => (
                <div
                  key={card.name}
                  onClick={() => handleGenreClick(card.query)}
                  className={`h-24 rounded-xl p-3.5 bg-gradient-to-br ${card.color} hover:scale-[1.02] active:scale-95 transition-all duration-200 cursor-pointer shadow-sm flex flex-col justify-between border border-white/[0.08]`}
                >
                  <div className="font-semibold text-sm text-white tracking-tight leading-snug">
                    {card.name}
                  </div>
                  <div className="text-[11px] font-medium text-white/70 flex items-center justify-between">
                    <span>Explore</span>
                    <span>→</span>
                  </div>
                </div>
              ))}
            </div>
          </section>

          {/* Featured Playlists Shelf */}
          {featuredPlaylists.length > 0 && (
            <section className="space-y-3">
              <div className="flex items-center gap-2">
                <Disc size={18} style={{ color: activeAccent.hex }} />
                <h2 className="text-[17px] font-semibold text-white tracking-tight">
                  Curated Playlists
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
        /* 4. SEARCH RESULTS */
        <div className="space-y-7">
          {/* Albums Section */}
          {(filter === 'ALL' || filter === 'ALBUMS') && albums.length > 0 && (
            <section className="space-y-3">
              <h2 className="text-[17px] font-semibold text-white tracking-tight">
                Albums &amp; Soundtracks
              </h2>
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
            <section className="space-y-3">
              <div className="flex items-center justify-between">
                <h2 className="text-[17px] font-semibold text-white tracking-tight">
                  Songs (JioSaavn HD)
                </h2>
                <button
                  onClick={() => playQueue(tracks, 0)}
                  className="text-xs font-medium text-white/50 hover:text-white transition-colors cursor-pointer"
                >
                  Play All
                </button>
              </div>
              <div className="bg-white/[0.03] border border-white/[0.06] rounded-xl p-1.5 divide-y divide-white/[0.04]">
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
            <section className="space-y-3">
              <h2 className="text-[17px] font-semibold text-white tracking-tight">
                Playlists
              </h2>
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
            <section className="space-y-3">
              <div className="flex items-center justify-between">
                <h2 className="text-[17px] font-semibold text-white tracking-tight flex items-center gap-2">
                  <span className="text-red-500">▶</span> YouTube Music
                </h2>
                <button
                  onClick={() => playQueue(ytTracks, 0)}
                  className="text-xs font-medium text-white/50 hover:text-white transition-colors cursor-pointer"
                >
                  Play All
                </button>
              </div>
              <div className="bg-white/[0.03] border border-white/[0.06] rounded-xl p-1.5 divide-y divide-white/[0.04]">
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
            <section className="space-y-3">
              <div className="flex items-center justify-between">
                <h2 className="text-[17px] font-semibold text-white tracking-tight flex items-center gap-2">
                  <span className="text-purple-400">◈</span> Audius Music
                </h2>
                <button
                  onClick={() => playQueue(audiusTracks, 0)}
                  className="text-xs font-medium text-white/50 hover:text-white transition-colors cursor-pointer"
                >
                  Play All
                </button>
              </div>
              <div className="bg-white/[0.03] border border-white/[0.06] rounded-xl p-1.5 divide-y divide-white/[0.04]">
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

          {/* Empty fallback */}
          {tracks.length === 0 &&
            albums.length === 0 &&
            playlists.length === 0 &&
            ytTracks.length === 0 &&
            audiusTracks.length === 0 && (
              <div className="text-center py-16 text-white/50 space-y-1.5">
                <div className="text-base font-semibold text-white">No results found for "{query}"</div>
                <div className="text-xs text-white/40">
                  Try checking your spelling or searching for another artist or song.
                </div>
              </div>
            )}
        </div>
      )}
    </div>
  );
}
