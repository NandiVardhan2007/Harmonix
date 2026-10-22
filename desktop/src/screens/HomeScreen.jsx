import React, { useState, useEffect, useMemo } from 'react';
import {
  Sparkles,
  Flame,
  Headphones,
  RefreshCw,
  Play,
  Compass,
  Disc,
  Music,
  Zap,
  Clock,
} from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';
import { useTheme } from '../context/ThemeContext';
import { useAuth } from '../context/AuthContext';
import { SaavnService } from '../services/saavn';
import { CollectionService } from '../services/collections';
import { StorageService } from '../services/storage';
import { SyncService } from '../services/sync';
import { AuthService } from '../services/auth';
import ShelfCard from '../components/ShelfCard';
import HorizontalShelf from '../components/HorizontalShelf';

export default function HomeScreen({
  onSelectPlaylist,
  onSelectAlbum,
  onSelectPodcast,
  onOpenCollection,
}) {
  const { playQueue, playTrack } = usePlayer();
  const { activeAccent, settings } = useTheme();
  const { currentUser } = useAuth();

  const [activeFilter, setActiveFilter] = useState('ALL'); // 'ALL' | 'MUSIC' | 'PODCASTS'
  const [trendingTracks, setTrendingTracks] = useState([]);
  const [newReleases, setNewReleases] = useState([]);
  const [featuredPlaylists, setFeaturedPlaylists] = useState([]);
  const [featuredPodcasts, setFeaturedPodcasts] = useState([]);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [refreshKey, setRefreshKey] = useState(0);

  const [collections, setCollections] = useState(() => CollectionService.getCollections());
  const [history, setHistory] = useState(() => StorageService.getHistory());

  useEffect(() => {
    const handleStorageChange = () => {
      setCollections(CollectionService.getCollections());
      setHistory(StorageService.getHistory());
    };
    window.addEventListener('harmonix:storage-change', handleStorageChange);
    return () => window.removeEventListener('harmonix:storage-change', handleStorageChange);
  }, []);

  const loadData = async (force = false) => {
    try {
      if (force) setRefreshing(true);
      const [tRes, nrRes, plRes, podRes] = await Promise.allSettled([
        SaavnService.trending(25, force),
        SaavnService.newReleases(25, force),
        SaavnService.featuredPlaylists(16, force),
        SaavnService.featuredPodcasts(14, force),
      ]);

      if (tRes.status === 'fulfilled') setTrendingTracks(tRes.value);
      if (nrRes.status === 'fulfilled') setNewReleases(nrRes.value);
      if (plRes.status === 'fulfilled') setFeaturedPlaylists(plRes.value);
      if (podRes.status === 'fulfilled') setFeaturedPodcasts(podRes.value);
    } catch (err) {
      console.warn('Home data loading error:', err);
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  };

  useEffect(() => {
    loadData();
  }, []);

  const handleRefresh = async () => {
    setRefreshing(true);
    setRefreshKey(Date.now());
    try {
      if (AuthService.getCurrentUser()) {
        await SyncService.sync();
      }
      setHistory(StorageService.getHistory());
      setCollections(CollectionService.getCollections());
      await loadData(true);
    } catch (err) {
      console.warn('Home refresh failed:', err);
    } finally {
      setRefreshing(false);
    }
  };

  // Dynamic Spotify-style 6 Shortcuts Grid items matching Android rotation logic
  const shortcuts = useMemo(() => {
    if (history.length >= 6 && refreshKey === 0) {
      return history.slice(0, 6);
    }
    const nr = newReleases || [];
    const tr = trendingTracks || [];
    const seed = refreshKey !== 0 ? Math.abs(refreshKey % 10) : 0;
    const nrShifted = nr.length > 0 ? [...nr.slice(seed % nr.length), ...nr.slice(0, seed % nr.length)] : [];
    const trShifted = tr.length > 0 ? [...tr.slice(seed % tr.length), ...tr.slice(0, seed % tr.length)] : [];

    if (nrShifted.length > 0 && trShifted.length > 0) {
      return [...nrShifted.slice(0, 3), ...trShifted.slice(0, 3)];
    }
    if (nrShifted.length > 0) return nrShifted.slice(0, 6);
    if (trShifted.length > 0) return trShifted.slice(0, 6);
    return history.slice(0, 6);
  }, [history, newReleases, trendingTracks, refreshKey]);

  // Quick picks: diverse dynamic mixed tracks matching Android HomeViewModel
  const quickPicks = useMemo(() => {
    const nr = newReleases || [];
    const tr = trendingTracks || [];
    const list = [];
    const seen = new Set();
    const seed = refreshKey !== 0 ? Math.abs(refreshKey % 12) : 0;
    const nrRotated = nr.length > 0 ? [...nr.slice(seed % nr.length), ...nr.slice(0, seed % nr.length)] : [];
    const trOffset = tr.length > 0 ? [...tr.slice((6 + seed) % tr.length), ...tr.slice(0, (6 + seed) % tr.length)] : [];
    const maxLen = Math.max(nrRotated.length, trOffset.length);

    for (let i = 0; i < maxLen; i++) {
      if (nrRotated[i] && !seen.has(nrRotated[i].id)) {
        seen.add(nrRotated[i].id);
        list.push(nrRotated[i]);
      }
      if (trOffset[i] && !seen.has(trOffset[i].id)) {
        seen.add(trOffset[i].id);
        list.push(trOffset[i]);
      }
    }
    return list.length >= 6 ? list.slice(0, 12) : [...nr, ...tr].slice(0, 12);
  }, [newReleases, trendingTracks, refreshKey]);

  // Dynamic greeting based on current local hour
  const hour = new Date().getHours();
  const greetingText =
    hour < 12
      ? 'Good morning'
      : hour < 17
      ? 'Good afternoon'
      : 'Good evening';
  const userGreetingName = currentUser?.displayName || settings.userName || '';

  return (
    <div className="flex-1 overflow-y-auto px-8 py-7 pb-36 select-none bg-gradient-to-b from-[#161622]/50 via-transparent to-transparent">
      {/* 1. Header & Filters */}
      <header className="mb-7">
        <div className="flex items-center justify-between mb-4">
          <div>
            <h1 className="text-3xl font-extrabold text-white tracking-tight">
              {greetingText}{userGreetingName ? `, ${userGreetingName}` : ''}
            </h1>
            <p className="text-xs text-gray-400 mt-1 font-medium">
              320kbps Lossless Stream • Synced Lyrics • DES Decryption Active
            </p>
          </div>

          <button
            onClick={handleRefresh}
            disabled={refreshing}
            className="flex items-center gap-2 px-3.5 py-1.5 rounded-full bg-[#181822] hover:bg-[#22222E] border border-[#282838] text-xs font-semibold text-gray-300 hover:text-white transition-all cursor-pointer shadow-sm active:scale-95"
            title="Refresh feed"
          >
            <RefreshCw size={13} className={refreshing ? 'animate-spin text-amber-400' : ''} />
            <span>Refresh</span>
          </button>
        </div>

        {/* Category Pills: All | Music | Podcasts */}
        <div className="flex items-center gap-2.5">
          {[
            { id: 'ALL', label: 'All' },
            { id: 'MUSIC', label: 'Music' },
            { id: 'PODCASTS', label: 'Podcasts' },
          ].map((cat) => (
            <button
              key={cat.id}
              onClick={() => setActiveFilter(cat.id)}
              className={`px-4 py-1.5 rounded-full text-xs font-bold transition-all cursor-pointer flex-shrink-0 ${
                activeFilter === cat.id
                  ? 'bg-white text-black shadow-md'
                  : 'bg-[#181822] text-gray-400 hover:text-white hover:bg-[#22222E] border border-[#262634]'
              }`}
            >
              {cat.label}
            </button>
          ))}
        </div>
      </header>

      {/* Loading Skeleton */}
      {loading && (
        <div className="space-y-8 animate-pulse">
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3.5">
            {[...Array(6)].map((_, i) => (
              <div key={i} className="h-16 bg-[#161620] rounded-xl border border-[#22222E]" />
            ))}
          </div>
          <div className="space-y-3">
            <div className="h-6 w-48 bg-[#1E1E28] rounded-md" />
            <div className="flex gap-4">
              {[...Array(6)].map((_, i) => (
                <div key={i} className="w-44 h-56 bg-[#161620] rounded-2xl flex-shrink-0 border border-[#22222E]" />
              ))}
            </div>
          </div>
        </div>
      )}

      {/* 2. Quick Play 6-Item Shortcuts Grid */}
      {!loading && shortcuts.length > 0 && activeFilter !== 'PODCASTS' && (
        <section className="mb-8">
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3.5">
            {shortcuts.map((track, i) => (
              <div
                key={track.id || i}
                onClick={() => playQueue(shortcuts, i)}
                className="group flex items-center justify-between bg-[#15151E] hover:bg-[#1E1E2A] rounded-xl overflow-hidden border border-[#20202C] hover:border-[#323246] transition-all duration-200 cursor-pointer shadow-sm hover:shadow-lg pr-4 h-16"
              >
                <div className="flex items-center gap-3.5 truncate min-w-0">
                  <div className="w-16 h-16 bg-black/60 flex-shrink-0 overflow-hidden">
                    {track.imageUrl ? (
                      <img
                        src={track.imageUrl}
                        alt=""
                        className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-300"
                        loading="lazy"
                      />
                    ) : (
                      <div className="w-full h-full flex items-center justify-center text-gray-500">
                        <Music size={18} />
                      </div>
                    )}
                  </div>
                  <div className="truncate pr-2">
                    <div className="font-bold text-xs text-white truncate group-hover:text-white">
                      {track.title}
                    </div>
                    <div className="text-[11px] text-gray-400 truncate mt-0.5">
                      {track.artist}
                    </div>
                  </div>
                </div>

                <button
                  onClick={(e) => {
                    e.stopPropagation();
                    playQueue(shortcuts, i);
                  }}
                  className="w-9 h-9 rounded-full flex items-center justify-center text-white opacity-0 group-hover:opacity-100 shadow-xl hover:scale-110 active:scale-95 transition-all flex-shrink-0 cursor-pointer"
                  style={{ background: activeAccent.hex }}
                  title="Play"
                >
                  <Play size={14} fill="white" className="ml-0.5" />
                </button>
              </div>
            ))}
          </div>
        </section>
      )}

      {/* 3. Explore Genres & Moods Chips Carousel */}
      {!loading && activeFilter !== 'PODCASTS' && collections.length > 0 && (
        <section className="mb-8">
          <HorizontalShelf innerClassName="flex items-center gap-2">
            {collections.map((c) => (
              <button
                key={c.id}
                onClick={() => onOpenCollection(c.id)}
                className="px-3.5 py-1.5 rounded-full bg-[#161620] hover:bg-[#20202C] border border-[#262636] hover:border-gray-500 text-xs font-semibold text-gray-300 hover:text-white transition-all flex-shrink-0 cursor-pointer shadow-sm"
              >
                {c.title}
              </button>
            ))}
          </HorizontalShelf>
        </section>
      )}

      {/* PODCASTS VIEW */}
      {activeFilter === 'PODCASTS' && (
        <section className="space-y-4 mb-8">
          <div className="flex items-center gap-2">
            <Headphones size={20} style={{ color: activeAccent.hex }} />
            <h2 className="text-xl font-bold text-white tracking-tight">Popular Podcasts & Shows</h2>
          </div>
          <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4">
            {featuredPodcasts.map((pod) => (
              <ShelfCard
                key={pod.id}
                title={pod.title}
                subtitle={pod.publisher}
                imageUrl={pod.imageUrl}
                onClick={() => onSelectPodcast(pod)}
              />
            ))}
          </div>
        </section>
      )}

      {/* ALL & MUSIC VIEWS */}
      {activeFilter !== 'PODCASTS' && (
        <div className="space-y-8">
          {/* 4. Featured Playlists Shelf */}
          {featuredPlaylists.length > 0 && (
            <section>
              <div className="flex items-center justify-between mb-3.5">
                <div className="flex items-center gap-2">
                  <Disc size={18} style={{ color: activeAccent.hex }} />
                  <h2 className="text-xl font-bold text-white tracking-tight">
                    Featured Playlists & Charts
                  </h2>
                </div>
              </div>
              <HorizontalShelf>
                {featuredPlaylists.map((pl) => (
                  <ShelfCard
                    key={pl.id}
                    title={pl.title}
                    subtitle={pl.subtitle}
                    imageUrl={pl.imageUrl}
                    onClick={() => onSelectPlaylist(pl)}
                  />
                ))}
              </HorizontalShelf>
            </section>
          )}

          {/* Quick Picks Shelf (Dynamic Rotating Mix) */}
          {quickPicks.length > 0 && (
            <section>
              <div className="flex items-center justify-between mb-3.5">
                <div className="flex items-center gap-2">
                  <Zap size={18} style={{ color: activeAccent.hex }} />
                  <h2 className="text-xl font-bold text-white tracking-tight">
                    Quick Picks
                  </h2>
                </div>
                <button
                  onClick={() => playQueue(quickPicks, 0)}
                  className="text-xs font-semibold text-gray-400 hover:text-white transition-colors cursor-pointer"
                >
                  Play All
                </button>
              </div>
              <HorizontalShelf>
                {quickPicks.slice(0, 14).map((t, i) => (
                  <ShelfCard
                    key={t.id || i}
                    title={t.title}
                    subtitle={t.artist}
                    imageUrl={t.imageUrl}
                    onClick={() => playQueue(quickPicks, i)}
                    onPlay={() => playQueue(quickPicks, i)}
                  />
                ))}
              </HorizontalShelf>
            </section>
          )}

          {/* Recently Played Shelf (Only if listening history exists) */}
          {history.length > 0 && (
            <section>
              <div className="flex items-center justify-between mb-3.5">
                <div className="flex items-center gap-2">
                  <Clock size={18} style={{ color: activeAccent.hex }} />
                  <h2 className="text-xl font-bold text-white tracking-tight">
                    Recently Played
                  </h2>
                </div>
                <button
                  onClick={() => playQueue(history, 0)}
                  className="text-xs font-semibold text-gray-400 hover:text-white transition-colors cursor-pointer"
                >
                  Play All
                </button>
              </div>
              <HorizontalShelf>
                {history.slice(0, 14).map((t, i) => (
                  <ShelfCard
                    key={t.id || i}
                    title={t.title}
                    subtitle={t.artist}
                    imageUrl={t.imageUrl}
                    onClick={() => playQueue(history, i)}
                    onPlay={() => playQueue(history, i)}
                  />
                ))}
              </HorizontalShelf>
            </section>
          )}

          {/* 5. Fresh Hits & New Releases Shelf */}
          {newReleases.length > 0 && (
            <section>
              <div className="flex items-center justify-between mb-3.5">
                <div className="flex items-center gap-2">
                  <Sparkles size={18} style={{ color: activeAccent.hex }} />
                  <h2 className="text-xl font-bold text-white tracking-tight">
                    Fresh Hits & New Releases
                  </h2>
                </div>
                <button
                  onClick={() => playQueue(newReleases, 0)}
                  className="text-xs font-semibold text-gray-400 hover:text-white transition-colors cursor-pointer"
                >
                  Play All
                </button>
              </div>
              <HorizontalShelf>
                {newReleases.slice(0, 14).map((t, i) => (
                  <ShelfCard
                    key={t.id || i}
                    title={t.title}
                    subtitle={t.artist}
                    imageUrl={t.imageUrl}
                    onClick={() => playQueue(newReleases, i)}
                    onPlay={() => playQueue(newReleases, i)}
                  />
                ))}
              </HorizontalShelf>
            </section>
          )}

          {/* 6. Trending Now Shelf */}
          {trendingTracks.length > 0 && (
            <section>
              <div className="flex items-center justify-between mb-3.5">
                <div className="flex items-center gap-2">
                  <Flame size={18} className="text-orange-500" />
                  <h2 className="text-xl font-bold text-white tracking-tight">
                    Trending Now (Top 50 Superhits)
                  </h2>
                </div>
                <button
                  onClick={() => playQueue(trendingTracks, 0)}
                  className="text-xs font-semibold text-gray-400 hover:text-white transition-colors cursor-pointer"
                >
                  Play All
                </button>
              </div>
              <HorizontalShelf>
                {trendingTracks.slice(0, 14).map((t, i) => (
                  <ShelfCard
                    key={t.id || i}
                    title={t.title}
                    subtitle={t.artist}
                    imageUrl={t.imageUrl}
                    onClick={() => playQueue(trendingTracks, i)}
                    onPlay={() => playQueue(trendingTracks, i)}
                  />
                ))}
              </HorizontalShelf>
            </section>
          )}

          {/* 7. Curated Collections Spotlight */}
          <section>
            <div className="flex items-center justify-between mb-3.5">
              <div className="flex items-center gap-2">
                <Compass size={18} style={{ color: activeAccent.hex }} />
                <h2 className="text-xl font-bold text-white tracking-tight">
                  Curated South Spotlight & Artists
                </h2>
              </div>
            </div>
            <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4">
              {collections.map((col) => (
                <ShelfCard
                  key={col.id}
                  title={col.title}
                  subtitle={col.description}
                  imageUrl={col.artwork}
                  onClick={() => onOpenCollection(col.id)}
                />
              ))}
            </div>
          </section>
        </div>
      )}
    </div>
  );
}
