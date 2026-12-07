import React, { useState, useEffect } from 'react';
import {
  X,
  QrCode,
  KeyRound,
  RefreshCw,
  Copy,
  Check,
  CheckCircle2,
  AlertCircle,
  Mail,
  Laptop,
} from 'lucide-react';
import { PairingService } from '../services/pairing';
import { useAuth } from '../context/AuthContext';
import { useTheme } from '../context/ThemeContext';
import GoogleLogo from './GoogleLogo';

export default function LinkedDevicesModal({ onClose, onOpenEmailAuth }) {
  const { openAuthModal, signInWithGoogle, authRequiredNotice } = useAuth();
  const { activeAccent } = useTheme();

  const [session, setSession] = useState(null);
  const [loading, setLoading] = useState(true);
  const [linkMode, setLinkMode] = useState('qr'); // 'qr' | 'code_input'
  const [manualCode, setManualCode] = useState('');
  const [copiedCode, setCopiedCode] = useState(false);
  const [linkedSuccess, setLinkedSuccess] = useState(false);
  const [linkedUser, setLinkedUser] = useState(null);
  const [error, setError] = useState(null);
  const [busyCode, setBusyCode] = useState(false);
  const [busyGoogle, setBusyGoogle] = useState(false);

  const handleGoogleClick = async () => {
    setBusyGoogle(true);
    setError(null);
    const res = await signInWithGoogle();
    setBusyGoogle(false);
    if (res.success) {
      setLinkedUser(res.user);
      setLinkedSuccess(true);
      setTimeout(() => onClose(), 1200);
    } else {
      setError(res.error);
    }
  };

  const initSession = async () => {
    setLoading(true);
    setError(null);
    try {
      const sess = await PairingService.createSession();
      setSession(sess);
      setLoading(false);

      PairingService.startPolling(
        (user, device) => {
          setLinkedUser(user);
          setLinkedSuccess(true);
          setTimeout(() => {
            onClose();
          }, 2000);
        },
        (err) => {
          setError(err);
        }
      );
    } catch (e) {
      setError('Failed to initiate pairing session');
      setLoading(false);
    }
  };

  useEffect(() => {
    initSession();
    return () => PairingService.stopPolling();
  }, []);

  const handleCopyCode = () => {
    if (session?.pairingCode) {
      navigator.clipboard.writeText(session.pairingCode);
      setCopiedCode(true);
      setTimeout(() => setCopiedCode(false), 2000);
    }
  };

  const handleManualCodeSubmit = async (e) => {
    e.preventDefault();
    if (!manualCode.trim()) return;
    setBusyCode(true);
    setError(null);

    const res = await PairingService.linkWithCode(manualCode);
    setBusyCode(false);

    if (res.success) {
      setLinkedSuccess(true);
      setTimeout(() => {
        onClose();
      }, 1500);
    } else {
      setError(res.error || 'Failed to link using this code');
    }
  };

  return (
    <div className="fixed inset-0 z-50 bg-black/65 backdrop-blur-xl flex items-center justify-center p-4 select-none">
      <div className="apple-sheet rounded-[34px] w-full max-w-2xl overflow-hidden flex flex-col relative p-5">
        {/* Header */}
        <div className="pb-4 border-b border-white/[0.08] flex items-center justify-between">
          <div className="flex items-center gap-3">
            <div className="w-9 h-9 rounded-full border border-white/[0.12] bg-white/[0.04] flex items-center justify-center">
              <div
                className="w-6 h-6 rounded-full flex items-center justify-center text-white"
                style={{ background: activeAccent.hex }}
              >
                <Laptop size={13} />
              </div>
            </div>
            <h2 className="font-semibold text-[15px] tracking-[-0.015em] text-white">
              Connect to Harmonix Mobile
            </h2>
          </div>
          <button
            onClick={onClose}
            aria-label="Close"
            className="apple-tactile w-8 h-8 rounded-full bg-white/[0.06] hover:bg-white/[0.12] border border-white/[0.08] text-white/55 hover:text-white flex items-center justify-center cursor-pointer"
          >
            <X size={15} />
          </button>
        </div>

        {linkedSuccess ? (
          /* Success Screen */
          <div className="p-12 flex flex-col items-center justify-center text-center space-y-3">
            <div className="w-14 h-14 rounded-full bg-emerald-500/20 text-emerald-400 flex items-center justify-center">
              <CheckCircle2 size={32} />
            </div>
            <h3 className="text-lg font-bold text-white">Device Linked Successfully</h3>
            <p className="text-xs text-white/60 max-w-sm">
              Logged in as <strong className="text-white">{linkedUser?.displayName || 'Harmonix User'}</strong>. Your library, playlists, and favorites are now syncing.
            </p>
          </div>
        ) : (
          <div className="p-6 md:p-8 flex flex-col md:flex-row items-center gap-8">
            {/* Left Column: Instructions */}
            <div className="flex-1 space-y-5">
              <div>
                <h3 className="text-lg md:text-xl font-bold text-white tracking-tight">
                  Pair with your phone
                </h3>
                <p className="text-xs text-white/50 mt-1">
                  Connect instantly without typing passwords.
                </p>
              </div>

              {/* Instructions steps */}
              <div className="space-y-3 text-xs text-white/70">
                <div className="flex items-start gap-2.5">
                  <div className="w-5 h-5 rounded-full bg-white/[0.10] text-white flex items-center justify-center font-bold text-[11px] flex-shrink-0">
                    1
                  </div>
                  <div className="leading-relaxed">
                    Open <strong className="text-white">Harmonix</strong> on your phone.
                  </div>
                </div>

                <div className="flex items-start gap-2.5">
                  <div className="w-5 h-5 rounded-full bg-white/[0.10] text-white flex items-center justify-center font-bold text-[11px] flex-shrink-0">
                    2
                  </div>
                  <div className="leading-relaxed">
                    Go to <strong className="text-white">Settings</strong> → <strong className="text-white">Linked Devices</strong>.
                  </div>
                </div>

                <div className="flex items-start gap-2.5">
                  <div className="w-5 h-5 rounded-full bg-white/[0.10] text-white flex items-center justify-center font-bold text-[11px] flex-shrink-0">
                    3
                  </div>
                  <div className="leading-relaxed">
                    Tap <strong className="text-white">Link Device</strong> and scan this QR code or enter the code.
                  </div>
                </div>
              </div>

              {/* Auth Required Notice */}
              {authRequiredNotice && (
                <div className="p-2.5 bg-amber-500/10 border border-amber-500/20 rounded-xl flex items-center gap-2 text-xs text-amber-400 font-medium">
                  <AlertCircle size={15} className="flex-shrink-0" />
                  <span>{authRequiredNotice}</span>
                </div>
              )}

              {/* Error Banner */}
              {error && (
                <div className="p-2.5 bg-red-500/10 border border-red-500/20 rounded-xl flex items-center gap-2 text-xs text-red-400">
                  <AlertCircle size={15} className="flex-shrink-0" />
                  <span>{error}</span>
                </div>
              )}

              {/* Alternative Sign In Buttons */}
              <div className="pt-3 border-t border-white/[0.08] flex flex-wrap items-center gap-2">
                <button
                  type="button"
                  onClick={handleGoogleClick}
                  disabled={busyGoogle}
                  className="apple-tactile flex items-center gap-2 px-3.5 py-2 rounded-[12px] bg-white hover:bg-white/95 text-xs font-semibold text-[#1F1F1F] shadow-sm cursor-pointer disabled:opacity-50"
                >
                  <GoogleLogo className="w-4 h-4" />
                  <span>{busyGoogle ? 'Signing in...' : 'Google'}</span>
                </button>

                <button
                  type="button"
                  onClick={() => {
                    onClose();
                    if (onOpenEmailAuth) onOpenEmailAuth();
                    else openAuthModal();
                  }}
                  className="apple-tactile flex items-center gap-2 px-3.5 py-2 rounded-[12px] bg-white/[0.07] hover:bg-white/[0.12] border border-white/[0.10] text-xs font-medium text-white cursor-pointer"
                >
                  <Mail size={13} />
                  <span>Email</span>
                </button>

                <button
                  type="button"
                  onClick={() => setLinkMode(linkMode === 'qr' ? 'code_input' : 'qr')}
                  className="text-xs font-medium text-white/55 hover:text-white underline cursor-pointer ml-auto"
                >
                  {linkMode === 'qr' ? 'Enter Code' : 'Use QR'}
                </button>
              </div>
            </div>

            {/* Right Column: Concentric QR Card or Code Entry */}
            <div className="apple-concentric-card w-72 flex flex-col items-center justify-center rounded-[20px] p-4 shadow-inner flex-shrink-0">
              {linkMode === 'qr' ? (
                <>
                  <div className="relative w-48 h-48 bg-white rounded-[12px] p-2.5 shadow-xl flex items-center justify-center overflow-hidden">
                    {loading ? (
                      <RefreshCw size={24} className="animate-spin text-gray-500" />
                    ) : session?.qrSvg ? (
                      <div
                        className="w-full h-full [&>svg]:w-full [&>svg]:h-full"
                        dangerouslySetInnerHTML={{ __html: session.qrSvg }}
                      />
                    ) : (
                      <QrCode size={110} className="text-black" />
                    )}

                    <div className="absolute w-9 h-9 rounded-full bg-white/95 shadow-md flex items-center justify-center pointer-events-none">
                      <div
                        className="w-7 h-7 rounded-full flex items-center justify-center text-white"
                        style={{ background: activeAccent.hex }}
                      >
                        <span className="font-bold text-[10px]">H</span>
                      </div>
                    </div>
                  </div>

                  {session?.pairingCode && (
                    <div className="mt-3.5 flex items-center gap-1.5">
                      <div className="px-2.5 py-1 bg-white/[0.06] border border-white/[0.08] rounded-md font-mono text-xs font-semibold text-white tracking-wider">
                        {session.pairingCode}
                      </div>
                      <button
                        type="button"
                        onClick={handleCopyCode}
                        className="p-1 rounded-md bg-white/[0.06] hover:bg-white/[0.12] text-white/70 hover:text-white transition-colors cursor-pointer"
                        title="Copy code"
                      >
                        {copiedCode ? <Check size={13} className="text-emerald-400" /> : <Copy size={13} />}
                      </button>
                    </div>
                  )}

                  <button
                    type="button"
                    onClick={initSession}
                    disabled={loading}
                    className="mt-2.5 flex items-center gap-1 text-[11px] text-white/40 hover:text-white transition-colors cursor-pointer"
                  >
                    <RefreshCw size={11} className={loading ? 'animate-spin' : ''} />
                    <span>Refresh Code</span>
                  </button>
                </>
              ) : (
                <form onSubmit={handleManualCodeSubmit} className="w-full space-y-3.5">
                  <div className="text-center">
                    <KeyRound size={20} style={{ color: activeAccent.hex }} className="mx-auto mb-1.5" />
                    <div className="font-semibold text-xs text-white">Enter Pairing Code</div>
                    <div className="text-[11px] text-white/40 mt-0.5">
                      Enter the code shown on your phone
                    </div>
                  </div>

                  <input
                    type="text"
                    value={manualCode}
                    onChange={(e) => setManualCode(e.target.value.toUpperCase())}
                    placeholder="HX-123-456"
                    className="w-full h-10 bg-white/[0.06] border border-white/[0.08] focus:border-white/[0.24] rounded-lg text-center font-mono text-sm font-semibold text-white tracking-widest outline-none"
                  />

                  <button
                    type="submit"
                    disabled={busyCode || !manualCode.trim()}
                    className="w-full h-9 rounded-lg text-xs font-semibold text-white shadow-xs transition-all hover:brightness-110 active:scale-95 disabled:opacity-40 cursor-pointer"
                    style={{ background: activeAccent.hex }}
                  >
                    {busyCode ? 'Connecting...' : 'Link Device'}
                  </button>
                </form>
              )}
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
