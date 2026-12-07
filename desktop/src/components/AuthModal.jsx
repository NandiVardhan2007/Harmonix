import React, { useState } from 'react';
import {
  X,
  Mail,
  Lock,
  User,
  Eye,
  EyeOff,
  AlertCircle,
  CheckCircle2,
  Loader2,
  Sparkles,
  QrCode,
  Smartphone,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { useTheme } from '../context/ThemeContext';

export default function AuthModal({ onClose }) {
  const {
    signInWithEmail,
    registerWithEmail,
    confirmSignupOtp,
    sendPasswordReset,
    confirmPasswordReset,
    signInWithGoogle,
    openLinkedDevicesModal,
    authRequiredNotice,
  } = useAuth();
  const { activeAccent } = useTheme();

  const [mode, setMode] = useState('sign_in'); // 'sign_in' | 'sign_up' | 'signup_otp' | 'forgot_password' | 'forgot_confirm'
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [otp, setOtp] = useState('');
  const [showPassword, setShowPassword] = useState(false);

  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const [info, setInfo] = useState(null);

  const clearMessages = () => {
    setError(null);
    setInfo(null);
  };

  const handleSwitchMode = (newMode) => {
    setMode(newMode);
    clearMessages();
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    clearMessages();

    if (mode === 'forgot_password') {
      if (!email.trim()) {
        setError('Please enter your email address');
        return;
      }
      setBusy(true);
      const res = await sendPasswordReset(email);
      setBusy(false);
      if (res.success) {
        setOtp('');
        setPassword('');
        setMode('forgot_confirm');
        setInfo('6-digit recovery code sent! Check your email.');
      } else {
        setError(res.error);
      }
      return;
    }

    if (mode === 'forgot_confirm') {
      if (!otp.trim() || password.length < 6) {
        setError('Enter the 6-digit code and a new password (min 6 chars)');
        return;
      }
      setBusy(true);
      const res = await confirmPasswordReset(email, otp, password);
      setBusy(false);
      if (res.success) {
        setOtp('');
        setPassword('');
        setMode('sign_in');
        setInfo('Password updated! Sign in with your new password.');
      } else {
        setError(res.error);
      }
      return;
    }

    if (mode === 'signup_otp') {
      if (!otp.trim()) {
        setError('Please enter the 6-digit verification code');
        return;
      }
      setBusy(true);
      const res = await confirmSignupOtp(email, otp);
      setBusy(false);
      if (!res.success) {
        setError(res.error);
      } else if (res.needsSignIn) {
        setOtp('');
        setMode('sign_in');
        setInfo('Email verified! Please sign in.');
      } else {
        onClose();
      }
      return;
    }

    if (!email.trim() || !password) {
      setError('Please fill in all required fields');
      return;
    }

    if (mode === 'sign_up') {
      if (password.length < 6) {
        setError('Password must be at least 6 characters');
        return;
      }
      if (password !== confirmPassword) {
        setError('Passwords do not match');
        return;
      }
      setBusy(true);
      const res = await registerWithEmail(name, email, password);
      setBusy(false);
      if (!res.success) {
        setError(res.error);
      } else if (res.needsOtp) {
        setOtp('');
        setMode('signup_otp');
        setInfo(`We sent a 6-digit verification code to ${email.trim()}.`);
      } else {
        onClose();
      }
    } else {
      setBusy(true);
      const res = await signInWithEmail(email, password);
      setBusy(false);
      if (!res.success) {
        setError(res.error);
      } else {
        onClose();
      }
    }
  };

  const handleGoogleSignIn = async () => {
    clearMessages();
    setBusy(true);
    const res = await signInWithGoogle();
    setBusy(false);
    if (!res.success) {
      setError(res.error || 'Google sign-in could not be completed.');
    } else {
      onClose();
    }
  };

  return (
    <div className="fixed inset-0 z-50 bg-black/80 backdrop-blur-md flex items-center justify-center p-4 select-none animate-in fade-in duration-150">
      <div className="bg-[#141418] border border-[#282834] rounded-2xl w-full max-w-md overflow-hidden shadow-2xl flex flex-col relative">
        {/* Close Button */}
        <button
          onClick={onClose}
          className="absolute top-4 right-4 p-1.5 rounded-full text-gray-400 hover:text-white hover:bg-[#22222E] transition-colors z-10"
        >
          <X size={18} />
        </button>

        <div className="p-8 flex flex-col items-center">
          {/* Brand Mark Icon */}
          <div className="w-14 h-14 rounded-2xl bg-black border border-white/10 flex items-center justify-center mb-4 shadow-xl">
            <svg viewBox="0 0 100 100" className="w-10 h-10">
              <rect x="20" y="23" width="14" height="54" rx="7" fill="#FFFFFF" />
              <rect x="66" y="23" width="14" height="54" rx="7" fill="#FFFFFF" />
              <path d="M40 37L40 63L60 50Z" fill={activeAccent.hex} stroke={activeAccent.hex} strokeWidth="4" strokeLinejoin="round" />
            </svg>
          </div>

          <h2 className="text-2xl font-black text-white tracking-tight">Harmonix</h2>
          <p className="text-xs text-gray-400 mt-1 text-center">
            {mode === 'sign_up'
              ? 'Create your account to sync your music and playlists'
              : mode === 'signup_otp'
              ? `Enter the 6-digit verification code sent to ${email}`
              : mode === 'forgot_password'
              ? 'Enter your email to receive a 6-digit recovery code'
              : mode === 'forgot_confirm'
              ? `Enter the 6-digit code sent to ${email} and choose a new password`
              : 'Sign in to sync your library across Mobile & Desktop'}
          </p>

          {/* Auth Required Gate Notice */}
          {authRequiredNotice && (
            <div className="w-full mt-4 p-3 bg-amber-500/10 border border-amber-500/20 rounded-xl flex items-center gap-2.5 text-xs text-amber-400 font-semibold">
              <AlertCircle size={16} className="flex-shrink-0" />
              <span>{authRequiredNotice}</span>
            </div>
          )}

          {/* Feedback messages */}
          {error && (
            <div className="w-full mt-4 p-3 bg-red-500/10 border border-red-500/20 rounded-xl flex items-center gap-2.5 text-xs text-red-400">
              <AlertCircle size={16} className="flex-shrink-0" />
              <span>{error}</span>
            </div>
          )}

          {info && (
            <div className="w-full mt-4 p-3 bg-emerald-500/10 border border-emerald-500/20 rounded-xl flex items-center gap-2.5 text-xs text-emerald-400">
              <CheckCircle2 size={16} className="flex-shrink-0" />
              <span>{info}</span>
            </div>
          )}

          {/* WhatsApp Web Style Linked Devices Option */}
          {(mode === 'sign_in' || mode === 'sign_up') && (
            <div className="w-full mt-5">
              <button
                type="button"
                onClick={() => {
                  onClose();
                  openLinkedDevicesModal();
                }}
                className="w-full py-2.5 px-4 rounded-xl bg-gradient-to-r from-[#1E1E2A] to-[#171720] hover:from-[#262636] hover:to-[#1E1E2A] border border-[#343448] flex items-center justify-between text-xs font-bold text-white transition-all shadow-md group cursor-pointer"
              >
                <div className="flex items-center gap-2.5">
                  <div
                    className="w-7 h-7 rounded-lg flex items-center justify-center text-white shadow-sm"
                    style={{ background: activeAccent.hex }}
                  >
                    <QrCode size={15} />
                  </div>
                  <div className="text-left">
                    <div>Link with Phone (Scan QR)</div>
                    <div className="text-[10px] text-gray-400 font-normal">Fast WhatsApp-style pairing</div>
                  </div>
                </div>
                <span className="text-[11px] text-gray-400 group-hover:text-white group-hover:translate-x-0.5 transition-all">
                  Connect &rarr;
                </span>
              </button>

              <div className="flex items-center my-4">
                <div className="flex-1 h-[1px] bg-[#242432]" />
                <span className="px-3 text-[10px] uppercase tracking-wider font-semibold text-gray-500">
                  Or use email
                </span>
                <div className="flex-1 h-[1px] bg-[#242432]" />
              </div>
            </div>
          )}

          {/* Form */}
          <form onSubmit={handleSubmit} className="w-full mt-6 space-y-3.5">
            {mode === 'sign_up' && (
              <div>
                <label className="text-[11px] font-semibold text-gray-400 block mb-1">Name</label>
                <div className="relative flex items-center">
                  <User size={16} className="absolute left-3 text-gray-500 pointer-events-none" />
                  <input
                    type="text"
                    value={name}
                    onChange={(e) => {
                      setName(e.target.value);
                      clearMessages();
                    }}
                    placeholder="Your Name"
                    className="w-full h-10 pl-9 pr-3 bg-[#1C1C24] border border-[#2E2E3C] focus:border-red-500 rounded-xl text-xs text-white placeholder-gray-500 outline-none transition-all"
                  />
                </div>
              </div>
            )}

            <div>
              <label className="text-[11px] font-semibold text-gray-400 block mb-1">Email</label>
              <div className="relative flex items-center">
                <Mail size={16} className="absolute left-3 text-gray-500 pointer-events-none" />
                <input
                  type="email"
                  value={email}
                  onChange={(e) => {
                    setEmail(e.target.value);
                    clearMessages();
                  }}
                  placeholder="name@example.com"
                  className="w-full h-10 pl-9 pr-3 bg-[#1C1C24] border border-[#2E2E3C] focus:border-red-500 rounded-xl text-xs text-white placeholder-gray-500 outline-none transition-all"
                />
              </div>
            </div>

            {(mode === 'signup_otp' || mode === 'forgot_confirm') && (
              <div>
                <label className="text-[11px] font-semibold text-gray-400 block mb-1">
                  6-Digit Verification Code
                </label>
                <input
                  type="text"
                  inputMode="numeric"
                  maxLength={6}
                  value={otp}
                  onChange={(e) => {
                    setOtp(e.target.value.replace(/\D/g, ''));
                    clearMessages();
                  }}
                  placeholder="123456"
                  className="w-full h-10 px-3 bg-[#1C1C24] border border-[#2E2E3C] focus:border-red-500 rounded-xl text-sm tracking-[0.35em] text-center font-bold text-white placeholder-gray-500 outline-none transition-all"
                />
              </div>
            )}

            {(mode === 'sign_in' || mode === 'sign_up' || mode === 'forgot_confirm') && (
              <div>
                <div className="flex items-center justify-between mb-1">
                  <label className="text-[11px] font-semibold text-gray-400">
                    {mode === 'forgot_confirm' ? 'New Password (min 6 chars)' : 'Password'}
                  </label>
                  {mode === 'sign_in' && (
                    <button
                      type="button"
                      onClick={() => handleSwitchMode('forgot_password')}
                      className="text-[11px] text-gray-500 hover:text-gray-300 transition-colors"
                    >
                      Forgot password?
                    </button>
                  )}
                </div>
                <div className="relative flex items-center">
                  <Lock size={16} className="absolute left-3 text-gray-500 pointer-events-none" />
                  <input
                    type={showPassword ? 'text' : 'password'}
                    value={password}
                    onChange={(e) => {
                      setPassword(e.target.value);
                      clearMessages();
                    }}
                    placeholder="••••••••"
                    className="w-full h-10 pl-9 pr-9 bg-[#1C1C24] border border-[#2E2E3C] focus:border-red-500 rounded-xl text-xs text-white placeholder-gray-500 outline-none transition-all"
                  />
                  <button
                    type="button"
                    onClick={() => setShowPassword(!showPassword)}
                    className="absolute right-3 text-gray-500 hover:text-gray-300"
                  >
                    {showPassword ? <EyeOff size={15} /> : <Eye size={15} />}
                  </button>
                </div>
              </div>
            )}

            {mode === 'sign_up' && (
              <div>
                <label className="text-[11px] font-semibold text-gray-400 block mb-1">
                  Confirm Password
                </label>
                <div className="relative flex items-center">
                  <Lock size={16} className="absolute left-3 text-gray-500 pointer-events-none" />
                  <input
                    type={showPassword ? 'text' : 'password'}
                    value={confirmPassword}
                    onChange={(e) => {
                      setConfirmPassword(e.target.value);
                      clearMessages();
                    }}
                    placeholder="••••••••"
                    className="w-full h-10 pl-9 pr-3 bg-[#1C1C24] border border-[#2E2E3C] focus:border-red-500 rounded-xl text-xs text-white placeholder-gray-500 outline-none transition-all"
                  />
                </div>
              </div>
            )}

            {/* Primary Submit Button */}
            <button
              type="submit"
              disabled={busy}
              className="w-full h-10 rounded-xl text-xs font-bold text-white shadow-xl flex items-center justify-center gap-2 hover:scale-[1.02] active:scale-[0.98] transition-all disabled:opacity-50 mt-2 cursor-pointer"
              style={{ background: activeAccent.hex }}
            >
              {busy ? (
                <Loader2 size={16} className="animate-spin text-white" />
              ) : (
                <span>
                  {mode === 'sign_up'
                    ? 'Create Account'
                    : mode === 'signup_otp'
                    ? 'Verify Email'
                    : mode === 'forgot_password'
                    ? 'Send Recovery Code'
                    : mode === 'forgot_confirm'
                    ? 'Update Password'
                    : 'Sign In'}
                </span>
              )}
            </button>
          </form>

          {/* Divider */}
          <div className="w-full flex items-center my-4">
            <div className="flex-1 h-[1px] bg-[#242430]" />
            <span className="text-[11px] text-gray-500 px-3 font-medium">or</span>
            <div className="flex-1 h-[1px] bg-[#242430]" />
          </div>

          {/* Google Button */}
          <button
            type="button"
            onClick={handleGoogleSignIn}
            className="w-full h-10 rounded-xl bg-[#1C1C24] hover:bg-[#252530] border border-[#2E2E3C] text-xs font-semibold text-white flex items-center justify-center gap-2.5 transition-all cursor-pointer"
          >
            <svg className="w-4 h-4" viewBox="0 0 24 24">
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
            <span>Continue with Google</span>
          </button>

          {/* Mode Switcher */}
          <div className="mt-5 text-center text-xs text-gray-400">
            {mode === 'sign_up' || mode === 'signup_otp' ? (
              <>
                <span>Already have an account? </span>
                <button
                  type="button"
                  onClick={() => handleSwitchMode('sign_in')}
                  className="font-bold text-white hover:underline cursor-pointer"
                >
                  Sign in
                </button>
              </>
            ) : mode === 'forgot_password' || mode === 'forgot_confirm' ? (
              <button
                type="button"
                onClick={() => handleSwitchMode('sign_in')}
                className="font-bold text-white hover:underline cursor-pointer"
              >
                Back to Sign in
              </button>
            ) : (
              <>
                <span>New to Harmonix? </span>
                <button
                  type="button"
                  onClick={() => handleSwitchMode('sign_up')}
                  className="font-bold text-white hover:underline cursor-pointer"
                >
                  Create one
                </button>
              </>
            )}
          </div>

          {/* Playback Requirement Notice */}
          <div className="mt-3 text-[11px] text-gray-500 text-center">
            Sign-in is required to listen and sync music across devices
          </div>
        </div>
      </div>
    </div>
  );
}
