import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Button, Spinner, Surface } from '@heroui/react';
import {
  Camera,
  Check,
  CheckCircle2,
  Headphones,
  Heart,
  ListMusic,
  Play,
  RefreshCw,
  Search,
  UserCheck,
  UserMinus,
  UserPlus,
  Users,
  X,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { usePlayer } from '../context/PlayerContext';
import { useTheme } from '../context/ThemeContext';
import { SocialService, USERNAME_REGEX, USERNAME_RULE } from '../services/social';
import { StorageService } from '../services/storage';
import HarmonixLogo from '../components/HarmonixLogo';

function AvatarCircle({ src, name, sizeClass = 'w-20 h-20', accentHex }) {
  const initial = String(name || 'H').trim().charAt(0).toUpperCase() || 'H';
  if (src) {
    return (
      <img
        src={src}
        alt={name || 'Avatar'}
        className={`${sizeClass} rounded-full object-cover bg-white/10 flex-shrink-0`}
      />
    );
  }
  return (
    <div
      className={`${sizeClass} rounded-full flex items-center justify-center font-bold text-white shadow-md flex-shrink-0`}
      style={{ background: accentHex }}
    >
      {initial}
    </div>
  );
}

export default function ProfileScreen({ onNavigateSettings }) {
  const { currentUser, isAuthenticated, openAuthModal } = useAuth();
  const { currentTrack, isPlaying, playTrack } = usePlayer();
  const { activeAccent, activeLogo } = useTheme();

  const [loading, setLoading] = useState(false);
  const [profile, setProfile] = useState(null);
  const [stats, setStats] = useState(null);
  const [counts, setCounts] = useState({ friendsCount: 0, playlistsCount: 0, likedCount: 0 });
  const [friendsData, setFriendsData] = useState({
    friends: [],
    incomingRequests: [],
    outgoingRequests: [],
  });

  const [displayName, setDisplayName] = useState('');
  const [username, setUsername] = useState('');
  const [usernameStatus, setUsernameStatus] = useState(null); // null | { available, message }
  const [savingProfile, setSavingProfile] = useState(false);
  const [uploadingAvatar, setUploadingAvatar] = useState(false);
  const [feedback, setFeedback] = useState(null);
  const [error, setError] = useState(null);

  const [searchQuery, setSearchQuery] = useState('');
  const [searchingUsers, setSearchingUsers] = useState(false);
  const [searchResults, setSearchResults] = useState([]);

  const avatarInputRef = useRef(null);

  const loadAll = useCallback(async () => {
    if (!isAuthenticated) return;
    setLoading(true);
    const [profRes, frRes] = await Promise.all([
      SocialService.getProfileOverview(),
      SocialService.getFriendsOverview(),
    ]);
    setLoading(false);

    if (profRes.success && profRes.user) {
      setProfile(profRes.user);
      setStats(profRes.stats || null);
      setCounts({
        friendsCount: profRes.friendsCount || 0,
        playlistsCount: profRes.playlistsCount || 0,
        likedCount: profRes.likedCount || 0,
      });
      setDisplayName(profRes.user.displayName || '');
      setUsername(profRes.user.username || '');
    }
    if (frRes.success) {
      setFriendsData({
        friends: frRes.friends || [],
        incomingRequests: frRes.incomingRequests || [],
        outgoingRequests: frRes.outgoingRequests || [],
      });
    }
  }, [isAuthenticated]);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  useEffect(() => {
    const clean = username.trim().toLowerCase();
    if (!isAuthenticated || !clean) {
      setUsernameStatus(null);
      return;
    }
    if (!USERNAME_REGEX.test(clean)) {
      setUsernameStatus({ available: false, message: USERNAME_RULE });
      return;
    }
    if (profile?.username && clean === profile.username.toLowerCase()) {
      setUsernameStatus({ available: true, message: 'Current username' });
      return;
    }
    const timer = setTimeout(async () => {
      const res = await SocialService.checkUsernameAvailable(clean);
      setUsernameStatus({
        available: Boolean(res.available),
        message: res.available ? 'Available' : res.reason || 'Username already taken',
      });
    }, 280);
    return () => clearTimeout(timer);
  }, [username, profile?.username, isAuthenticated]);

  const handleSaveProfile = async (e) => {
    e.preventDefault();
    setError(null);
    setFeedback(null);
    const cleanUser = username.trim().toLowerCase();
    if (!USERNAME_REGEX.test(cleanUser)) {
      setError(USERNAME_RULE);
      return;
    }
    setSavingProfile(true);
    const res = await SocialService.updateProfile({
      displayName: displayName.trim(),
      username: cleanUser,
    });
    setSavingProfile(false);
    if (!res.success) {
      setError(res.error);
      return;
    }
    setProfile(res.user);
    setFeedback('Profile saved cleanly.');
  };

  const handleAvatarSelected = async (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setError(null);
    setFeedback(null);
    setUploadingAvatar(true);
    const res = await SocialService.uploadAvatar(file);
    setUploadingAvatar(false);
    e.target.value = '';
    if (!res.success) {
      setError(res.error);
      return;
    }
    setProfile((prev) => (prev ? { ...prev, avatarUrl: res.avatarUrl } : prev));
    setFeedback('Profile picture updated (static & GIF supported).');
  };

  const handleFriendSearch = async (e) => {
    e.preventDefault();
    if (!searchQuery.trim()) return;
    setSearchingUsers(true);
    const list = await SocialService.searchUsers(searchQuery);
    setSearchResults(list);
    setSearchingUsers(false);
  };

  const handleAddFriend = async (user) => {
    setError(null);
    const res = await SocialService.sendFriendRequest({ toUid: user.uid, username: user.username });
    if (!res.success) {
      setError(res.error);
      return;
    }
    setFeedback(`Friend request ${res.status === 'accepted' ? 'accepted' : 'sent'} for @${user.username}.`);
    await loadAll();
  };

  const handleRespondRequest = async (requestId, action) => {
    await SocialService.respondFriendRequest(requestId, action);
    await loadAll();
  };

  const handleRemoveFriend = async (friendUid) => {
    await SocialService.removeFriend(friendUid);
    await loadAll();
  };

  const localPlays = StorageService.getPlayStats().reduce((acc, s) => acc + (s.count || 0), 0);

  if (!isAuthenticated) {
    return (
      <div className="flex-1 flex items-center justify-center p-8 select-none">
        <Surface className="apple-sheet max-w-md w-full rounded-[32px] p-7 flex flex-col items-center text-center gap-4">
          <div className="w-24 h-24 rounded-full border border-white/[0.08] bg-white/[0.03] flex items-center justify-center">
            <div className="w-[70px] h-[70px] rounded-full border border-white/[0.12] flex items-center justify-center">
              <HarmonixLogo className="w-12 h-12 rounded-full" />
            </div>
          </div>
          <div>
            <h2 className="text-xl font-bold text-white tracking-[-0.02em]">Profile &amp; Friends</h2>
            <p className="text-xs text-muted mt-1.5 leading-relaxed">
              Sign in to customize your unique username, upload a static or animated GIF avatar, and see what friends are listening to live.
            </p>
          </div>
          <Button
            className="apple-tactile w-full h-11 rounded-[16px] font-semibold"
            style={{ background: activeAccent.hex, color: '#FFFFFF' }}
            onClick={openAuthModal}
            variant="primary"
          >
            Sign In to Harmonix
          </Button>
        </Surface>
      </div>
    );
  }

  const avatarSrc = profile?.avatarUrl || currentUser?.photoUrl || '';

  return (
    <div className="flex-1 overflow-y-auto px-7 lg:px-9 py-6 pb-28 select-none scrollbar-none">
      <header className="mb-6 flex flex-wrap items-center justify-between gap-4 border-b border-white/[0.06] pb-4">
        <div>
          <h1 className="text-2xl lg:text-3xl font-bold text-white tracking-[-0.025em]">
            Profile &amp; Friends
          </h1>
          <p className="text-xs text-white/55 mt-0.5">
            Unique handle, static/GIF avatar, listening stats, and live friend activity
          </p>
        </div>

        <div className="flex items-center gap-2.5">
          <button
            type="button"
            onClick={onNavigateSettings}
            className="apple-tactile flex items-center gap-2 px-3.5 py-2 rounded-full apple-concentric-card text-xs font-medium text-white/80 hover:text-white cursor-pointer"
          >
            <HarmonixLogo className="w-4 h-4 rounded-full" />
            <span>Logo: {activeLogo.name}</span>
          </button>

          <button
            type="button"
            onClick={loadAll}
            disabled={loading}
            className="apple-tactile flex items-center gap-1.5 px-3.5 py-2 rounded-full bg-white/[0.07] hover:bg-white/[0.12] border border-white/[0.10] text-xs font-medium text-white cursor-pointer"
          >
            <RefreshCw size={13} className={loading ? 'animate-spin' : ''} />
            <span>Refresh</span>
          </button>
        </div>
      </header>

      <div className="max-w-5xl space-y-6">
        {error && (
          <div className="p-3.5 rounded-[16px] bg-red-500/12 border border-red-400/25 text-xs text-red-300 font-medium">
            {error}
          </div>
        )}
        {feedback && (
          <div className="p-3.5 rounded-[16px] bg-emerald-500/12 border border-emerald-400/25 text-xs text-emerald-300 font-medium flex items-center gap-2">
            <CheckCircle2 size={15} />
            <span>{feedback}</span>
          </div>
        )}

        {/* Concentric Profile Identity Card */}
        <Surface className="apple-concentric-card rounded-[26px] p-6 space-y-6">
          <div className="flex flex-col sm:flex-row sm:items-center gap-5">
            {/* Concentric Circular Avatar Ring + GIF/Static Upload */}
            <div className="relative w-24 h-24 rounded-full border border-white/[0.12] bg-white/[0.03] flex items-center justify-center flex-shrink-0">
              <AvatarCircle
                src={avatarSrc}
                name={displayName || currentUser?.displayName || profile?.email}
                sizeClass="w-20 h-20 text-2xl"
                accentHex={activeAccent.hex}
              />
              <button
                type="button"
                onClick={() => avatarInputRef.current?.click()}
                disabled={uploadingAvatar}
                title="Upload PNG, JPG, WebP, or GIF"
                className="apple-tactile absolute -bottom-1 -right-1 w-8 h-8 rounded-full border border-white/20 flex items-center justify-center text-white shadow-lg cursor-pointer"
                style={{ background: activeAccent.hex }}
              >
                {uploadingAvatar ? <Spinner color="current" size="sm" /> : <Camera size={14} />}
              </button>
              <input
                ref={avatarInputRef}
                type="file"
                accept="image/png,image/jpeg,image/webp,image/gif"
                onChange={handleAvatarSelected}
                className="hidden"
              />
            </div>

            <div className="flex-1 min-w-0">
              <div className="flex flex-wrap items-center gap-2.5">
                <h2 className="text-xl font-bold text-white tracking-[-0.02em] truncate">
                  {profile?.displayName || currentUser?.displayName || 'Harmonix Listener'}
                </h2>
                {profile?.username && (
                  <span className="px-2.5 py-0.5 rounded-full bg-white/[0.08] border border-white/[0.10] text-xs font-mono text-white/80">
                    @{profile.username.replace(/^@/, '')}
                  </span>
                )}
              </div>
              <p className="text-xs text-white/50 mt-1">{profile?.email || currentUser?.email}</p>

              {/* Current Desktop Live Listening Pill */}
              <div className="mt-3 inline-flex items-center gap-2 px-3 py-1 rounded-full bg-white/[0.06] border border-white/[0.09] text-xs">
                <span
                  className={`w-2 h-2 rounded-full ${
                    isPlaying && currentTrack ? 'bg-emerald-400 animate-pulse' : 'bg-white/30'
                  }`}
                />
                <span className="text-white/80">
                  {isPlaying && currentTrack
                    ? `Listening to ${currentTrack.title}${currentTrack.artist ? ` · ${currentTrack.artist}` : ''}`
                    : 'Not listening right now'}
                </span>
              </div>
            </div>
          </div>

          {/* Stats Row */}
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
            {[
              { label: 'Total Plays', value: stats?.totalPlays || localPlays, icon: Headphones },
              { label: 'Liked Songs', value: counts.likedCount || StorageService.getLikedSongs().length, icon: Heart },
              { label: 'Playlists', value: counts.playlistsCount || StorageService.getPlaylists().length, icon: ListMusic },
              { label: 'Friends', value: friendsData.friends.length || counts.friendsCount, icon: Users },
            ].map((stat) => {
              const Icon = stat.icon;
              return (
                <div
                  key={stat.label}
                  className="rounded-[16px] bg-white/[0.04] border border-white/[0.07] p-3.5 flex items-center gap-3"
                >
                  <div className="w-9 h-9 rounded-full bg-white/[0.07] flex items-center justify-center">
                    <Icon size={16} style={{ color: activeAccent.hex }} />
                  </div>
                  <div>
                    <div className="text-base font-bold text-white tabular-nums">{stat.value}</div>
                    <div className="text-[11px] text-white/50">{stat.label}</div>
                  </div>
                </div>
              );
            })}
          </div>

          {/* Edit Display Name & Strict Username */}
          <form
            onSubmit={handleSaveProfile}
            className="grid grid-cols-1 md:grid-cols-2 gap-4 pt-4 border-t border-white/[0.08]"
          >
            <div>
              <label className="text-[11px] font-semibold text-white/65 block mb-1.5">Display Name</label>
              <input
                type="text"
                value={displayName}
                onChange={(e) => setDisplayName(e.target.value)}
                placeholder="Your name"
                className="w-full h-10 px-3.5 rounded-[12px] bg-white/[0.05] border border-white/[0.10] focus:border-white/30 text-xs text-white outline-none"
              />
            </div>

            <div>
              <div className="flex items-center justify-between mb-1.5">
                <label className="text-[11px] font-semibold text-white/65">
                  Username (a-z, 0-9, . and @ only)
                </label>
                {usernameStatus && (
                  <span
                    className={`text-[11px] font-medium ${
                      usernameStatus.available ? 'text-emerald-400' : 'text-red-400'
                    }`}
                  >
                    {usernameStatus.message}
                  </span>
                )}
              </div>
              <div className="flex items-center gap-2">
                <input
                  type="text"
                  value={username}
                  onChange={(e) => setUsername(SocialService.normalizeUsername(e.target.value))}
                  placeholder="your.username"
                  className="flex-1 h-10 px-3.5 rounded-[12px] bg-white/[0.05] border border-white/[0.10] focus:border-white/30 text-xs font-mono text-white outline-none"
                />
                <Button
                  type="submit"
                  isDisabled={savingProfile || !USERNAME_REGEX.test(username.trim().toLowerCase())}
                  isPending={savingProfile}
                  className="apple-tactile h-10 px-5 rounded-[12px] text-xs font-semibold"
                  style={{ background: activeAccent.hex, color: '#FFFFFF' }}
                  variant="primary"
                >
                  {savingProfile ? 'Saving...' : 'Save'}
                </Button>
              </div>
            </div>
          </form>
        </Surface>

        {/* Find & Add Friends + Incoming Requests + Live Friends Status */}
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
          {/* Find Friends */}
          <Surface className="apple-concentric-card rounded-[24px] p-5 space-y-4">
            <div className="flex items-center gap-2 font-semibold text-sm text-white">
              <UserPlus size={17} style={{ color: activeAccent.hex }} />
              <span>Find &amp; Add Friends</span>
            </div>

            <form onSubmit={handleFriendSearch} className="flex items-center gap-2">
              <div className="relative flex-1">
                <Search size={14} className="absolute left-3 top-1/2 -translate-y-1/2 text-white/40" />
                <input
                  type="text"
                  value={searchQuery}
                  onChange={(e) => setSearchQuery(e.target.value)}
                  placeholder="Search by @username or name..."
                  className="w-full h-10 pl-9 pr-3 rounded-[12px] bg-white/[0.05] border border-white/[0.10] text-xs text-white outline-none"
                />
              </div>
              <Button
                type="submit"
                isDisabled={searchingUsers || searchQuery.trim().length < 2}
                className="apple-tactile h-10 px-4 rounded-[12px] text-xs font-semibold"
                style={{ background: activeAccent.hex, color: '#FFFFFF' }}
                variant="primary"
              >
                {searchingUsers ? 'Searching...' : 'Search'}
              </Button>
            </form>

            {searchResults.length > 0 && (
              <div className="space-y-2 max-h-60 overflow-y-auto scrollbar-none">
                {searchResults.map((user) => (
                  <div
                    key={user.uid}
                    className="p-3 rounded-[14px] bg-white/[0.04] border border-white/[0.07] flex items-center justify-between gap-3"
                  >
                    <div className="flex items-center gap-3 min-w-0">
                      <AvatarCircle
                        src={user.avatarUrl}
                        name={user.displayName}
                        sizeClass="w-9 h-9 text-xs"
                        accentHex={activeAccent.hex}
                      />
                      <div className="min-w-0">
                        <div className="text-xs font-semibold text-white truncate">{user.displayName}</div>
                        <div className="text-[11px] font-mono text-white/50 truncate">
                          @{String(user.username || '').replace(/^@/, '')}
                        </div>
                      </div>
                    </div>
                    <button
                      type="button"
                      onClick={() => handleAddFriend(user)}
                      className="apple-tactile px-3 py-1.5 rounded-[10px] text-[11px] font-semibold text-white cursor-pointer"
                      style={{ background: activeAccent.hex }}
                    >
                      Add Friend
                    </button>
                  </div>
                ))}
              </div>
            )}

            {friendsData.incomingRequests.length > 0 && (
              <div className="pt-3 border-t border-white/[0.08] space-y-2.5">
                <div className="text-xs font-semibold text-white/80">
                  Incoming Requests ({friendsData.incomingRequests.length})
                </div>
                {friendsData.incomingRequests.map((req) => (
                  <div
                    key={req.requestId}
                    className="p-3 rounded-[14px] bg-white/[0.04] border border-white/[0.08] flex items-center justify-between gap-3"
                  >
                    <div className="flex items-center gap-2.5 min-w-0">
                      <AvatarCircle
                        src={req.from?.avatarUrl}
                        name={req.from?.displayName}
                        sizeClass="w-8 h-8 text-xs"
                        accentHex={activeAccent.hex}
                      />
                      <div className="min-w-0">
                        <div className="text-xs font-semibold text-white truncate">
                          {req.from?.displayName}
                        </div>
                        <div className="text-[11px] font-mono text-white/50 truncate">
                          @{String(req.from?.username || '').replace(/^@/, '')}
                        </div>
                      </div>
                    </div>
                    <div className="flex items-center gap-1.5">
                      <button
                        type="button"
                        onClick={() => handleRespondRequest(req.requestId, 'accept')}
                        className="apple-tactile p-1.5 rounded-full bg-emerald-500/20 text-emerald-300 hover:bg-emerald-500/30 cursor-pointer"
                        title="Accept"
                      >
                        <Check size={14} />
                      </button>
                      <button
                        type="button"
                        onClick={() => handleRespondRequest(req.requestId, 'reject')}
                        className="apple-tactile p-1.5 rounded-full bg-white/[0.07] text-white/60 hover:text-white cursor-pointer"
                        title="Decline"
                      >
                        <X size={14} />
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </Surface>

          {/* Friends Activity & Live Status */}
          <Surface className="apple-concentric-card rounded-[24px] p-5 space-y-4">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2 font-semibold text-sm text-white">
                <UserCheck size={17} style={{ color: activeAccent.hex }} />
                <span>Friends Activity ({friendsData.friends.length})</span>
              </div>
            </div>

            {friendsData.friends.length === 0 ? (
              <div className="py-8 text-center text-xs text-white/50">
                No friends added yet. Search by username on the left to connect and see what your friends are listening to live.
              </div>
            ) : (
              <div className="space-y-2.5 max-h-80 overflow-y-auto scrollbar-none">
                {friendsData.friends.map((friend) => {
                  const live = friend.listeningStatus;
                  const isListeningNow = Boolean(live?.isListening && live?.title);
                  return (
                    <div
                      key={friend.uid}
                      className="p-3 rounded-[16px] bg-white/[0.04] border border-white/[0.07] flex items-center justify-between gap-3"
                    >
                      <div className="flex items-center gap-3 min-w-0">
                        <div className="relative">
                          <AvatarCircle
                            src={friend.avatarUrl}
                            name={friend.displayName}
                            sizeClass="w-10 h-10 text-xs"
                            accentHex={activeAccent.hex}
                          />
                          <span
                            className={`absolute bottom-0 right-0 w-3 h-3 rounded-full border-2 border-[#181820] ${
                              isListeningNow ? 'bg-emerald-400' : 'bg-white/30'
                            }`}
                          />
                        </div>
                        <div className="min-w-0">
                          <div className="flex items-center gap-2">
                            <span className="text-xs font-semibold text-white truncate">
                              {friend.displayName}
                            </span>
                            {friend.username && (
                              <span className="text-[11px] font-mono text-white/45 truncate">
                                @{friend.username.replace(/^@/, '')}
                              </span>
                            )}
                          </div>
                          <div
                            className={`text-[11px] truncate mt-0.5 ${
                              isListeningNow ? 'text-emerald-300 font-medium' : 'text-white/45'
                            }`}
                          >
                            {isListeningNow
                              ? `Listening to ${live.title}${live.artist ? ` · ${live.artist}` : ''}`
                              : 'Not listening'}
                          </div>
                        </div>
                      </div>

                      <div className="flex items-center gap-1.5 flex-shrink-0">
                        {isListeningNow && live.trackId && (
                          <button
                            type="button"
                            onClick={() =>
                              playTrack({
                                id: live.trackId,
                                title: live.title,
                                artist: live.artist || 'Unknown Artist',
                                album: live.album || '',
                                imageUrl: live.artworkUrl || null,
                                source: 'youtube',
                              })
                            }
                            className="apple-tactile p-2 rounded-full bg-white/[0.08] hover:bg-white/[0.15] text-white cursor-pointer"
                            title="Play track"
                          >
                            <Play size={13} />
                          </button>
                        )}
                        <button
                          type="button"
                          onClick={() => handleRemoveFriend(friend.uid)}
                          className="apple-tactile p-2 rounded-full bg-white/[0.05] hover:bg-red-500/20 text-white/50 hover:text-red-300 cursor-pointer"
                          title="Remove friend"
                        >
                          <UserMinus size={13} />
                        </button>
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </Surface>
        </div>
      </div>
    </div>
  );
}
