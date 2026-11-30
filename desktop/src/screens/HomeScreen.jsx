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

  const hour = new Date().getHours();
  const greetingText =
    hour < 12
      ? 'Good morning'
      : hour < 17
      ? 'Good afternoon'
      : 'Good evening';
  const userGreetingName = currentUser?.displayName || settings.userName || '';

  // Apple Music Featured Hero Item
  const heroFeatured = featuredPlaylists[0] || trendingTracks[0] || null;

  return (
    <div className="flex-1 overflow-y-auto px-7 lg:px-9 py-6 pb-28 select-none scrollbar-none space-y-7">
      {/* 1. Header with Apple greeting and Segmented Control */}
      <header className="flex flex-col md:flex-row md:items-center justify-between gap-4 border-b border-white/[0.06] pb-5">
        <div>
          <h1 className="text-2xl lg:text-3xl font-bold text-white tracking-tight">
            {greetingText}{userGreetingName ? `, ${userGreetingName}` : ''}
          </h1>
          <p className="text-[12px] text-white/50 mt-0.5 font-normal">
            Lossless Audio • Synced Live Lyrics • Pure High Fidelity
          </p>
        </div>

        <div className="flex items-center gap-3">
          {/* Apple Segmented Control */}
          <div className="p-0.5 rounded-lg bg-white/[0.06] border border-white/[0.06] inline-flex items-center">
            {[
              { id: 'ALL', label: 'All' },
              { id: 'MUSIC', label: 'Music' },
              { id: 'PODCASTS', label: 'Podcasts' },
            ].map((cat) => (
              <button
                key={cat.id}
                onClick={() => setActiveFilter(cat.id)}
                className={`px-3 py-1 rounded-md text-xs font-medium transition-all cursor-pointer ${
                  activeFilter === cat.id
                    ? 'bg-white text-black shadow-sm font-semibold'
                    : 'text-white/60 hover:text-white'
                }`}
              >
                {cat.label}
              </button>
            ))}
          </div>

          <button
            onClick={handleRefresh}
            disabled={refreshing}
            className="p-1.5 rounded-lg bg-white/[0.06] hover:bg-white/[0.10] border border-white/[0.06] text-white/60 hover:text-white transition-all cursor-pointer active:scale-95"
            title="Refresh"
          >
            <RefreshCw size={13} className={refreshing ? 'animate-spin' : ''} style={{ color: refreshing ? activeAccent.hex : undefined }} />
          </button>
        </div>
      </header>

      {/* Loading Skeleton */}
      {loading && (
        <div className="space-y-6 animate-pulse">
          <div className="h-44 bg-white/[0.04] rounded-2xl border border-white/[0.06]" />
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
            {[...Array(6)].map((_, i) => (
              <div key={i} className="h-14 bg-white/[0.04] rounded-xl border border-white/[0.06]" />
            ))}
          </div>
        </div>
      )}

      {/* Apple Music Editorial Featured Banner */}
      {!loading && heroFeatured && activeFilter !== 'PODCASTS' && (
        <section className="relative rounded-2xl overflow-hidden bg-gradient-to-r from-white/[0.08] to-white/[0.02] border border-white/[0.08] p-6 flex flex-col md:flex-row items-center justify-between gap-6 shadow-sm">
          <div className="space-y-2 max-w-xl text-center md:text-left">
            <span className="text-[10px] font-semibold tracking-wider text-white/50 uppercase">
              Featured On Harmonix
            </span>
            <h2 className="text-2xl md:text-3xl font-bold text-white tracking-tight">
              {heroFeatured.title || heroFeatured.name}
            </h2>
            <p className="text-xs text-white/60 line-clamp-2">
              {heroFeatured.subtitle || heroFeatured.artist || 'Curated high-fidelity soundtrack streamed in lossless audio.'}
            </p>
            <div className="pt-2 flex items-center justify-center md:justify-start gap-3">
              <button
                onClick={() => {
                  if (heroFeatured.tracks) {
                    onSelectPlaylist(heroFeatured);
                  } else {
                    playTrack(heroFeatured);
                  }
                }}
                className="px-4 py-2 rounded-lg text-xs font-semibold text-white shadow-sm flex items-center gap-2 hover:scale-105 active:scale-95 transition-all cursor-pointer"
                style={{ background: activeAccent.hex }}
              >
                <Play size={13} fill="white" strokeWidth={0} />
                <span>Listen Now</span>
              </button>
            </div>
          </div>

          {heroFeatured.imageUrl && (
            <div className="w-36 h-36 md:w-44 md:h-44 rounded-xl overflow-hidden shadow-2xl flex-shrink-0 border border-white/[0.12]">
              <img
                src={heroFeatured.imageUrl}
                alt=""
                className="w-full h-full object-cover"
              />
            </div>
          )}
        </section>
      )}

      {/* 2. Quick Picks 6-Item Grid */}
      {!loading && shortcuts.length > 0 && activeFilter !== 'PODCASTS' && (
        <section className="space-y-3">
          <h2 className="text-[17px] font-semibold text-white tracking-tight">
            Top Picks
          </h2>
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-2.5">
            {shortcuts.map((track, i) => (
              <div
                key={track.id || i}
                onClick={() => playQueue(shortcuts, i)}
                className="group flex items-center justify-between bg-white/[0.04] hover:bg-white/[0.08] rounded-xl overflow-hidden border border-white/[0.06] hover:border-white/[0.12] transition-all duration-200 cursor-pointer pr-3.5 h-14"
              >
                <div className="flex items-center gap-3 truncate min-w-0">
                  <div className="w-14 h-14 bg-white/[0.06] flex-shrink-0 overflow-hidden">
                    {track.imageUrl ? (
                      <img
                        src={track.imageUrl}
                        alt=""
                        className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-300"
                        loading="lazy"
                      />
                    ) : (
                      <div className="w-full h-full flex items-center justify-center text-white/40">
                        <Music size={16} />
                      </div>
                    )}
                  </div>
                  <div className="truncate pr-1">
                    <div className="font-medium text-xs text-white truncate">
                      {track.title}
                    </div>
                    <div className="text-[11px] text-white/50 truncate mt-0.5">
                      {track.artist}
                    </div>
                  </div>
                </div>

                <button
                  onClick={(e) => {
                    e.stopPropagation();
                    playQueue(shortcuts, i);
                  }}
                  className="w-8 h-8 rounded-full flex items-center justify-center text-white opacity-0 group-hover:opacity-100 shadow-md hover:scale-105 active:scale-95 transition-all flex-shrink-0 cursor-pointer"
                  style={{ background: activeAccent.hex }}
                  title="Play"
                >
                  <Play size={12} fill="white" strokeWidth={0} className="ml-0.5" />
                </button>
              </div>
            ))}
          </div>
        </section>
      )}

      {/* 3. Genres & Moods Chips */}
      {!loading && activeFilter !== 'PODCASTS' && collections.length > 0 && (
        <section>
          <HorizontalShelf innerClassName="flex items-center gap-2">
            {collections.map((c) => (
              <button
                key={c.id}
                onClick={() => onOpenCollection(c.id)}
                className="px-3 py-1.5 rounded-lg bg-white/[0.05] hover:bg-white/[0.10] border border-white/[0.06] text-xs font-medium text-white/70 hover:text-white transition-all flex-shrink-0 cursor-pointer"
              >
                {c.title}
              </button>
            ))}
          </HorizontalShelf>
        </section>
      )}

      {/* PODCASTS VIEW */}
      {activeFilter === 'PODCASTS' && (
        <section className="space-y-4">
          <div className="flex items-center gap-2">
            <Headphones size={18} style={{ color: activeAccent.hex }} />
            <h2 className="text-[17px] font-semibold text-white tracking-tight">
              Popular Podcasts &amp; Shows
            </h2>
          </div>
          <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-3">
            {featuredPodcasts.map((pod) => (
              <ShelfCard
                key={pod.id}
                layout="grid"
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
        <div className="space-y-7">
          {/* Featured Playlists Shelf */}
          {featuredPlaylists.length > 0 && (
            <section className="space-y-3">
              <div className="flex items-center justify-between">
                <h2 className="text-[17px] font-semibold text-white tracking-tight">
                  Featured Playlists
                </h2>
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

          {/* Quick Picks Shelf */}
          {quickPicks.length > 0 && (
            <section className="space-y-3">
              <div className="flex items-center justify-between">
                <h2 className="text-[17px] font-semibold text-white tracking-tight">
                  Quick Picks
                </h2>
                <button
                  onClick={() => playQueue(quickPicks, 0)}
                  className="text-xs font-medium text-white/50 hover:text-white transition-colors cursor-pointer"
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

          {/* Recently Played Shelf */}
          {history.length > 0 && (
            <section className="space-y-3">
              <div className="flex items-center justify-between">
                <h2 className="text-[17px] font-semibold text-white tracking-tight">
                  Recently Played
                </h2>
                <button
                  onClick={() => playQueue(history, 0)}
                  className="text-xs font-medium text-white/50 hover:text-white transition-colors cursor-pointer"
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

          {/* Fresh Hits & New Releases Shelf */}
          {newReleases.length > 0 && (
            <section className="space-y-3">
              <div className="flex items-center justify-between">
                <h2 className="text-[17px] font-semibold text-white tracking-tight">
                  New Releases
                </h2>
                <button
                  onClick={() => playQueue(newReleases, 0)}
                  className="text-xs font-medium text-white/50 hover:text-white transition-colors cursor-pointer"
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

          {/* Trending Now Shelf */}
          {trendingTracks.length > 0 && (
            <section className="space-y-3">
              <div className="flex items-center justify-between">
                <h2 className="text-[17px] font-semibold text-white tracking-tight">
                  Trending Now
                </h2>
                <button
                  onClick={() => playQueue(trendingTracks, 0)}
                  className="text-xs font-medium text-white/50 hover:text-white transition-colors cursor-pointer"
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

          {/* Curated Collections Spotlight */}
          <section className="space-y-3">
            <h2 className="text-[17px] font-semibold text-white tracking-tight">
              Curated Spotlight
            </h2>
            <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-3">
              {collections.map((col) => (
                <ShelfCard
                  key={col.id}
                  layout="grid"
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
