import React, { useState, useEffect } from 'react';
import {
  X,
  QrCode,
  Smartphone,
  KeyRound,
  RefreshCw,
  Copy,
  Check,
  CheckCircle2,
  AlertCircle,
  Mail,
  ShieldCheck,
  Laptop,
} from 'lucide-react';
import { PairingService } from '../services/pairing';
import { useAuth } from '../context/AuthContext';
import { useTheme } from '../context/ThemeContext';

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
    <div className="fixed inset-0 z-50 bg-black/85 backdrop-blur-md flex items-center justify-center p-4 select-none animate-in fade-in duration-150">
      <div className="bg-[#141418] border border-[#282836] rounded-3xl w-full max-w-2xl overflow-hidden shadow-2xl flex flex-col relative">
        {/* Header */}
        <div className="px-6 py-4 border-b border-[#242430] flex items-center justify-between">
          <div className="flex items-center gap-2.5">
            <Laptop size={18} style={{ color: activeAccent.hex }} />
            <h2 className="font-bold text-sm text-white">Connect to Harmonix Mobile</h2>
          </div>
          <button
            onClick={onClose}
            className="p-1.5 rounded-full text-gray-400 hover:text-white hover:bg-[#22222E] transition-colors cursor-pointer"
          >
            <X size={16} />
          </button>
        </div>

        {linkedSuccess ? (
          /* Success Screen */
          <div className="p-12 flex flex-col items-center justify-center text-center space-y-4">
            <div className="w-16 h-16 rounded-full bg-emerald-500/20 text-emerald-400 flex items-center justify-center animate-bounce">
              <CheckCircle2 size={36} />
            </div>
            <h3 className="text-xl font-extrabold text-white">Device Linked Successfully!</h3>
            <p className="text-xs text-gray-400 max-w-sm">
              Logged in as <strong className="text-white">{linkedUser?.displayName || 'Harmonix User'}</strong>. Your library, playlists, and favorites are now syncing with your desktop.
            </p>
          </div>
        ) : (
          <div className="p-6 md:p-8 flex flex-col md:flex-row items-center gap-8">
            {/* Left Column: Instructions */}
            <div className="flex-1 space-y-6">
              <div>
                <h3 className="text-lg md:text-xl font-extrabold text-white tracking-tight">
                  Use Harmonix on your phone to connect
                </h3>
                <p className="text-xs text-gray-400 mt-1">
                  Connect your desktop app without typing passwords.
                </p>
              </div>

              {/* Instructions steps */}
              <div className="space-y-3.5 text-xs text-gray-300">
                <div className="flex items-start gap-3">
                  <div className="w-6 h-6 rounded-full bg-[#20202A] text-white flex items-center justify-center font-bold text-xs flex-shrink-0">
                    1
                  </div>
                  <div className="leading-relaxed">
                    Open <strong className="text-white">Harmonix</strong> on your phone.
                  </div>
                </div>

                <div className="flex items-start gap-3">
                  <div className="w-6 h-6 rounded-full bg-[#20202A] text-white flex items-center justify-center font-bold text-xs flex-shrink-0">
                    2
                  </div>
                  <div className="leading-relaxed">
                    Go to <strong className="text-white">Settings</strong> → <strong className="text-white">Linked Devices</strong>.
                  </div>
                </div>

                <div className="flex items-start gap-3">
                  <div className="w-6 h-6 rounded-full bg-[#20202A] text-white flex items-center justify-center font-bold text-xs flex-shrink-0">
                    3
                  </div>
                  <div className="leading-relaxed">
                    Tap <strong className="text-white">Link Device</strong> and scan this QR code or enter the code below.
                  </div>
                </div>
              </div>

              {/* Auth Required Notice */}
              {authRequiredNotice && (
                <div className="p-3 bg-amber-500/10 border border-amber-500/20 rounded-xl flex items-center gap-2 text-xs text-amber-400 font-semibold">
                  <AlertCircle size={16} className="flex-shrink-0" />
                  <span>{authRequiredNotice}</span>
                </div>
              )}

              {/* Error Banner */}
              {error && (
                <div className="p-3 bg-red-500/10 border border-red-500/20 rounded-xl flex items-center gap-2 text-xs text-red-400">
                  <AlertCircle size={15} className="flex-shrink-0" />
                  <span>{error}</span>
                </div>
              )}

              {/* Alternative Sign In Buttons */}
              <div className="pt-2 border-t border-[#242430] flex flex-wrap items-center gap-2.5">
                <button
                  type="button"
                  onClick={handleGoogleClick}
                  disabled={busyGoogle}
                  className="flex items-center gap-2 px-3.5 py-2 rounded-xl bg-[#1C1C24] hover:bg-[#252530] border border-[#2E2E3C] text-xs font-semibold text-gray-200 hover:text-white transition-all cursor-pointer"
                >
                  <svg className="w-3.5 h-3.5" viewBox="0 0 24 24">
                    <path
                      fill="#4285F4"
                      d="M22.56 12.25c0-.78-.07-1.53-.2-2.25H12v4.26h5.92c-.26 1.37-1.04 2.53-2.21 3.31v2.77h3.57c2.08-1.92 3.28-4.74 3.28-8.09z"
                    />
                    <path
                      fill="#34A853"
                      d="M12 23c2.97 0 5.46-.98 7.28-2.66l-3.57-2.77c-.98.66-2.23 1.06-3.71 1.06-2.86 0-5.29-1.93-6.16-4.53H2.18v2.84C3.99 20.53 7.7 23 12 23z"
                    />
                    <path
                      fill="#FBBC05"
                      d="M5.84 14.09c-.22-.66-.35-1.36-.35-2.09s.13-1.43.35-2.09V7.06H2.18C1.43 8.55 1 10.22 1 12s.43 3.45 1.18 4.94l2.85-2.22.81-.63z"
                    />
                    <path
                      fill="#EA4335"
                      d="M12 5.38c1.62 0 3.06.56 4.21 1.64l3.15-3.15C17.45 2.09 14.97 1 12 1 7.7 1 3.99 3.47 2.18 7.06l3.66 2.84c.87-2.6 3.3-4.52 6.16-4.52z"
                    />
                  </svg>
                  <span>{busyGoogle ? 'Signing in...' : 'Google'}</span>
                </button>

                <button
                  type="button"
                  onClick={() => {
                    onClose();
                    if (onOpenEmailAuth) onOpenEmailAuth();
                    else openAuthModal();
                  }}
                  className="flex items-center gap-2 px-3.5 py-2 rounded-xl bg-[#1C1C24] hover:bg-[#252530] border border-[#2E2E3C] text-xs font-semibold text-gray-300 hover:text-white transition-all cursor-pointer"
                >
                  <Mail size={14} />
                  <span>Email & Password</span>
                </button>

                <button
                  type="button"
                  onClick={() => setLinkMode(linkMode === 'qr' ? 'code_input' : 'qr')}
                  className="text-xs font-bold text-gray-400 hover:text-white underline cursor-pointer ml-auto"
                >
                  {linkMode === 'qr' ? 'Use 6-digit code' : 'Use QR Code'}
                </button>
              </div>
            </div>

            {/* Right Column: QR Code or Code Entry */}
            <div className="w-72 flex flex-col items-center justify-center bg-[#1A1A22] border border-[#2A2A38] rounded-2xl p-6 shadow-xl flex-shrink-0">
              {linkMode === 'qr' ? (
                <>
                  {/* QR Card */}
                  <div className="relative w-52 h-52 bg-white rounded-2xl p-3 shadow-2xl flex items-center justify-center overflow-hidden">
                    {loading ? (
                      <RefreshCw size={28} className="animate-spin text-gray-600" />
                    ) : session?.qrSvg ? (
                      <div
                        className="w-full h-full [&>svg]:w-full [&>svg]:h-full"
                        dangerouslySetInnerHTML={{ __html: session.qrSvg }}
                      />
                    ) : (
                      <QrCode size={120} className="text-black" />
                    )}

                    {/* Center badge */}
                    <div
                      className="absolute w-8 h-8 rounded-lg flex items-center justify-center text-white shadow-md border-2 border-white pointer-events-none"
                      style={{ background: activeAccent.hex }}
                    >
                      <span className="font-black text-xs">H</span>
                    </div>
                  </div>

                  {/* 6-digit Code under QR */}
                  {session?.pairingCode && (
                    <div className="mt-4 flex items-center gap-2">
                      <div className="px-3 py-1 bg-[#121216] border border-[#2E2E3C] rounded-lg font-mono text-sm font-bold text-white tracking-wider">
                        {session.pairingCode}
                      </div>
                      <button
                        type="button"
                        onClick={handleCopyCode}
                        className="p-1.5 rounded-lg bg-[#22222E] hover:bg-[#2C2C3A] text-gray-300 hover:text-white transition-colors cursor-pointer"
                        title="Copy pairing code"
                      >
                        {copiedCode ? <Check size={14} className="text-emerald-400" /> : <Copy size={14} />}
                      </button>
                    </div>
                  )}

                  {/* Refresh Button */}
                  <button
                    type="button"
                    onClick={initSession}
                    disabled={loading}
                    className="mt-3 flex items-center gap-1.5 text-[11px] text-gray-400 hover:text-white transition-colors cursor-pointer"
                  >
                    <RefreshCw size={12} className={loading ? 'animate-spin' : ''} />
                    <span>Refresh Code</span>
                  </button>
                </>
              ) : (
                /* Manual Code Entry Form */
                <form onSubmit={handleManualCodeSubmit} className="w-full space-y-4">
                  <div className="text-center">
                    <KeyRound size={24} style={{ color: activeAccent.hex }} className="mx-auto mb-2" />
                    <div className="font-bold text-xs text-white">Enter Pairing Code</div>
                    <div className="text-[11px] text-gray-400 mt-0.5">
                      Enter the code shown on your phone
                    </div>
                  </div>

                  <input
                    type="text"
                    value={manualCode}
                    onChange={(e) => setManualCode(e.target.value.toUpperCase())}
                    placeholder="HX-123-456"
                    className="w-full h-11 bg-[#121216] border border-[#2E2E3C] focus:border-red-500 rounded-xl text-center font-mono text-base font-bold text-white tracking-widest outline-none"
                  />

                  <button
                    type="submit"
                    disabled={busyCode || !manualCode.trim()}
                    className="w-full h-10 rounded-xl text-xs font-bold text-white shadow-xl transition-all hover:scale-105 active:scale-95 disabled:opacity-50 cursor-pointer"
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
