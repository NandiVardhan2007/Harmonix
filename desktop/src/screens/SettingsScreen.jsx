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
  Type,
  Radio,
  HardDrive,
  Sliders,
  Trash2,
  RotateCcw,
  SlidersHorizontal,
  Music,
  AlignLeft,
  AlignCenter,
  AlignRight,
  Languages,
  WifiOff,
  Zap,
} from 'lucide-react';
import { Checkbox, Description, Surface } from '@heroui/react';
import { HARMONIX_LOGOS, useTheme, ACCENT_PALETTES, FONT_OPTIONS } from '../context/ThemeContext';
import { useAuth } from '../context/AuthContext';
import { DiagnosticsService } from '../services/diagnostics';
import { StorageService } from '../services/storage';
import HarmonixLogo from '../components/HarmonixLogo';

export default function SettingsScreen() {
  const { settings, updateSettings, activeAccent, activeLogo, setAccentIndex, setAppLogo } = useTheme();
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

  const [activeCategory, setActiveCategory] = useState('ALL'); // 'ALL' | 'APPEARANCE' | 'AUDIO' | 'DOWNLOADS' | 'AI' | 'BACKUP' | 'UPDATES'

  const [userName, setUserName] = useState(settings.userName || currentUser?.displayName || '');
  const [groqKey, setGroqKey] = useState(settings.groqKey || '');
  const [openRouterKey, setOpenRouterKey] = useState(settings.openRouterKey || '');
  const [nimKey, setNimKey] = useState(settings.nimKey || '');
  const [customAiEndpoint, setCustomAiEndpoint] = useState(settings.customAiEndpoint || '');
  const [customAiKey, setCustomAiKey] = useState(settings.customAiKey || '');
  const [customAiModel, setCustomAiModel] = useState(settings.customAiModel || '');
  const [listenBrainzToken, setListenBrainzToken] = useState(settings.listenBrainzToken || '');
  const [lastFmSession, setLastFmSession] = useState(settings.lastFmSession || '');

  const [downloadCount, setDownloadCount] = useState(() => StorageService.getDownloads().length);
  const [queuedDiagnosticsCount, setQueuedDiagnosticsCount] = useState(
    () => DiagnosticsService.getQueuedReports().length,
  );
  const [downloadsCleared, setDownloadsCleared] = useState(false);
  const [cacheCleared, setCacheCleared] = useState(false);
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
      groqKey: groqKey.trim(),
      openRouterKey: openRouterKey.trim(),
      nimKey: nimKey.trim(),
      customAiEndpoint: customAiEndpoint.trim(),
      customAiKey: customAiKey.trim(),
      customAiModel: customAiModel.trim(),
      listenBrainzToken: listenBrainzToken.trim(),
      lastFmSession: lastFmSession.trim(),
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

  const handleResetDownloadDir = () => {
    updateSettings({ customDownloadPath: '' });
  };

  const handleClearDownloads = () => {
    if (window.confirm('Clear all downloaded offline tracks from storage?')) {
      StorageService.clearDownloads();
      setDownloadCount(0);
      setDownloadsCleared(true);
      setTimeout(() => setDownloadsCleared(false), 2500);
    }
  };

  const handleClearCache = () => {
    StorageService.clearCache();
    setCacheCleared(true);
    setTimeout(() => setCacheCleared(false), 2500);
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
    const d = new Date(timestamp);
    return `${d.toLocaleDateString()} at ${d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}`;
  };

  const selectedFont = FONT_OPTIONS.find((f) => f.id === (settings.fontStyle || 'default')) || FONT_OPTIONS[0];

  return (
    <div className="flex-1 overflow-y-auto px-7 lg:px-9 py-6 pb-28 select-none scrollbar-none">
      {/* Top Header */}
      <header className="mb-5 border-b border-white/[0.06] pb-4">
        <h1 className="text-2xl lg:text-3xl font-bold text-white tracking-tight">Settings</h1>
        <p className="text-[12px] text-white/50 mt-0.5">
          Audio processing, typography, offline downloads, AI providers, and cloud synchronization
        </p>
      </header>

      {/* Category Filter Pills (Apple Segmented Control) */}
      <div className="flex items-center gap-1.5 overflow-x-auto pb-4 mb-6 border-b border-white/[0.06] scrollbar-none">
        {[
          { id: 'ALL', label: 'All' },
          { id: 'APPEARANCE', label: 'Appearance' },
          { id: 'AUDIO', label: 'Audio & Quality' },
          { id: 'DOWNLOADS', label: 'Storage' },
          { id: 'AI', label: 'AI Services' },
          { id: 'BACKUP', label: 'Backup' },
          { id: 'PRIVACY', label: 'Privacy & Diagnostics' },
          { id: 'UPDATES', label: 'About & Updates' },
        ].map((cat) => {
          const isSelected = activeCategory === cat.id;
          return (
            <button
              key={cat.id}
              type="button"
              onClick={() => setActiveCategory(cat.id)}
              className={`px-3 py-1 rounded-md text-xs font-medium transition-all cursor-pointer whitespace-nowrap ${
                isSelected
                  ? 'bg-white text-black font-semibold shadow-xs'
                  : 'bg-white/[0.06] text-white/60 hover:text-white hover:bg-white/[0.10]'
              }`}
            >
              {cat.label}
            </button>
          );
        })}
      </div>

      <form onSubmit={handleSave} className="space-y-6 max-w-4xl">
        {/* Cloud Sync & Account Bar */}
        {(activeCategory === 'ALL' || activeCategory === 'UPDATES') && (
          <div className="bg-white/[0.04] border border-white/[0.08] rounded-2xl p-6 shadow-sm">
            <div className="flex items-center justify-between border-b border-white/[0.06] pb-4 mb-4">
              <div className="flex items-center gap-3">
                <div
                  className="w-10 h-10 rounded-full flex items-center justify-center text-white font-bold"
                  style={{ background: activeAccent.hex }}
                >
                  <Cloud size={20} />
                </div>
                <div>
                  <h3 className="text-sm font-semibold text-white">Cloud Library & Device Sync</h3>
                  <div className="text-xs text-white/50 mt-0.5">
                    {isAuthenticated ? (
                      <span className="flex items-center gap-1.5 text-emerald-400 font-medium">
                        <CheckCircle2 size={13} />
                        Connected as {currentUser?.displayName || currentUser?.email || 'Harmonix Listener'}
                      </span>
                    ) : (
                      'Sign in to sync your playlists and favorites across Android and Desktop'
                    )}
                  </div>
                </div>
              </div>

              <div className="flex items-center gap-2">
                {isAuthenticated ? (
                  <>
                    <button
                      type="button"
                      onClick={handleManualSync}
                      disabled={isSyncing}
                      className="flex items-center gap-1.5 px-4 py-1.5 rounded-lg text-xs font-semibold text-white shadow-xs transition-all hover:scale-105 active:scale-95 disabled:opacity-50 cursor-pointer"
                      style={{ background: activeAccent.hex }}
                    >
                      <RefreshCw size={13} className={isSyncing ? 'animate-spin' : ''} />
                      <span>{isSyncing ? 'Syncing...' : 'Sync Now'}</span>
                    </button>
                    <button
                      type="button"
                      onClick={openAccountModal}
                      className="px-3.5 py-1.5 bg-white/[0.08] hover:bg-white/[0.12] text-white rounded-lg text-xs font-medium cursor-pointer transition-all"
                    >
                      Manage Account
                    </button>
                  </>
                ) : (
                  <button
                    type="button"
                    onClick={openAuthModal}
                    className="px-4 py-1.5 rounded-lg text-xs font-semibold text-white shadow-xs transition-all hover:scale-105 active:scale-95 cursor-pointer"
                    style={{ background: activeAccent.hex }}
                  >
                    Connect Account
                  </button>
                )}
              </div>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 text-xs">
              <div>
                <label className="text-white/60 font-medium block mb-1.5">Display Name</label>
                <input
                  type="text"
                  value={userName}
                  onChange={(e) => setUserName(e.target.value)}
                  placeholder="Enter your name"
                  className="w-full bg-white/[0.06] border border-white/[0.08] rounded-lg px-3 py-2 text-white outline-none focus:border-white/[0.24]"
                />
              </div>
              <div>
                <label className="text-white/60 font-medium block mb-1.5">Country / Region</label>
                <input
                  type="text"
                  disabled
                  value={settings.userCountry || 'India'}
                  className="w-full bg-white/[0.03] border border-white/[0.06] rounded-lg px-3 py-2 text-white/40 cursor-not-allowed"
                />
              </div>
            </div>
          </div>
        )}

        {/* 1. Typography & Font Style (Matching Android) */}
        {(activeCategory === 'ALL' || activeCategory === 'APPEARANCE') && (
          <div className="bg-white/[0.04] border border-white/[0.08] rounded-2xl p-6 space-y-4 shadow-sm">
            <div className="flex items-center justify-between border-b border-white/[0.06] pb-3">
              <div className="flex items-center gap-2.5 font-semibold text-sm text-white">
                <Type size={18} style={{ color: activeAccent.hex }} />
                <span>Typography & Font Style</span>
              </div>
              <span className="text-xs font-medium text-white/60 bg-white/[0.06] px-3 py-0.5 rounded-full border border-white/[0.08]">
                Current: {selectedFont.name.split(' (')[0]}
              </span>
            </div>

            <p className="text-xs text-white/50">
              Select your preferred typeface. Changes are applied instantaneously across the entire desktop interface.
            </p>

            <div className="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-3 gap-2.5 max-h-72 overflow-y-auto p-1 scrollbar-none">
              {FONT_OPTIONS.map((font) => {
                const isSelected = (settings.fontStyle || 'default') === font.id;
                return (
                  <button
                    type="button"
                    key={font.id}
                    onClick={() => updateSettings({ fontStyle: font.id })}
                    className={`p-3 rounded-xl border text-left flex flex-col justify-between transition-all cursor-pointer ${
                      isSelected
                        ? 'bg-white/[0.12] border-white/40 shadow-xs'
                        : 'bg-white/[0.04] border-white/[0.06] hover:bg-white/[0.08]'
                    }`}
                  >
                    <div className="flex items-center justify-between mb-1.5">
                      <span className="text-xs font-semibold text-white truncate">{font.name}</span>
                      {isSelected && (
                        <div
                          className="w-4 h-4 rounded-full flex items-center justify-center text-white"
                          style={{ background: activeAccent.hex }}
                        >
                          <Check size={11} />
                        </div>
                      )}
                    </div>
                    <div
                      className="text-xs text-white/50 truncate"
                      style={{ fontFamily: font.family }}
                    >
                      Harmonix Music Engine • 320kbps Lossless
                    </div>
                  </button>
                );
              })}
            </div>
          </div>
        )}

        {/* 1b. Harmonix Logo Collection Selector (12 Official Icons) */}
        {(activeCategory === 'ALL' || activeCategory === 'APPEARANCE') && (
          <div className="apple-concentric-card rounded-[24px] p-6 space-y-4 shadow-sm">
            <div className="flex items-center justify-between border-b border-white/[0.08] pb-3">
              <div className="flex items-center gap-2.5 font-semibold text-sm text-white">
                <HarmonixLogo className="w-5 h-5 rounded-md border border-white/15" />
                <span>Harmonix App Logo Collection</span>
              </div>
              <span className="text-xs font-medium text-white/65 bg-white/[0.06] px-3 py-0.5 rounded-full border border-white/[0.08]">
                Active: {activeLogo.name}
              </span>
            </div>

            <p className="text-xs text-white/55">
              Choose your preferred Harmonix logo across the window title bar, splash screen, auth cards, and taskbar.
            </p>

            <div className="grid grid-cols-3 sm:grid-cols-4 md:grid-cols-6 gap-3">
              {HARMONIX_LOGOS.map((logo) => {
                const isSelected = activeLogo.id === logo.id;
                return (
                  <button
                    key={logo.id}
                    type="button"
                    onClick={() => setAppLogo(logo.id)}
                    className={`apple-tactile p-3 rounded-[16px] border flex flex-col items-center gap-2 cursor-pointer ${
                      isSelected
                        ? 'bg-white/[0.12] border-white/45 shadow-lg'
                        : 'bg-white/[0.03] border-white/[0.08] hover:bg-white/[0.07]'
                    }`}
                  >
                    <div className="relative w-12 h-12 rounded-full border border-white/[0.12] bg-black/40 flex items-center justify-center p-1">
                      <img
                        src={`./logos/${logo.file}`}
                        alt={logo.name}
                        className="w-10 h-10 rounded-[10px] object-cover"
                      />
                      {isSelected && (
                        <span
                          className="absolute -top-1 -right-1 w-4 h-4 rounded-full flex items-center justify-center text-white border border-black/40"
                          style={{ background: activeAccent.hex }}
                        >
                          <Check size={10} />
                        </span>
                      )}
                    </div>
                    <span className="text-[11px] font-medium text-white/80 text-center leading-tight">
                      {logo.name}
                    </span>
                  </button>
                );
              })}
            </div>
          </div>
        )}

        {/* 2. Theme Accent Color & Dynamic Ambient Glow */}
        {(activeCategory === 'ALL' || activeCategory === 'APPEARANCE') && (
          <div className="bg-[#181820] border border-[#282836] rounded-2xl p-6 space-y-4 shadow-sm">
            <div className="flex items-center gap-2.5 font-bold text-sm text-white border-b border-[#242430] pb-3">
              <Palette size={18} style={{ color: activeAccent.hex }} />
              <span>Accent Theme Colors</span>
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

            <div className="flex items-center justify-between pt-2 border-t border-[#242430]">
              <div>
                <div className="text-xs font-semibold text-white">Dynamic Artwork Ambient Glow</div>
                <div className="text-[11px] text-gray-400">
                  Smooth ambient lighting extracted in real-time from the current album art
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
        )}

        {/* 3. Lyrics Display Customization */}
        {(activeCategory === 'ALL' || activeCategory === 'APPEARANCE') && (
          <div className="bg-[#181820] border border-[#282836] rounded-2xl p-6 space-y-4 shadow-sm">
            <div className="flex items-center gap-2.5 font-bold text-sm text-white border-b border-[#242430] pb-3">
              <Languages size={18} style={{ color: activeAccent.hex }} />
              <span>Synced Lyrics Display Preferences</span>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 text-xs">
              <div>
                <label className="text-gray-300 font-semibold block mb-2">Lyrics Alignment</label>
                <div className="flex items-center gap-2">
                  {[
                    { id: 'left', label: 'Left', icon: AlignLeft },
                    { id: 'center', label: 'Center', icon: AlignCenter },
                    { id: 'right', label: 'Right', icon: AlignRight },
                  ].map((align) => {
                    const isSelected = (settings.lyricsAlignment || 'center') === align.id;
                    const IconComp = align.icon;
                    return (
                      <button
                        type="button"
                        key={align.id}
                        onClick={() => updateSettings({ lyricsAlignment: align.id })}
                        className={`flex-1 py-2 px-3 rounded-lg border flex items-center justify-center gap-2 font-semibold cursor-pointer transition-all ${
                          isSelected
                            ? 'bg-[#22222E] border-white/40 text-white'
                            : 'bg-[#141418] border-[#2E2E3C] text-gray-400 hover:text-white'
                        }`}
                      >
                        <IconComp size={14} />
                        <span>{align.label}</span>
                      </button>
                    );
                  })}
                </div>
              </div>

              <div>
                <label className="text-gray-300 font-semibold block mb-2">Lyrics Translation</label>
                <select
                  value={settings.lyricsLanguage || 'original'}
                  onChange={(e) => updateSettings({ lyricsLanguage: e.target.value })}
                  className="w-full bg-[#141418] border border-[#2E2E3C] rounded-lg px-3 py-2 text-white outline-none"
                >
                  <option value="original">Original Language</option>
                  <option value="english">English Translation</option>
                  <option value="romanized">Romanized / Phonetic Script</option>
                </select>
              </div>
            </div>
          </div>
        )}

        {/* 4. Streaming & Audio Processing Engine */}
        {(activeCategory === 'ALL' || activeCategory === 'AUDIO') && (
          <div className="bg-[#181820] border border-[#282836] rounded-2xl p-6 space-y-5 shadow-sm">
            <div className="flex items-center gap-2.5 font-bold text-sm text-white border-b border-[#242430] pb-3">
              <Volume2 size={18} style={{ color: activeAccent.hex }} />
              <span>Streaming & Audio Engine</span>
            </div>

            {/* Bitrate */}
            <div>
              <label className="text-gray-300 font-semibold block mb-2 text-xs">Streaming Bitrate</label>
              <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                {[
                  { val: '320', label: '320 kbps (Lossless HD)', sub: 'Best quality & dynamic range' },
                  { val: '160', label: '160 kbps (Standard)', sub: 'Balanced audio fidelity' },
                  { val: '96', label: '96 kbps (Data Saver)', sub: 'Lowest data usage' },
                ].map((opt) => {
                  const isSelected = settings.streamingQuality === opt.val;
                  return (
                    <button
                      type="button"
                      key={opt.val}
                      onClick={() => updateSettings({ streamingQuality: opt.val })}
                      className={`p-3 rounded-xl border text-left transition-all cursor-pointer ${
                        isSelected
                          ? 'bg-[#22222E] border-white/40 shadow-sm'
                          : 'bg-[#141418] border-[#2E2E3C] hover:bg-[#1E1E26]'
                      }`}
                    >
                      <div className="flex items-center justify-between mb-1">
                        <span className="text-xs font-bold text-white">{opt.label}</span>
                        {isSelected && (
                          <div
                            className="w-3.5 h-3.5 rounded-full flex items-center justify-center text-white"
                            style={{ background: activeAccent.hex }}
                          >
                            <Check size={10} />
                          </div>
                        )}
                      </div>
                      <div className="text-[11px] text-gray-400">{opt.sub}</div>
                    </button>
                  );
                })}
              </div>
            </div>

            {/* Crossfade Duration */}
            <div className="flex items-center justify-between pt-2 border-t border-[#242430]">
              <div>
                <div className="text-xs font-semibold text-white">Crossfade Transitions</div>
                <div className="text-[11px] text-gray-400">
                  Smoothly blend between songs for continuous uninterrupted listening
                </div>
              </div>
              <select
                value={settings.crossfadeDuration ?? 3}
                onChange={(e) => updateSettings({ crossfadeDuration: Number(e.target.value) })}
                className="bg-[#141418] border border-[#2E2E3C] rounded-lg px-3 py-1.5 text-xs text-white outline-none"
              >
                <option value={0}>Off (Instant Cut)</option>
                <option value={2}>2 Seconds</option>
                <option value={3}>3 Seconds (Recommended)</option>
                <option value={5}>5 Seconds</option>
                <option value={8}>8 Seconds</option>
                <option value={12}>12 Seconds</option>
              </select>
            </div>

            {/* Audio Normalization */}
            <div className="flex items-center justify-between pt-2 border-t border-[#242430]">
              <div>
                <div className="text-xs font-semibold text-white">Audio Normalization</div>
                <div className="text-[11px] text-gray-400">
                  Normalize volume across varying albums and tracks to prevent sudden loudness spikes
                </div>
              </div>
              <button
                type="button"
                onClick={() =>
                  updateSettings({ audioNormalization: !settings.audioNormalization })
                }
                className={`w-11 h-6 rounded-full transition-colors relative p-0.5 cursor-pointer ${
                  settings.audioNormalization ? 'bg-emerald-500' : 'bg-gray-700'
                }`}
              >
                <div
                  className={`w-5 h-5 rounded-full bg-white shadow-md transition-transform ${
                    settings.audioNormalization ? 'translate-x-5' : 'translate-x-0'
                  }`}
                />
              </button>
            </div>

            {/* Gapless Playback */}
            <div className="flex items-center justify-between pt-2 border-t border-[#242430]">
              <div>
                <div className="text-xs font-semibold text-white">Gapless Preloading</div>
                <div className="text-[11px] text-gray-400">
                  Pre-buffers the next upcoming song in memory for zero latency switching
                </div>
              </div>
              <button
                type="button"
                onClick={() =>
                  updateSettings({ gaplessPlayback: !settings.gaplessPlayback })
                }
                className={`w-11 h-6 rounded-full transition-colors relative p-0.5 cursor-pointer ${
                  settings.gaplessPlayback ? 'bg-emerald-500' : 'bg-gray-700'
                }`}
              >
                <div
                  className={`w-5 h-5 rounded-full bg-white shadow-md transition-transform ${
                    settings.gaplessPlayback ? 'translate-x-5' : 'translate-x-0'
                  }`}
                />
              </button>
            </div>

            {/* Smart Infinite Autoplay */}
            <div className="flex items-center justify-between pt-2 border-t border-[#242430]">
              <div>
                <div className="text-xs font-semibold text-white">Smart Infinite Autoplay</div>
                <div className="text-[11px] text-gray-400">
                  Auto-queues similar recommended songs when your active playback queue finishes
                </div>
              </div>
              <button
                type="button"
                onClick={() =>
                  updateSettings({ autoplay: !settings.autoplay })
                }
                className={`w-11 h-6 rounded-full transition-colors relative p-0.5 cursor-pointer ${
                  settings.autoplay !== false ? 'bg-emerald-500' : 'bg-gray-700'
                }`}
              >
                <div
                  className={`w-5 h-5 rounded-full bg-white shadow-md transition-transform ${
                    settings.autoplay !== false ? 'translate-x-5' : 'translate-x-0'
                  }`}
                />
              </button>
            </div>

            {/* Offline Mode Switch */}
            <div className="flex items-center justify-between pt-2 border-t border-[#242430]">
              <div>
                <div className="text-xs font-semibold text-white">Offline Mode</div>
                <div className="text-[11px] text-gray-400">
                  Bypass internet access and play only locally stored downloaded tracks
                </div>
              </div>
              <button
                type="button"
                onClick={() =>
                  updateSettings({ offlineMode: !settings.offlineMode })
                }
                className={`w-11 h-6 rounded-full transition-colors relative p-0.5 cursor-pointer ${
                  settings.offlineMode ? 'bg-amber-500' : 'bg-gray-700'
                }`}
              >
                <div
                  className={`w-5 h-5 rounded-full bg-white shadow-md transition-transform ${
                    settings.offlineMode ? 'translate-x-5' : 'translate-x-0'
                  }`}
                />
              </button>
            </div>
          </div>
        )}

        {/* 5. Downloads & Local Offline Storage */}
        {(activeCategory === 'ALL' || activeCategory === 'DOWNLOADS') && (
          <div className="bg-[#181820] border border-[#282836] rounded-2xl p-6 space-y-4 shadow-sm">
            <div className="flex items-center gap-2.5 font-bold text-sm text-white border-b border-[#242430] pb-3">
              <Folder size={18} style={{ color: activeAccent.hex }} />
              <span>Downloads & Storage Management</span>
            </div>

            <div>
              <label className="text-gray-300 font-semibold block mb-2 text-xs">Download Audio Quality</label>
              <div className="flex gap-3">
                {[
                  { val: '320', label: '320 kbps (Lossless HD + LRC)' },
                  { val: '160', label: '160 kbps (Standard)' },
                ].map((opt) => (
                  <button
                    key={opt.val}
                    type="button"
                    onClick={() => updateSettings({ downloadQuality: opt.val })}
                    className={`flex-1 p-2.5 rounded-xl border text-xs font-bold transition-all cursor-pointer ${
                      settings.downloadQuality === opt.val
                        ? 'bg-[#22222E] border-white/40 text-white'
                        : 'bg-[#141418] border-[#2E2E3C] text-gray-400 hover:text-white'
                    }`}
                  >
                    {opt.label}
                  </button>
                ))}
              </div>
            </div>

            <div>
              <label className="text-gray-300 font-semibold block mb-1.5 text-xs">Local Download Directory</label>
              <div className="flex items-center gap-2">
                <input
                  type="text"
                  readOnly
                  value={settings.customDownloadPath || 'Default: Music/Harmonix'}
                  className="flex-1 bg-[#141418] border border-[#2E2E3C] rounded-lg px-3 py-2 text-xs text-gray-300 font-mono"
                />
                <button
                  type="button"
                  onClick={handleSelectDownloadDir}
                  className="px-4 py-2 bg-[#22222E] hover:bg-[#2C2C3A] text-white rounded-lg text-xs font-semibold cursor-pointer"
                >
                  Browse Folder
                </button>
                {settings.customDownloadPath && (
                  <button
                    type="button"
                    onClick={handleResetDownloadDir}
                    className="px-3 py-2 bg-[#22222E] hover:bg-red-500/20 text-gray-400 hover:text-red-400 rounded-lg text-xs font-semibold cursor-pointer"
                    title="Reset to default folder"
                  >
                    <RotateCcw size={14} />
                  </button>
                )}
              </div>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 pt-2 border-t border-[#242430]">
              <div className="p-3 bg-[#141418] border border-[#282836] rounded-xl flex items-center justify-between">
                <div>
                  <div className="text-xs font-semibold text-white">Offline Storage Used</div>
                  <div className="text-[11px] text-gray-400">{downloadCount} tracks saved offline</div>
                </div>
                <button
                  type="button"
                  onClick={handleClearDownloads}
                  className="px-3 py-1.5 bg-red-500/10 hover:bg-red-500/20 text-red-400 rounded-lg text-xs font-semibold cursor-pointer"
                >
                  {downloadsCleared ? 'Cleared' : 'Clear Downloads'}
                </button>
              </div>

              <div className="p-3 bg-[#141418] border border-[#282836] rounded-xl flex items-center justify-between">
                <div>
                  <div className="text-xs font-semibold text-white">App Cache & Artwork</div>
                  <div className="text-[11px] text-gray-400">Streamed thumbnails & metadata</div>
                </div>
                <button
                  type="button"
                  onClick={handleClearCache}
                  className="px-3 py-1.5 bg-[#22222E] hover:bg-[#2C2C3A] text-gray-300 hover:text-white rounded-lg text-xs font-semibold cursor-pointer"
                >
                  {cacheCleared ? 'Cleared' : 'Clear Cache'}
                </button>
              </div>
            </div>
          </div>
        )}

        {/* 6. AI BYOK Intelligence */}
        {(activeCategory === 'ALL' || activeCategory === 'AI') && (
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

              {settings.aiProvider === 'groq' && (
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
                    Harmonix includes built-in fallback keys for zero-config playlist generation.
                  </p>
                </div>
              )}

              {settings.aiProvider === 'openrouter' && (
                <div>
                  <label className="text-gray-300 font-semibold block mb-1.5">OpenRouter API Key</label>
                  <input
                    type="password"
                    value={openRouterKey}
                    onChange={(e) => setOpenRouterKey(e.target.value)}
                    placeholder="sk-or-v1-..."
                    className="w-full bg-[#141418] border border-[#2E2E3C] rounded-lg px-3 py-2 text-white outline-none font-mono"
                  />
                </div>
              )}

              {settings.aiProvider === 'nvidia' && (
                <div>
                  <label className="text-gray-300 font-semibold block mb-1.5">NVIDIA NIM Key</label>
                  <input
                    type="password"
                    value={nimKey}
                    onChange={(e) => setNimKey(e.target.value)}
                    placeholder="nvapi-..."
                    className="w-full bg-[#141418] border border-[#2E2E3C] rounded-lg px-3 py-2 text-white outline-none font-mono"
                  />
                </div>
              )}

              {settings.aiProvider === 'custom' && (
                <div className="space-y-3">
                  <div>
                    <label className="text-gray-300 font-semibold block mb-1.5">Custom Endpoint URL</label>
                    <input
                      type="text"
                      value={customAiEndpoint}
                      onChange={(e) => setCustomAiEndpoint(e.target.value)}
                      placeholder="https://api.openai.com/v1"
                      className="w-full bg-[#141418] border border-[#2E2E3C] rounded-lg px-3 py-2 text-white outline-none font-mono"
                    />
                  </div>
                  <div>
                    <label className="text-gray-300 font-semibold block mb-1.5">Custom Model Name</label>
                    <input
                      type="text"
                      value={customAiModel}
                      onChange={(e) => setCustomAiModel(e.target.value)}
                      placeholder="gpt-4o-mini"
                      className="w-full bg-[#141418] border border-[#2E2E3C] rounded-lg px-3 py-2 text-white outline-none font-mono"
                    />
                  </div>
                </div>
              )}
            </div>
          </div>
        )}

        {/* 7. Scrobbling & Tracking (ListenBrainz & Last.fm) */}
        {(activeCategory === 'ALL' || activeCategory === 'AI') && (
          <div className="bg-[#181820] border border-[#282836] rounded-2xl p-6 space-y-4 shadow-sm">
            <div className="flex items-center gap-2.5 font-bold text-sm text-white border-b border-[#242430] pb-3">
              <Radio size={18} style={{ color: activeAccent.hex }} />
              <span>Scrobbling & Tracking (ListenBrainz & Last.fm)</span>
            </div>

            <div className="flex items-center justify-between">
              <div>
                <div className="text-xs font-semibold text-white">Scrobble Played Tracks</div>
                <div className="text-[11px] text-gray-400">
                  Automatically log played tracks to your personal ListenBrainz & Last.fm profile
                </div>
              </div>
              <button
                type="button"
                onClick={() =>
                  updateSettings({ scrobblingEnabled: !settings.scrobblingEnabled })
                }
                className={`w-11 h-6 rounded-full transition-colors relative p-0.5 cursor-pointer ${
                  settings.scrobblingEnabled ? 'bg-emerald-500' : 'bg-gray-700'
                }`}
              >
                <div
                  className={`w-5 h-5 rounded-full bg-white shadow-md transition-transform ${
                    settings.scrobblingEnabled ? 'translate-x-5' : 'translate-x-0'
                  }`}
                />
              </button>
            </div>

            {settings.scrobblingEnabled && (
              <div className="space-y-3 pt-3 border-t border-[#242430] text-xs">
                <div>
                  <label className="text-gray-400 font-semibold block mb-1">ListenBrainz User Token</label>
                  <input
                    type="password"
                    value={listenBrainzToken}
                    onChange={(e) => setListenBrainzToken(e.target.value)}
                    placeholder="Enter ListenBrainz user token..."
                    className="w-full bg-[#141418] border border-[#2E2E3C] rounded-lg px-3 py-2 text-white outline-none font-mono"
                  />
                </div>
                <div>
                  <label className="text-gray-400 font-semibold block mb-1">Last.fm Session Key</label>
                  <input
                    type="password"
                    value={lastFmSession}
                    onChange={(e) => setLastFmSession(e.target.value)}
                    placeholder="Enter Last.fm 32-character session key..."
                    className="w-full bg-[#141418] border border-[#2E2E3C] rounded-lg px-3 py-2 text-white outline-none font-mono"
                  />
                </div>
              </div>
            )}
          </div>
        )}

        {/* 8. Library Backup & Restore */}
        {(activeCategory === 'ALL' || activeCategory === 'BACKUP') && (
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
        )}

        {/* 9. Privacy, Crash Logs & Diagnostics Agreement */}
        {(activeCategory === 'ALL' || activeCategory === 'PRIVACY') && (
          <Surface className="flex w-full flex-col gap-4 rounded-2xl border border-border/80 bg-[#181820] p-6 shadow-sm">
            <div className="flex items-center justify-between border-b border-[#242430] pb-3">
              <div className="flex items-center gap-2.5 font-bold text-sm text-white">
                <Shield size={18} style={{ color: activeAccent.hex }} />
                <span>User Agreement, Crash Logs &amp; Diagnostics</span>
              </div>
              <span className="text-[11px] font-medium text-muted">
                {settings.diagnosticsConsent ? 'Sharing Enabled' : 'Sharing Disabled'}
              </span>
            </div>

            <div className="flex flex-col gap-4">
              <Checkbox
                id="settings-user-agreement"
                isSelected={Boolean(settings.termsAccepted)}
                name="termsAccepted"
                variant="secondary"
                onChange={(selected) =>
                  updateSettings({
                    termsAccepted: selected,
                    termsAcceptedAt: selected ? Date.now() : null,
                  })
                }
              >
                <Checkbox.Content className="items-start gap-3">
                  <Checkbox.Control className="mt-0.5 border border-border/80 bg-default data-[selected=true]:border-accent before:bg-accent">
                    <Checkbox.Indicator />
                  </Checkbox.Control>
                  <span className="text-xs font-semibold text-foreground">
                    Harmonix User Agreement &amp; Privacy Notice
                  </span>
                </Checkbox.Content>
                <Description className="text-xs text-muted">
                  Confirms acceptance of Harmonix usage and cross-device cloud sync terms.
                </Description>
              </Checkbox>

              <Checkbox
                id="settings-diagnostics-consent"
                isSelected={Boolean(settings.diagnosticsConsent)}
                name="diagnosticsConsent"
                variant="secondary"
                onChange={(selected) => {
                  updateSettings({
                    diagnosticsConsent: selected,
                    diagnosticsUpdatedAt: Date.now(),
                  });
                  if (selected) {
                    DiagnosticsService.flushQueuedReports().then((res) => {
                      setQueuedDiagnosticsCount(res.remaining);
                    });
                  }
                }}
              >
                <Checkbox.Content className="items-start gap-3">
                  <Checkbox.Control className="mt-0.5 border border-border/80 bg-default data-[selected=true]:border-accent before:bg-accent">
                    <Checkbox.Indicator />
                  </Checkbox.Control>
                  <span className="text-xs font-semibold text-foreground">
                    Share crash log data &amp; diagnostics for future improvements
                  </span>
                </Checkbox.Content>
                <Description className="text-xs text-muted">
                  Sends anonymized stack traces, audio engine errors, and version info to help improve stability. Tokens, emails, and library data are stripped before logging.
                </Description>
              </Checkbox>
            </div>

            <div className="flex flex-wrap items-center justify-between gap-3 border-t border-[#242430] pt-3 text-xs">
              <span className="text-muted">
                Queued local reports: <span className="font-semibold text-foreground">{queuedDiagnosticsCount}</span>
              </span>
              {queuedDiagnosticsCount > 0 && (
                <button
                  type="button"
                  onClick={() => {
                    DiagnosticsService.clearQueuedReports();
                    setQueuedDiagnosticsCount(0);
                  }}
                  className="px-3 py-1.5 rounded-lg bg-[#22222E] hover:bg-[#2C2C3A] text-white font-semibold transition-colors cursor-pointer"
                >
                  Clear Local Crash Logs
                </button>
              )}
            </div>
          </Surface>
        )}

        {/* 10. Software Updates & Releases */}
        {(activeCategory === 'ALL' || activeCategory === 'UPDATES') && (
          <div className="bg-[#181820] border border-[#282836] rounded-2xl p-6 space-y-4 shadow-sm">
            <div className="flex items-center justify-between border-b border-[#242430] pb-3">
              <div className="flex items-center gap-2.5 font-bold text-sm text-white">
                <DownloadCloud size={18} style={{ color: activeAccent.hex }} />
                <span>Harmonix Updates & In-Place Upgrades</span>
              </div>
              <span className="text-xs font-mono text-gray-400 bg-[#121216] px-2.5 py-1 rounded-md border border-[#262634]">
                v{updateInfo?.currentVersion || '3.0.0'}
              </span>
            </div>

            <p className="text-xs text-gray-400">
              Check GitHub releases for the latest Harmonix Desktop features, audio engine optimizations, and security patches. Upgrades occur seamlessly in-place over your existing installation.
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
                <span>You are on the latest version of Harmonix Desktop (v{updateInfo.currentVersion}).</span>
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
                    <span>Download & In-Place Upgrade Now</span>
                  </button>
                )}
              </div>
            )}
          </div>
        )}

        {/* Save Bar */}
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

        {/* About App Footer */}
        <div className="pt-6 border-t border-[#242430] flex flex-col sm:flex-row items-center justify-between text-gray-500 text-xs">
          <div>Harmonix Desktop v3.0.0 • 320kbps Lossless Audio Engine</div>
          <div>Developed by Nandi Vardhan</div>
        </div>
      </form>
    </div>
  );
}
