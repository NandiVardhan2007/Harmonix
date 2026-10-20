import React, { useState, useEffect } from 'react';
import {
  X,
  User,
  Mail,
  RefreshCw,
  LogOut,
  Trash2,
  Cloud,
  CheckCircle2,
  AlertCircle,
  Database,
  Music,
  Heart,
  ListMusic,
  Server,
  Laptop,
  Smartphone,
  Monitor,
  Shield,
  Clock,
  Globe,
  Radio,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { useTheme } from '../context/ThemeContext';
import { StorageService } from '../services/storage';

export default function AccountModal({ onClose }) {
  const {
    currentUser,
    signOut,
    deleteAccount,
    updateDisplayName,
    syncStatus,
    lastSyncTime,
    lastSyncError,
    syncNow,
    activeSessions,
    loadingSessions,
    loadActiveSessions,
    revokeSession,
    revokeAllOtherSessions,
    currentSessionId,
  } = useAuth();
  const { activeAccent, settings, updateSettings } = useTheme();

  const [activeTab, setActiveTab] = useState('account'); // 'account' | 'sessions'
  const [name, setName] = useState(currentUser?.displayName || '');
  const [isUpdatingName, setIsUpdatingName] = useState(false);
  const [nameUpdated, setNameUpdated] = useState(false);

  const [syncUrl, setSyncUrl] = useState(settings.syncBaseUrl || 'https://harmonix-backend-uvh9.onrender.com');
  const [isSyncing, setIsSyncing] = useState(false);
  const [confirmDelete, setConfirmDelete] = useState(false);
  const [isDeleting, setIsDeleting] = useState(false);
  const [revokingId, setRevokingId] = useState(null);
  const [revokingAll, setRevokingAll] = useState(false);

  const [likedCount, setLikedCount] = useState(() => StorageService.getLikedSongs().length);
  const [playlistCount, setPlaylistCount] = useState(() => StorageService.getPlaylists().length);
  const [historyCount, setHistoryCount] = useState(() => StorageService.getHistory().length);

  useEffect(() => {
    const handleStorageChange = () => {
      setLikedCount(StorageService.getLikedSongs().length);
      setPlaylistCount(StorageService.getPlaylists().length);
      setHistoryCount(StorageService.getHistory().length);
    };
    window.addEventListener('harmonix:storage-change', handleStorageChange);
    return () => window.removeEventListener('harmonix:storage-change', handleStorageChange);
  }, []);

  useEffect(() => {
    loadActiveSessions();
  }, [loadActiveSessions]);

  const handleUpdateName = async (e) => {
    e.preventDefault();
    if (!name.trim()) return;
    setIsUpdatingName(true);
    const res = await updateDisplayName(name.trim());
    setIsUpdatingName(false);
    if (res.success) {
      updateSettings({ userName: name.trim() });
      setNameUpdated(true);
      setTimeout(() => setNameUpdated(false), 2000);
    }
  };

  const handleSyncNow = async () => {
    setIsSyncing(true);
    await syncNow();
    setIsSyncing(false);
  };

  const handleSaveSyncUrl = () => {
    updateSettings({ syncBaseUrl: syncUrl.trim() });
  };

  const handleRevokeSingle = async (sid) => {
    setRevokingId(sid);
    await revokeSession(sid);
    setRevokingId(null);
  };

  const handleRevokeAllOther = async () => {
    setRevokingAll(true);
    await revokeAllOtherSessions();
    setRevokingAll(false);
  };

  const handleDeleteAccount = async () => {
    setIsDeleting(true);
    const res = await deleteAccount();
    setIsDeleting(false);
    if (res.success) {
      onClose();
    } else {
      alert(`Account deletion failed: ${res.error}`);
    }
  };

  const formatSyncTime = (timestamp) => {
    if (!timestamp) return 'Never synced';
    const diff = Math.floor((Date.now() - timestamp) / 1000);
    if (diff < 60) return 'Just now';
    if (diff < 3600) return `${Math.floor(diff / 60)} minutes ago`;
    return new Date(timestamp).toLocaleTimeString();
  };

  const formatSessionTime = (timestamp) => {
    if (!timestamp) return 'Active';
    const diff = Math.floor((Date.now() - timestamp) / 1000);
    if (diff < 60) return 'Active now';
    if (diff < 3600) return `Active ${Math.floor(diff / 60)}m ago`;
    if (diff < 86400) return `Active ${Math.floor(diff / 3600)}h ago`;
    return new Date(timestamp).toLocaleDateString();
  };

  return (
    <div className="fixed inset-0 z-50 bg-black/85 backdrop-blur-md flex items-center justify-center p-4 select-none animate-in fade-in duration-150">
      <div className="bg-[#141418] border border-[#282834] rounded-3xl w-full max-w-xl overflow-hidden shadow-2xl flex flex-col relative max-h-[90vh]">
        {/* Header */}
        <div className="px-6 py-4 border-b border-[#242430] flex items-center justify-between">
          <div className="flex items-center gap-2">
            <User size={18} style={{ color: activeAccent.hex }} />
            <h2 className="font-bold text-sm text-white">Harmonix Account & Security</h2>
          </div>
          <button
            onClick={onClose}
            className="p-1.5 rounded-full text-gray-400 hover:text-white hover:bg-[#22222E] transition-colors cursor-pointer"
          >
            <X size={16} />
          </button>
        </div>

        {/* Tab Navigation */}
        <div className="flex border-b border-[#22222C] px-6 bg-[#101014]">
          <button
            type="button"
            onClick={() => setActiveTab('account')}
            className={`py-3 px-4 text-xs font-bold transition-all border-b-2 cursor-pointer ${
              activeTab === 'account'
                ? 'border-white text-white'
                : 'border-transparent text-gray-400 hover:text-gray-200'
            }`}
          >
            Account & Cloud Sync
          </button>
          <button
            type="button"
            onClick={() => {
              setActiveTab('sessions');
              loadActiveSessions();
            }}
            className={`py-3 px-4 text-xs font-bold transition-all border-b-2 cursor-pointer flex items-center gap-2 ${
              activeTab === 'sessions'
                ? 'border-white text-white'
                : 'border-transparent text-gray-400 hover:text-gray-200'
            }`}
          >
            <span>Active Sessions</span>
            <span
              className="text-[10px] px-1.5 py-0.2 rounded-full font-mono text-white"
              style={{ background: activeAccent.hex }}
            >
              {activeSessions.length || 1}
            </span>
          </button>
        </div>

        {/* Modal Body */}
        <div className="p-6 overflow-y-auto space-y-6">
          {activeTab === 'account' ? (
            <>
              {/* User Profile Card */}
              <div className="bg-[#1A1A22] border border-[#282836] rounded-2xl p-5 flex items-center gap-4">
                <div
                  className="w-14 h-14 rounded-2xl flex items-center justify-center font-black text-xl text-white shadow-lg flex-shrink-0"
                  style={{ background: activeAccent.hex }}
                >
                  {(currentUser?.displayName || currentUser?.email || 'H')[0].toUpperCase()}
                </div>
                <div className="truncate flex-1">
                  <div className="font-extrabold text-base text-white truncate">
                    {currentUser?.displayName || 'Harmonix User'}
                  </div>
                  <div className="text-xs text-gray-400 truncate mt-0.5">{currentUser?.email}</div>
                  <div className="text-[10px] text-gray-500 font-mono mt-1">UID: {currentUser?.uid}</div>
                </div>
              </div>

              {/* Cloud Sync Status */}
              <div className="bg-[#1A1A22] border border-[#282836] rounded-2xl p-5 space-y-4">
                <div className="flex items-center justify-between border-b border-[#242430] pb-3">
                  <div className="flex items-center gap-2 font-bold text-xs text-white">
                    <Cloud size={16} style={{ color: activeAccent.hex }} />
                    <span>Real-Time Cloud Sync</span>
                  </div>

                  <div className="text-xs font-semibold">
                    {syncStatus === 'SYNCING' ? (
                      <span className="flex items-center gap-1 text-amber-400">
                        <RefreshCw size={13} className="animate-spin" />
                        <span>Syncing...</span>
                      </span>
                    ) : lastSyncError ? (
                      <span className="flex items-center gap-1 text-red-400" title={lastSyncError}>
                        <AlertCircle size={13} />
                        <span>Sync Error</span>
                      </span>
                    ) : (
                      <span className="flex items-center gap-1 text-emerald-400">
                        <CheckCircle2 size={13} />
                        <span>Connected & Synced</span>
                      </span>
                    )}
                  </div>
                </div>

                <div className="text-xs text-gray-400">
                  Your liked tracks, custom playlists, and play history automatically sync with the
                  Harmonix Cloud across all your devices.
                </div>

                {/* Sync metrics */}
                <div className="grid grid-cols-3 gap-2 py-1">
                  <div className="bg-[#141418] border border-[#242430] p-2.5 rounded-xl text-center">
                    <div className="font-bold text-sm text-white">{likedCount}</div>
                    <div className="text-[10px] text-gray-500 font-medium">Liked Songs</div>
                  </div>
                  <div className="bg-[#141418] border border-[#242430] p-2.5 rounded-xl text-center">
                    <div className="font-bold text-sm text-white">{playlistCount}</div>
                    <div className="text-[10px] text-gray-500 font-medium">Playlists</div>
                  </div>
                  <div className="bg-[#141418] border border-[#242430] p-2.5 rounded-xl text-center">
                    <div className="font-bold text-sm text-white">{historyCount}</div>
                    <div className="text-[10px] text-gray-500 font-medium">History</div>
                  </div>
                </div>

                <div className="flex items-center justify-between pt-2 border-t border-[#242430]">
                  <span className="text-[11px] text-gray-500 font-mono">
                    Last synced: {formatSyncTime(lastSyncTime)}
                  </span>

                  <button
                    type="button"
                    onClick={handleSyncNow}
                    disabled={isSyncing}
                    className="flex items-center gap-1.5 px-4 py-1.5 rounded-lg text-xs font-bold text-white shadow-md transition-all hover:scale-105 active:scale-95 disabled:opacity-50 cursor-pointer"
                    style={{ background: activeAccent.hex }}
                  >
                    <RefreshCw size={12} className={isSyncing ? 'animate-spin' : ''} />
                    <span>Sync Now</span>
                  </button>
                </div>
              </div>

              {/* Edit Display Name */}
              <form onSubmit={handleUpdateName} className="space-y-2">
                <label className="text-xs font-semibold text-gray-300 block">Display Name</label>
                <div className="flex items-center gap-2">
                  <input
                    type="text"
                    value={name}
                    onChange={(e) => setName(e.target.value)}
                    placeholder="Your display name..."
                    className="flex-1 bg-[#1A1A22] border border-[#2E2E3C] rounded-xl px-3 py-2 text-xs text-white outline-none focus:border-red-500"
                  />
                  <button
                    type="submit"
                    disabled={isUpdatingName || !name.trim()}
                    className="px-4 py-2 bg-[#22222E] hover:bg-[#2C2C3A] text-white text-xs font-semibold rounded-xl transition-all cursor-pointer"
                  >
                    {isUpdatingName ? 'Saving...' : nameUpdated ? 'Saved' : 'Update'}
                  </button>
                </div>
              </form>

              {/* Backend Sync Server URL */}
              <div className="space-y-2">
                <div className="flex items-center justify-between">
                  <label className="text-xs font-semibold text-gray-300">Sync Server URL</label>
                  <span className="text-[10px] text-gray-500">Default: https://harmonix-backend-uvh9.onrender.com</span>
                </div>
                <div className="flex items-center gap-2">
                  <input
                    type="text"
                    value={syncUrl}
                    onChange={(e) => setSyncUrl(e.target.value)}
                    placeholder="https://harmonix-backend-uvh9.onrender.com"
                    className="flex-1 bg-[#1A1A22] border border-[#2E2E3C] rounded-xl px-3 py-2 text-xs text-white outline-none font-mono focus:border-red-500"
                  />
                  <button
                    type="button"
                    onClick={handleSaveSyncUrl}
                    className="px-4 py-2 bg-[#22222E] hover:bg-[#2C2C3A] text-white text-xs font-semibold rounded-xl transition-all cursor-pointer"
                  >
                    Save
                  </button>
                </div>
              </div>

              {/* Actions & Sign Out */}
              <div className="pt-4 border-t border-[#242430] flex flex-col gap-3">
                <button
                  type="button"
                  onClick={signOut}
                  className="w-full py-2.5 bg-[#1F1F28] hover:bg-[#282834] text-white rounded-xl text-xs font-semibold flex items-center justify-center gap-2 transition-all cursor-pointer"
                >
                  <LogOut size={14} />
                  <span>Sign Out of Harmonix</span>
                </button>
              </div>
            </>
          ) : (
            /* Active Sessions Tracking Tab */
            <div className="space-y-4">
              <div className="flex items-center justify-between">
                <div>
                  <h3 className="font-extrabold text-sm text-white">Active Device Sessions</h3>
                  <p className="text-[11px] text-gray-400 mt-0.5">
                    Devices currently signed into your Harmonix account.
                  </p>
                </div>

                <button
                  type="button"
                  onClick={loadActiveSessions}
                  disabled={loadingSessions}
                  className="flex items-center gap-1.5 px-3 py-1.5 bg-[#1C1C24] hover:bg-[#242430] border border-[#2E2E3C] text-xs font-semibold text-gray-300 hover:text-white rounded-xl transition-all cursor-pointer"
                >
                  <RefreshCw size={12} className={loadingSessions ? 'animate-spin' : ''} />
                  <span>Refresh</span>
                </button>
              </div>

              {/* Revoke All Other Sessions Button */}
              {activeSessions.length > 1 && (
                <div className="p-3 bg-red-500/10 border border-red-500/20 rounded-2xl flex items-center justify-between">
                  <div className="text-xs text-red-300 font-semibold">
                    Multiple devices connected
                  </div>
                  <button
                    type="button"
                    onClick={handleRevokeAllOther}
                    disabled={revokingAll}
                    className="px-3 py-1.5 bg-red-600 hover:bg-red-700 text-white rounded-xl text-xs font-bold transition-all cursor-pointer"
                  >
                    {revokingAll ? 'Signing out...' : 'Sign Out All Other Devices'}
                  </button>
                </div>
              )}

              {/* List of Sessions */}
              <div className="space-y-2.5">
                {activeSessions.map((sess, idx) => {
                  const isCurrent = sess.isCurrent || sess.sessionId === currentSessionId;
                  const isPhone = sess.platform === 'android' || sess.platform === 'ios';

                  return (
                    <div
                      key={sess.sessionId || idx}
                      className={`p-4 rounded-2xl border transition-all flex items-center justify-between ${
                        isCurrent
                          ? 'bg-[#181824] border-emerald-500/40 shadow-sm'
                          : 'bg-[#16161F] border-[#262634] hover:border-[#38384C]'
                      }`}
                    >
                      <div className="flex items-center gap-3.5 min-w-0">
                        <div
                          className={`w-11 h-11 rounded-xl flex items-center justify-center flex-shrink-0 ${
                            isCurrent ? 'bg-emerald-500/20 text-emerald-400' : 'bg-[#22222E] text-gray-300'
                          }`}
                        >
                          {isPhone ? <Smartphone size={20} /> : <Monitor size={20} />}
                        </div>

                        <div className="truncate">
                          <div className="flex items-center gap-2">
                            <span className="font-bold text-xs text-white truncate">
                              {sess.deviceName || (isPhone ? 'Harmonix Mobile' : 'Harmonix Desktop')}
                            </span>
                            {isCurrent && (
                              <span className="text-[10px] px-2 py-0.5 rounded-full font-bold bg-emerald-500/20 text-emerald-400 border border-emerald-500/30">
                                This Device
                              </span>
                            )}
                          </div>
                          <div className="text-[11px] text-gray-400 mt-0.5 flex items-center gap-2">
                            <span>{sess.platform?.toUpperCase() || 'WINDOWS'}</span>
                            <span>•</span>
                            <span className="font-mono">{sess.ip || '127.0.0.1'}</span>
                            <span>•</span>
                            <span>{formatSessionTime(sess.lastActive)}</span>
                          </div>
                        </div>
                      </div>

                      {!isCurrent && (
                        <button
                          type="button"
                          onClick={() => handleRevokeSingle(sess.sessionId)}
                          disabled={revokingId === sess.sessionId}
                          className="px-3 py-1.5 rounded-xl bg-[#261818] hover:bg-red-900/60 text-red-400 hover:text-white border border-red-500/30 text-xs font-bold transition-all cursor-pointer flex-shrink-0 ml-3"
                        >
                          {revokingId === sess.sessionId ? 'Revoking...' : 'Sign Out'}
                        </button>
                      )}
                    </div>
                  );
                })}

                {activeSessions.length === 0 && !loadingSessions && (
                  <div className="p-8 text-center text-xs text-gray-500">
                    No active sessions found.
                  </div>
                )}
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
