import React, { useState, useEffect } from 'react';
import {
  Sparkles,
  ArrowRight,
  Download,
  X,
  ExternalLink,
  RefreshCw,
  AlertCircle,
  CheckCircle2,
} from 'lucide-react';
import { useTheme } from '../context/ThemeContext';

export default function UpdateModal({ updateInfo, onClose }) {
  const { activeAccent } = useTheme();

  const [isDownloading, setIsDownloading] = useState(false);
  const [progress, setProgress] = useState(0);
  const [downloadedBytes, setDownloadedBytes] = useState(0);
  const [totalBytes, setTotalBytes] = useState(0);
  const [statusText, setStatusText] = useState('Connecting to update server...');
  const [error, setError] = useState(null);
  const [isDone, setIsDone] = useState(false);

  useEffect(() => {
    let unsubscribe = null;
    if (window.harmonixDesktop?.onUpdateProgress) {
      unsubscribe = window.harmonixDesktop.onUpdateProgress((data) => {
        const pct = Math.min(100, Math.max(0, data.percent || 0));
        setProgress(pct);
        if (data.transferred) setDownloadedBytes(data.transferred);
        if (data.total) setTotalBytes(data.total);
        setStatusText(`Downloading update... ${pct}%`);
      });
    }

    return () => {
      if (unsubscribe) unsubscribe();
    };
  }, []);

  const handleStartUpdate = async () => {
    if (!updateInfo?.downloadUrl) {
      handleOpenReleasePage();
      return;
    }

    if (!window.harmonixDesktop?.downloadUpdate) {
      // Fallback for browser testing or unpacked dev builds
      handleOpenReleasePage();
      return;
    }

    setIsDownloading(true);
    setError(null);
    setProgress(0);
    setStatusText('Downloading update installer...');

    try {
      const res = await window.harmonixDesktop.downloadUpdate(updateInfo.downloadUrl);
      if (res?.success && res?.filePath) {
        setIsDone(true);
        setStatusText('Update ready. Launching installer...');
        setTimeout(async () => {
          try {
            await window.harmonixDesktop.installUpdate(res.filePath);
          } catch (installErr) {
            setError(installErr.message || 'Failed to launch installer');
            setIsDownloading(false);
          }
        }, 600);
      } else {
        throw new Error('Installer file path not returned');
      }
    } catch (err) {
      setError(err.message || 'Failed to download update installer');
      setIsDownloading(false);
    }
  };

  const handleOpenReleasePage = () => {
    const url = updateInfo?.htmlUrl || 'https://github.com/NandiVardhan2007/Harmonix-Releases/releases/latest';
    if (window.harmonixDesktop?.openReleasePage) {
      window.harmonixDesktop.openReleasePage(url);
    } else {
      window.open(url, '_blank');
    }
  };

  const formattedSize =
    updateInfo?.fileSize > 0
      ? `${(updateInfo.fileSize / (1024 * 1024)).toFixed(1)} MB`
      : '';

  return (
    <div className="fixed inset-0 z-[99998] flex items-center justify-center p-4 bg-black/80 backdrop-blur-md select-none animate-fadeIn">
      <div className="w-full max-w-lg bg-[#14141E] border border-[#2A2A3E] rounded-3xl p-6 sm:p-7 shadow-2xl relative overflow-hidden">
        {/* Glow accent in top corner */}
        <div
          className="absolute -top-24 -right-24 w-52 h-52 rounded-full blur-3xl pointer-events-none opacity-20"
          style={{ background: activeAccent.hex }}
        />

        {/* Close Button (disabled while downloading) */}
        {!isDownloading && (
          <button
            onClick={onClose}
            className="absolute top-5 right-5 w-8 h-8 rounded-full bg-[#1C1C28] hover:bg-[#282838] border border-[#28283A] flex items-center justify-center text-gray-400 hover:text-white transition-all cursor-pointer"
            title="Dismiss"
          >
            <X size={16} />
          </button>
        )}

        {/* Header Icon + Title */}
        <div className="flex items-start gap-4 mb-5">
          <div
            className="w-12 h-12 rounded-2xl flex items-center justify-center flex-shrink-0 shadow-lg border"
            style={{
              background: `${activeAccent.hex}22`,
              borderColor: `${activeAccent.hex}55`,
            }}
          >
            <Sparkles size={24} style={{ color: activeAccent.hex }} />
          </div>

          <div className="flex-1 pr-6">
            <h2 className="text-xl font-black text-white tracking-tight">
              New Update Available!
            </h2>

            {/* Version Migration Chips */}
            <div className="flex items-center gap-2 mt-2 flex-wrap">
              <span className="px-2.5 py-0.5 rounded-full text-xs font-bold bg-[#1C1C28] border border-[#2A2A3A] text-gray-400">
                v{updateInfo?.currentVersion || '3.0.0'}
              </span>
              <ArrowRight size={13} style={{ color: activeAccent.hex }} />
              <span
                className="px-2.5 py-0.5 rounded-full text-xs font-bold border"
                style={{
                  background: `${activeAccent.hex}25`,
                  borderColor: `${activeAccent.hex}60`,
                  color: activeAccent.hex,
                }}
              >
                v{updateInfo?.latestVersion || '3.0.0'}
              </span>

              {formattedSize && (
                <span className="px-2 py-0.5 rounded-full text-[11px] font-medium bg-[#1C1C28] text-gray-400">
                  {formattedSize}
                </span>
              )}
            </div>
          </div>
        </div>

        {/* Release Title & Notes */}
        <div className="mb-6">
          <div className="text-xs font-semibold text-gray-300 mb-2">What's New:</div>
          <div className="bg-[#0E0E16] border border-[#222230] rounded-2xl p-4 max-h-52 overflow-y-auto text-xs text-gray-300 space-y-2 leading-relaxed custom-scrollbar font-mono whitespace-pre-wrap">
            {updateInfo?.releaseNotes || 'Bug fixes, performance improvements, and enhanced streaming experience.'}
          </div>
        </div>

        {/* Error Notice */}
        {error && (
          <div className="mb-4 p-3.5 bg-red-500/10 border border-red-500/30 rounded-2xl flex items-start gap-2.5 text-xs text-red-300">
            <AlertCircle size={15} className="flex-shrink-0 mt-0.5 text-red-400" />
            <div className="flex-1">
              <div className="font-bold">Download Failed</div>
              <div className="text-red-400/90 text-[11px] mt-0.5">{error}</div>
            </div>
          </div>
        )}

        {/* Download Progress State */}
        {isDownloading ? (
          <div className="space-y-3 mb-2">
            <div className="flex items-center justify-between text-xs font-semibold">
              <span className="text-gray-300 flex items-center gap-2">
                <RefreshCw size={13} className="animate-spin text-amber-400" />
                <span>{statusText}</span>
              </span>
              <span className="font-mono text-white">{progress}%</span>
            </div>

            {/* Glowing Progress Track */}
            <div className="w-full h-2.5 bg-[#1C1C2A] rounded-full overflow-hidden border border-[#262638] relative">
              <div
                className="h-full transition-all duration-200 rounded-full"
                style={{
                  width: `${progress}%`,
                  background: activeAccent.hex,
                  boxShadow: `0 0 12px ${activeAccent.hex}88`,
                }}
              />
            </div>

            {totalBytes > 0 && (
              <div className="text-[11px] text-gray-400 text-right font-mono">
                {(downloadedBytes / (1024 * 1024)).toFixed(1)} / {(totalBytes / (1024 * 1024)).toFixed(1)} MB
              </div>
            )}
          </div>
        ) : (
          /* Action Buttons */
          <div className="flex items-center justify-between gap-3 pt-2">
            <button
              type="button"
              onClick={handleOpenReleasePage}
              className="flex items-center gap-1.5 text-xs text-gray-400 hover:text-white transition-colors cursor-pointer"
            >
              <ExternalLink size={13} />
              <span>Release Notes</span>
            </button>

            <div className="flex items-center gap-2.5">
              <button
                type="button"
                onClick={onClose}
                className="px-4 py-2.5 rounded-xl bg-[#1C1C28] hover:bg-[#262638] text-xs font-bold text-gray-300 hover:text-white transition-all cursor-pointer border border-[#2A2A3C]"
              >
                Later
              </button>

              <button
                type="button"
                onClick={handleStartUpdate}
                className="flex items-center gap-2 px-5 py-2.5 rounded-xl text-xs font-bold text-white shadow-xl hover:scale-105 active:scale-95 transition-all cursor-pointer"
                style={{ background: activeAccent.hex }}
              >
                <Download size={14} />
                <span>Update Now</span>
              </button>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
