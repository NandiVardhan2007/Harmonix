import React, { useState } from 'react';
import {
  Palette,
  Volume2,
  Sparkles,
  Folder,
  Shield,
  Info,
  Check,
  User,
  HeartHandshake,
  Database,
  Download,
  Upload,
  Cloud,
  RefreshCw,
  CheckCircle2,
  AlertCircle,
  LogOut,
  ExternalLink,
  DownloadCloud,
  ArrowUpCircle,
  Loader2,
} from 'lucide-react';
import { useTheme, ACCENT_PALETTES } from '../context/ThemeContext';
import { useAuth } from '../context/AuthContext';
import { StorageService } from '../services/storage';

export default function SettingsScreen() {
  const { settings, updateSettings, activeAccent, setAccentIndex } = useTheme();
  const {
    currentUser,
    isAuthenticated,
    openAuthModal,
    openAccountModal,
    signOut,
    syncStatus,
    lastSyncTime,
    lastSyncError,
    syncNow,
  } = useAuth();

  const [userName, setUserName] = useState(settings.userName || '');
  const [syncBaseUrl, setSyncBaseUrl] = useState(settings.syncBaseUrl || 'https://harmonix-backend-uvh9.onrender.com');
  const [groqKey, setGroqKey] = useState(settings.groqKey || '');
  const [openRouterKey, setOpenRouterKey] = useState(settings.openRouterKey || '');
  const [nimKey, setNimKey] = useState(settings.nimKey || '');
  const [savedFeedback, setSavedFeedback] = useState(false);
  const [isSyncing, setIsSyncing] = useState(false);

  // Auto-Update State
  const [updateChecking, setUpdateChecking] = useState(false);
  const [updateInfo, setUpdateInfo] = useState(null);
  const [updateDownloading, setUpdateDownloading] = useState(false);
  const [downloadProgress, setDownloadProgress] = useState(0);
  const [downloadedPath, setDownloadedPath] = useState(null);
  const [updateError, setUpdateError] = useState(null);

  const handleCheckForUpdates = async () => {
    if (!window.harmonixDesktop?.checkForUpdates) return;
    setUpdateChecking(true);
    setUpdateError(null);
    try {
      const res = await window.harmonixDesktop.checkForUpdates();
      setUpdateInfo(res);
    } catch (err) {
      setUpdateError(err.message || 'Failed to check for updates');
    } finally {
      setUpdateChecking(false);
    }
  };

  const handleDownloadAndInstall = async () => {
    if (!updateInfo?.downloadUrl || !window.harmonixDesktop?.downloadUpdate) return;
    setUpdateDownloading(true);
    setUpdateError(null);

    const unsubscribe = window.harmonixDesktop.onUpdateProgress?.((data) => {
      setDownloadProgress(data.percent || 0);
    });

    try {
      const res = await window.harmonixDesktop.downloadUpdate(updateInfo.downloadUrl);
      if (res.success && res.filePath) {
        setDownloadedPath(res.filePath);
        await window.harmonixDesktop.installUpdate(res.filePath);
      }
    } catch (err) {
      setUpdateError(err.message || 'Failed to download update installer');
      setUpdateDownloading(false);
    } finally {
      if (unsubscribe) unsubscribe();
    }
  };

  const handleOpenReleasePage = () => {
    if (updateInfo?.htmlUrl && window.harmonixDesktop?.openReleasePage) {
      window.harmonixDesktop.openReleasePage(updateInfo.htmlUrl);
    } else {
      window.open('https://github.com/NandiVardhan2007/Harmonix-Releases/releases', '_blank');
    }
  };

  const handleSave = (e) => {
    e.preventDefault();
    updateSettings({
      userName: userName.trim(),
      syncBaseUrl: syncBaseUrl.trim(),
      groqKey: groqKey.trim(),
      openRouterKey: openRouterKey.trim(),
      nimKey: nimKey.trim(),
    });
    setSavedFeedback(true);
    setTimeout(() => setSavedFeedback(false), 2000);
  };

  const handleManualSync = async () => {
    setIsSyncing(true);
    await syncNow();
    setIsSyncing(false);
  };

  const handleSelectDownloadDir = async () => {
    if (window.harmonixDesktop?.chooseFolder) {
      const chosen = await window.harmonixDesktop.chooseFolder();
      if (chosen) {
        updateSettings({ customDownloadPath: chosen });
      }
    }
  };

  const handleExportBackup = () => {
    const jsonStr = StorageService.exportBackup();
    const blob = new Blob([jsonStr], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `Harmonix-Backup-${new Date().toISOString().slice(0, 10)}.json`;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    URL.revokeObjectURL(url);
  };

  const handleImportBackup = (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = (evt) => {
      const res = StorageService.importBackup(evt.target.result);
      if (res.success) {
        alert('Harmonix library and settings restored successfully! Reloading...');
        window.location.reload();
      } else {
        alert(`Failed to restore backup: ${res.error}`);
      }
    };
    reader.readAsText(file);
  };

  const formatSyncTime = (timestamp) => {
    if (!timestamp) return 'Never synced';
    const diff = Math.floor((Date.now() - timestamp) / 1000);
    if (diff < 60) return 'Just now';
    if (diff < 3600) return `${Math.floor(diff / 60)}m ago`;
    return new Date(timestamp).toLocaleTimeString();
  };

  return (
    <div className="flex-1 overflow-y-auto px-8 py-7 pb-36 space-y-7 select-none max-w-4xl">
      <div>
        <h1 className="text-3xl font-extrabold text-white tracking-tight">
          Harmonix Settings
        </h1>
        <p className="text-xs text-gray-400 mt-1">
          Customize audio fidelity, user profile, cloud sync, theme accents, and AI intelligence.
        </p>
      </div>

      <form onSubmit={handleSave} className="space-y-8">
        {/* Account & Cloud Sync Card */}
        <div className="bg-[#181820] border border-[#282836] rounded-2xl p-6 space-y-4 shadow-sm">
          <div className="flex items-center justify-between border-b border-[#242430] pb-3">
            <div className="flex items-center gap-2.5 font-bold text-sm text-white">
              <Cloud size={18} style={{ color: activeAccent.hex }} />
              <span>Account & Cloud Sync</span>
            </div>

            {isAuthenticated ? (
              <span className="flex items-center gap-1.5 text-xs text-emerald-400 font-semibold">
                <CheckCircle2 size={14} />
                <span>Signed In ({currentUser?.email})</span>
              </span>
            ) : (
              <span className="text-xs text-gray-400 font-semibold">
                Offline Mode (Guest)
              </span>
            )}
          </div>

          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 bg-[#141418] border border-[#242430] p-4 rounded-xl">
            <div className="space-y-1">
              <div className="text-xs font-bold text-white">
                {isAuthenticated ? currentUser?.displayName || 'Harmonix User' : 'Local Music Session'}
              </div>
              <p className="text-[11px] text-gray-400">
                {isAuthenticated
                  ? `Last synced: ${formatSyncTime(lastSyncTime)}`
                  : 'Sign in to automatically sync your playlists, favorites, and history with Harmonix Mobile.'}
              </p>
              {lastSyncError && (
                <div className="text-[11px] text-red-400 flex items-center gap-1 mt-1">
                  <AlertCircle size={12} />
                  <span>{lastSyncError}</span>
                </div>
              )}
            </div>

            <div className="flex items-center gap-2">
              {isAuthenticated ? (
                <>
                  <button
                    type="button"
                    onClick={handleManualSync}
                    disabled={isSyncing}
                    className="flex items-center gap-1.5 px-4 py-2 rounded-xl text-xs font-bold text-white shadow-md transition-all hover:scale-105 active:scale-95 disabled:opacity-50 cursor-pointer"
                    style={{ background: activeAccent.hex }}
                  >
                    <RefreshCw size={13} className={isSyncing ? 'animate-spin' : ''} />
                    <span>{isSyncing ? 'Syncing...' : 'Sync Now'}</span>
                  </button>
                  <button
                    type="button"
                    onClick={openAccountModal}
                    className="px-4 py-2 bg-[#22222E] hover:bg-[#2C2C3A] text-white rounded-xl text-xs font-semibold cursor-pointer"
                  >
                    Manage
                  </button>
                </>
              ) : (
                <button
                  type="button"
                  onClick={openAuthModal}
                  className="px-5 py-2 rounded-xl text-xs font-bold text-white shadow-lg transition-all hover:scale-105 active:scale-95 cursor-pointer"
                  style={{ background: activeAccent.hex }}
                >
                  Connect Account
                </button>
              )}
            </div>
          </div>

          {/* Sync Server Base URL */}
          <div className="text-xs space-y-1.5">
            <label className="text-gray-300 font-semibold block">Harmonix Backend Sync URL</label>
            <input
              type="text"
              value={syncBaseUrl}
              onChange={(e) => setSyncBaseUrl(e.target.value)}
              placeholder="https://harmonix-backend-uvh9.onrender.com"
              className="w-full bg-[#141418] border border-[#2E2E3C] rounded-lg px-3 py-2 text-white outline-none font-mono focus:border-red-500"
            />
            <p className="text-[11px] text-gray-500">
              URL of the Harmonix sync service. Defaults to the official cloud backend at https://harmonix-backend-uvh9.onrender.com.
            </p>
          </div>
        </div>

        {/* Profile Card */}
        <div className="bg-[#181820] border border-[#282836] rounded-2xl p-6 space-y-4 shadow-sm">
          <div className="flex items-center gap-2.5 font-bold text-sm text-white border-b border-[#242430] pb-3">
            <User size={18} style={{ color: activeAccent.hex }} />
            <span>Profile Information</span>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 text-xs">
            <div>
              <label className="text-gray-400 font-semibold block mb-1.5">Your Name</label>
              <input
                type="text"
                value={userName}
                onChange={(e) => setUserName(e.target.value)}
                placeholder="Nandi"
                className="w-full bg-[#141418] border border-[#2E2E3C] rounded-lg px-3 py-2 text-white outline-none focus:border-red-500"
              />
            </div>
            <div>
              <label className="text-gray-400 font-semibold block mb-1.5">Country / Region</label>
              <input
                type="text"
                disabled
                value={settings.userCountry}
                className="w-full bg-[#141418]/60 border border-[#2E2E3C] rounded-lg px-3 py-2 text-gray-400 cursor-not-allowed"
              />
            </div>
          </div>
        </div>

        {/* Theme Accent Palettes */}
        <div className="bg-[#181820] border border-[#282836] rounded-2xl p-6 space-y-4 shadow-sm">
          <div className="flex items-center gap-2.5 font-bold text-sm text-white border-b border-[#242430] pb-3">
            <Palette size={18} style={{ color: activeAccent.hex }} />
            <span>Harmonix Accent Color</span>
          </div>

          <div className="grid grid-cols-2 sm:grid-cols-4 md:grid-cols-7 gap-3">
            {ACCENT_PALETTES.map((palette, index) => {
              const isSelected = settings.appAccentIndex === index;
              return (
                <button
                  type="button"
                  key={palette.name}
                  onClick={() => setAccentIndex(index)}
                  className={`p-3 rounded-xl border flex flex-col items-center gap-2 transition-all cursor-pointer ${
                    isSelected
                      ? 'bg-[#22222E] border-white/40 shadow-lg scale-105'
                      : 'bg-[#141418] border-[#2E2E3C] hover:bg-[#1E1E26]'
                  }`}
                >
                  <div
                    className="w-8 h-8 rounded-full shadow-md flex items-center justify-center text-white"
                    style={{ background: palette.hex }}
                  >
                    {isSelected && <Check size={16} />}
                  </div>
                  <span className="text-[11px] font-semibold text-gray-300 text-center leading-tight">
                    {palette.name}
                  </span>
                </button>
              );
            })}
          </div>

          <div className="flex items-center justify-between pt-2">
            <div>
              <div className="text-xs font-semibold text-white">Dynamic Artwork Theming</div>
              <div className="text-[11px] text-gray-400">
                Smooth ambient glow dynamically extracted from current album art
              </div>
            </div>
            <button
              type="button"
              onClick={() =>
                updateSettings({ dynamicArtworkTheme: !settings.dynamicArtworkTheme })
              }
              className={`w-11 h-6 rounded-full transition-colors relative p-0.5 cursor-pointer ${
                settings.dynamicArtworkTheme ? 'bg-emerald-500' : 'bg-gray-700'
              }`}
            >
              <div
                className={`w-5 h-5 rounded-full bg-white shadow-md transition-transform ${
                  settings.dynamicArtworkTheme ? 'translate-x-5' : 'translate-x-0'
                }`}
              />
            </button>
          </div>
        </div>

        {/* Audio Fidelity */}
        <div className="bg-[#181820] border border-[#282836] rounded-2xl p-6 space-y-4 shadow-sm">
          <div className="flex items-center gap-2.5 font-bold text-sm text-white border-b border-[#242430] pb-3">
            <Volume2 size={18} style={{ color: activeAccent.hex }} />
            <span>Audio & Streaming Fidelity</span>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-6 text-xs">
            <div>
              <label className="text-gray-300 font-semibold block mb-2">Streaming Bitrate</label>
              <div className="space-y-2">
                {[
                  { val: '320', label: '320 kbps (High Fidelity HD)' },
                  { val: '160', label: '160 kbps (Standard Quality)' },
                  { val: '96', label: '96 kbps (Data Saver)' },
                ].map((opt) => (
                  <label
                    key={opt.val}
                    className="flex items-center gap-2.5 cursor-pointer text-gray-300 hover:text-white"
                  >
                    <input
                      type="radio"
                      name="streamingQuality"
                      value={opt.val}
                      checked={settings.streamingQuality === opt.val}
                      onChange={(e) => updateSettings({ streamingQuality: e.target.value })}
                      className="accent-red-500"
                    />
                    <span>{opt.label}</span>
                  </label>
                ))}
              </div>
            </div>

            <div>
              <label className="text-gray-300 font-semibold block mb-2">Download Bitrate</label>
              <div className="space-y-2">
                {[
                  { val: '320', label: '320 kbps MP3 + Synced LRC' },
                  { val: '160', label: '160 kbps MP3 + Synced LRC' },
                ].map((opt) => (
                  <label
                    key={opt.val}
                    className="flex items-center gap-2.5 cursor-pointer text-gray-300 hover:text-white"
                  >
                    <input
                      type="radio"
                      name="downloadQuality"
                      value={opt.val}
                      checked={settings.downloadQuality === opt.val}
                      onChange={(e) => updateSettings({ downloadQuality: e.target.value })}
                      className="accent-red-500"
                    />
                    <span>{opt.label}</span>
                  </label>
                ))}
              </div>
            </div>
          </div>
        </div>

        {/* AI BYOK Intelligence */}
        <div className="bg-[#181820] border border-[#282836] rounded-2xl p-6 space-y-4 shadow-sm">
          <div className="flex items-center gap-2.5 font-bold text-sm text-white border-b border-[#242430] pb-3">
            <Sparkles size={18} style={{ color: activeAccent.hex }} />
            <span>AI Playlist & Sing-Along Intelligence (BYOK)</span>
          </div>

          <div className="space-y-4 text-xs">
            <div>
              <label className="text-gray-300 font-semibold block mb-1.5">AI Provider</label>
              <select
                value={settings.aiProvider}
                onChange={(e) => updateSettings({ aiProvider: e.target.value })}
                className="bg-[#141418] border border-[#2E2E3C] rounded-lg px-3 py-2 text-white outline-none w-full sm:w-64"
              >
                <option value="groq">Groq (Ultra-Fast LLaMA 3.3)</option>
                <option value="openrouter">OpenRouter AI</option>
                <option value="nvidia">NVIDIA NIM</option>
                <option value="custom">Custom OpenAI Endpoint</option>
              </select>
            </div>

            <div>
              <label className="text-gray-300 font-semibold block mb-1.5">Groq API Key</label>
              <input
                type="password"
                value={groqKey}
                onChange={(e) => setGroqKey(e.target.value)}
                placeholder="gsk_..."
                className="w-full bg-[#141418] border border-[#2E2E3C] rounded-lg px-3 py-2 text-white outline-none font-mono"
              />
              <p className="text-[11px] text-gray-500 mt-1">
                Built-in fallback key is pre-configured for instant testing if left blank.
              </p>
            </div>
          </div>
        </div>

        {/* Storage & Downloads Folder */}
        <div className="bg-[#181820] border border-[#282836] rounded-2xl p-6 space-y-4 shadow-sm">
          <div className="flex items-center gap-2.5 font-bold text-sm text-white border-b border-[#242430] pb-3">
            <Folder size={18} style={{ color: activeAccent.hex }} />
            <span>Downloads Directory</span>
          </div>

          <div className="flex items-center gap-3">
            <input
              type="text"
              readOnly
              value={settings.customDownloadPath || 'Default: Music/Harmonix'}
              className="flex-1 bg-[#141418] border border-[#2E2E3C] rounded-lg px-3 py-2 text-xs text-gray-400 font-mono"
            />
            <button
              type="button"
              onClick={handleSelectDownloadDir}
              className="px-4 py-2 bg-[#22222E] hover:bg-[#2C2C3A] text-white rounded-lg text-xs font-semibold cursor-pointer"
            >
              Browse Folder
            </button>
          </div>
        </div>

        {/* Library Backup & Restore */}
        <div className="bg-[#181820] border border-[#282836] rounded-2xl p-6 space-y-4 shadow-sm">
          <div className="flex items-center gap-2.5 font-bold text-sm text-white border-b border-[#242430] pb-3">
            <Database size={18} style={{ color: activeAccent.hex }} />
            <span>Harmonix Library Backup & Restore</span>
          </div>

          <p className="text-xs text-gray-400">
            Export all your liked tracks, custom playlists, listening history, and preferences to a portable JSON backup, or restore them onto another device.
          </p>

          <div className="flex flex-wrap items-center gap-4 pt-1">
            <button
              type="button"
              onClick={handleExportBackup}
              className="flex items-center gap-2 px-4 py-2.5 bg-[#22222E] hover:bg-[#2C2C3A] text-white rounded-xl text-xs font-semibold transition-all cursor-pointer"
            >
              <Download size={14} />
              <span>Export Library Backup (.json)</span>
            </button>

            <label className="flex items-center gap-2 px-4 py-2.5 bg-[#22222E] hover:bg-[#2C2C3A] text-white rounded-xl text-xs font-semibold transition-all cursor-pointer">
              <Upload size={14} />
              <span>Restore from Backup (.json)</span>
              <input
                type="file"
                accept=".json"
                onChange={handleImportBackup}
                className="hidden"
              />
            </label>
          </div>
        </div>

        {/* Software Updates & Releases */}
        <div className="bg-[#181820] border border-[#282836] rounded-2xl p-6 space-y-4 shadow-sm">
          <div className="flex items-center justify-between border-b border-[#242430] pb-3">
            <div className="flex items-center gap-2.5 font-bold text-sm text-white">
              <DownloadCloud size={18} style={{ color: activeAccent.hex }} />
              <span>Harmonix Updates & Releases</span>
            </div>
            <span className="text-xs font-mono text-gray-400 bg-[#121216] px-2.5 py-1 rounded-md border border-[#262634]">
              v{updateInfo?.currentVersion || '2.2.3'}
            </span>
          </div>

          <p className="text-xs text-gray-400">
            Check GitHub releases for the latest Harmonix Desktop features, audio engine optimizations, and security patches.
          </p>

          {/* Action Row */}
          <div className="flex flex-wrap items-center gap-3">
            <button
              type="button"
              onClick={handleCheckForUpdates}
              disabled={updateChecking || updateDownloading}
              className="flex items-center gap-2 px-4 py-2.5 bg-[#22222E] hover:bg-[#2C2C3A] text-white rounded-xl text-xs font-bold transition-all disabled:opacity-50 cursor-pointer shadow-sm hover:scale-105 active:scale-95"
            >
              {updateChecking ? (
                <>
                  <Loader2 size={14} className="animate-spin text-amber-400" />
                  <span>Checking GitHub Releases...</span>
                </>
              ) : (
                <>
                  <RefreshCw size={14} />
                  <span>Check for Updates</span>
                </>
              )}
            </button>

            <button
              type="button"
              onClick={handleOpenReleasePage}
              className="flex items-center gap-1.5 px-3 py-2 text-xs font-semibold text-gray-400 hover:text-white transition-colors cursor-pointer"
            >
              <ExternalLink size={13} />
              <span>View Releases on GitHub</span>
            </button>
          </div>

          {/* Feedback & Release Info */}
          {updateError && (
            <div className="p-3 bg-red-500/10 border border-red-500/20 rounded-xl flex items-center gap-2 text-xs text-red-400">
              <AlertCircle size={15} className="flex-shrink-0" />
              <span>{updateError}</span>
            </div>
          )}

          {updateInfo && !updateInfo.hasUpdate && !updateError && (
            <div className="p-3 bg-emerald-500/10 border border-emerald-500/20 rounded-xl flex items-center gap-2 text-xs text-emerald-400 font-medium">
              <CheckCircle2 size={15} className="flex-shrink-0" />
              <span>You're on the latest version of Harmonix Desktop (v{updateInfo.currentVersion}).</span>
            </div>
          )}

          {updateInfo && updateInfo.hasUpdate && (
            <div className="p-4 bg-gradient-to-br from-[#1E1E2C] to-[#161622] border border-[#34344A] rounded-xl space-y-3 shadow-md">
              <div className="flex items-center justify-between">
                <div>
                  <div className="text-sm font-bold text-white flex items-center gap-2">
                    <ArrowUpCircle size={15} className="text-emerald-400 flex-shrink-0" />
                    <span>New Version Available: v{updateInfo.latestVersion}</span>
                  </div>
                  <div className="text-xs text-gray-400 mt-0.5">{updateInfo.title}</div>
                </div>

                {updateInfo.fileSize > 0 && (
                  <span className="text-xs font-mono text-gray-400">
                    {(updateInfo.fileSize / (1024 * 1024)).toFixed(1)} MB
                  </span>
                )}
              </div>

              {/* Release notes summary */}
              {updateInfo.releaseNotes && (
                <div className="p-2.5 bg-black/40 rounded-lg text-[11px] text-gray-300 max-h-24 overflow-y-auto whitespace-pre-wrap font-mono">
                  {updateInfo.releaseNotes}
                </div>
              )}

              {/* Download & Install Progress / Button */}
              {updateDownloading ? (
                <div className="space-y-1.5 pt-1">
                  <div className="flex items-center justify-between text-xs font-semibold text-white">
                    <span>Downloading installer update...</span>
                    <span>{downloadProgress}%</span>
                  </div>
                  <div className="w-full h-2 bg-[#282838] rounded-full overflow-hidden">
                    <div
                      className="h-full rounded-full transition-all duration-200"
                      style={{
                        width: `${downloadProgress}%`,
                        background: activeAccent.hex,
                      }}
                    />
                  </div>
                </div>
              ) : (
                <button
                  type="button"
                  onClick={handleDownloadAndInstall}
                  disabled={!updateInfo.downloadUrl}
                  className="w-full py-2.5 rounded-xl text-xs font-bold text-white shadow-xl flex items-center justify-center gap-2 hover:scale-[1.02] active:scale-[0.98] transition-all cursor-pointer"
                  style={{ background: activeAccent.hex }}
                >
                  <ArrowUpCircle size={15} />
                  <span>Download & Install Update Now</span>
                </button>
              )}
            </div>
          )}
        </div>

        {/* Save Button */}
        <div className="flex items-center justify-between pt-2">
          <span className="text-xs text-emerald-400 font-semibold">
            {savedFeedback ? 'Settings Saved Successfully' : ''}
          </span>
          <button
            type="submit"
            className="px-8 py-2.5 rounded-full text-xs font-bold text-white shadow-xl hover:scale-105 active:scale-95 transition-all cursor-pointer"
            style={{ background: activeAccent.hex }}
          >
            Save Changes
          </button>
        </div>

        {/* About App */}
        <div className="pt-6 border-t border-[#242430] flex flex-col sm:flex-row items-center justify-between text-gray-500 text-xs">
          <div>Harmonix Desktop v2.2.3 • Built with Electron JS</div>
          <div>Developed by Nandi Vardhan</div>
        </div>
      </form>
    </div>
  );
}
