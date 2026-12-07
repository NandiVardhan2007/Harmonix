import React, { useRef, useState } from 'react';
import {
  Button,
  Checkbox,
  Description,
  FieldError,
  Form,
  InputOTP,
  Label,
  Link,
  REGEXP_ONLY_DIGITS,
  Spinner,
  Surface,
} from '@heroui/react';
import {
  AlertCircle,
  ArrowLeft,
  CheckCircle2,
  Eye,
  EyeOff,
  KeyRound,
  Lock,
  Mail,
  QrCode,
  ShieldCheck,
  User,
  X,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { useTheme } from '../context/ThemeContext';
import { DiagnosticsService } from '../services/diagnostics';
import { StorageService } from '../services/storage';
import GoogleLogo from './GoogleLogo';

const MODE_META = {
  sign_in: {
    title: 'Welcome to Harmonix',
    subtitle: 'Sign in to sync your library and sessions across Mobile and Desktop.',
    cta: 'Sign In',
    pending: 'Signing in...',
  },
  sign_up: {
    title: 'Create your account',
    subtitle: 'Sync playlists, taste recommendations, and live status with friends.',
    cta: 'Create Account',
    pending: 'Creating account...',
    backTo: 'sign_in',
  },
  signup_otp: {
    title: 'Verify your email',
    subtitle: 'Enter the 6-digit verification code sent to your inbox.',
    cta: 'Verify Email',
    pending: 'Verifying...',
    backTo: 'sign_up',
    step: 2,
    totalSteps: 2,
  },
  forgot_password: {
    title: 'Reset password',
    subtitle: "Enter your account email and we'll send a 6-digit recovery code.",
    cta: 'Send Recovery Code',
    pending: 'Sending code...',
    backTo: 'sign_in',
    step: 1,
    totalSteps: 2,
  },
  forgot_confirm: {
    title: 'Set new password',
    subtitle: 'Confirm your 6-digit recovery code and choose a new password.',
    cta: 'Update Password',
    pending: 'Updating...',
    backTo: 'forgot_password',
    step: 2,
    totalSteps: 2,
  },
};

const INPUT_CLASS =
  'w-full h-11 pl-10 pr-10 bg-white/[0.04] hover:bg-white/[0.06] border border-white/[0.10] focus:border-accent rounded-[12px] text-[13px] text-white placeholder-white/35 outline-none transition-colors';

function formatOtpTargetEmail(rawEmail, isReset) {
  const trimmed = String(rawEmail || '').trim();
  if (!trimmed) return 'your email';
  if (!isReset) return trimmed;
  const atIndex = trimmed.indexOf('@');
  if (atIndex <= 0) return trimmed;
  const local = trimmed.slice(0, atIndex);
  const domainPart = trimmed.slice(atIndex); // includes '@' + domain
  return local.length > 4 ? `****${local.slice(-4)}${domainPart}` : `${local}${domainPart}`;
}

export default function AuthModal({ onClose }) {
  const {
    signInWithEmail,
    registerWithEmail,
    confirmSignupOtp,
    resendSignupOtp,
    sendPasswordReset,
    confirmPasswordReset,
    signInWithGoogle,
    openLinkedDevicesModal,
    authRequiredNotice,
  } = useAuth();
  const { activeAccent } = useTheme();

  const [mode, setMode] = useState('sign_in');
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [otp, setOtp] = useState('');
  const [showPassword, setShowPassword] = useState(false);

  const [agreedToTerms, setAgreedToTerms] = useState(() =>
    Boolean(StorageService.getSettings().termsAccepted),
  );
  const [agreementError, setAgreementError] = useState(false);
  const [diagnosticsConsent, setDiagnosticsConsent] = useState(() =>
    Boolean(StorageService.getSettings().diagnosticsConsent),
  );

  const [busy, setBusy] = useState(false);
  const [resending, setResending] = useState(false);
  const [error, setError] = useState(null);
  const [info, setInfo] = useState(null);
  const passwordInputRef = useRef(null);

  const meta = MODE_META[mode] || MODE_META.sign_in;
  const isOtpMode = mode === 'signup_otp' || mode === 'forgot_confirm';
  const isResetConfirm = mode === 'forgot_confirm';
  const isOtpInvalid =
    isOtpMode &&
    Boolean(error) &&
    (mode === 'signup_otp' || otp.length < 6 || /code|otp|expired|invalid/i.test(error));

  const slotClass =
    'h-11 flex-1 rounded-[12px] border border-border/80 bg-default text-base font-bold text-foreground transition-all data-[active=true]:border-accent data-[active=true]:bg-accent-soft data-[invalid=true]:border-danger';

  const clearMessages = () => {
    setError(null);
    setInfo(null);
  };

  const handleSwitchMode = (newMode) => {
    setMode(newMode);
    setPassword('');
    setConfirmPassword('');
    setAgreementError(false);
    clearMessages();
  };

  const handleDiagnosticsConsentChange = (selected) => {
    setDiagnosticsConsent(selected);
    const current = StorageService.getSettings();
    StorageService.saveSettings({
      ...current,
      diagnosticsConsent: selected,
      diagnosticsUpdatedAt: Date.now(),
    });
    if (selected) {
      DiagnosticsService.flushQueuedReports();
    }
    clearMessages();
  };

  const verifySignupCode = async (codeValue) => {
    const cleanCode = String(codeValue || '').trim();
    if (cleanCode.length !== 6) {
      setError('Please enter all 6 digits');
      return;
    }
    setBusy(true);
    const res = await confirmSignupOtp(email, cleanCode);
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
  };

  const handleResendOtp = async (e) => {
    e.preventDefault();
    if (busy || resending || !email.trim()) return;
    clearMessages();
    setResending(true);
    const res =
      mode === 'forgot_confirm'
        ? await sendPasswordReset(email)
        : await resendSignupOtp(email);
    setResending(false);
    if (res.success) {
      setOtp('');
      setInfo(`Sent a fresh 6-digit code to ${formatOtpTargetEmail(email, isResetConfirm)}.`);
    } else {
      setError(res.error || 'Could not resend verification code');
    }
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
        setConfirmPassword('');
        setMode('forgot_confirm');
        setInfo('6-digit recovery code sent! Check your email.');
      } else {
        setError(res.error);
      }
      return;
    }

    if (mode === 'forgot_confirm') {
      if (otp.trim().length !== 6) {
        setError('Please enter all 6 digits from your recovery email');
        return;
      }
      if (password.length < 6) {
        setError('New password must be at least 6 characters');
        return;
      }
      if (password !== confirmPassword) {
        setError('New passwords do not match');
        return;
      }
      setBusy(true);
      const res = await confirmPasswordReset(email, otp, password);
      setBusy(false);
      if (res.success) {
        setOtp('');
        setPassword('');
        setConfirmPassword('');
        setMode('sign_in');
        setInfo('Password updated! Sign in with your new password.');
      } else {
        setError(res.error);
      }
      return;
    }

    if (mode === 'signup_otp') {
      await verifySignupCode(otp);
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
      if (!agreedToTerms) {
        setAgreementError(true);
        setError('You must accept the User Agreement to create an account');
        return;
      }
      const currentSettings = StorageService.getSettings();
      StorageService.saveSettings({
        ...currentSettings,
        termsAccepted: true,
        termsAcceptedAt: Date.now(),
        diagnosticsConsent,
        diagnosticsUpdatedAt: Date.now(),
      });
      if (diagnosticsConsent) {
        DiagnosticsService.flushQueuedReports();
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
    <div className="fixed inset-0 z-50 bg-black/65 backdrop-blur-xl flex items-center justify-center p-4 select-none">
      {/* Outer Concentric Translucent Sheet: rounded-[34px] with 20px padding */}
      <div className="apple-sheet rounded-[34px] w-full max-w-[440px] max-h-[92vh] overflow-y-auto scrollbar-none flex flex-col relative p-5">
        {/* Top Wayfinding Bar */}
        <div className="flex items-center justify-between min-h-8 mb-1">
          {meta.backTo ? (
            <button
              type="button"
              onClick={() => handleSwitchMode(meta.backTo)}
              className="apple-tactile flex items-center gap-1.5 px-3 py-1.5 rounded-full bg-white/[0.06] hover:bg-white/[0.11] border border-white/[0.10] text-xs font-medium text-white/80 hover:text-white cursor-pointer"
            >
              <ArrowLeft size={14} />
              <span>Back</span>
            </button>
          ) : (
            <div className="w-8" />
          )}

          {meta.totalSteps ? (
            <div className="flex items-center gap-1.5" aria-label={`Step ${meta.step} of ${meta.totalSteps}`}>
              {Array.from({ length: meta.totalSteps }).map((_, idx) => (
                <span
                  key={idx}
                  className={`h-1.5 rounded-full transition-all duration-200 ${
                    idx + 1 === meta.step ? 'w-5 bg-white' : 'w-1.5 bg-white/25'
                  }`}
                />
              ))}
            </div>
          ) : (
            <div />
          )}

          <button
            type="button"
            onClick={onClose}
            aria-label="Close"
            className="apple-tactile w-8 h-8 rounded-full bg-white/[0.06] hover:bg-white/[0.12] border border-white/[0.08] flex items-center justify-center text-white/60 hover:text-white cursor-pointer"
          >
            <X size={15} />
          </button>
        </div>

        {/* Content Body */}
        <div key={mode} className="apple-auth-step flex flex-col items-center px-1 pb-2">
          {/* Concentric Circular Focal Emblem */}
          <div className="relative w-24 h-24 rounded-full border border-white/[0.07] bg-white/[0.02] flex items-center justify-center mb-3 shadow-inner">
            <div
              className="w-[70px] h-[70px] rounded-full border border-white/[0.11] flex items-center justify-center"
              style={{
                background: `radial-gradient(circle, ${activeAccent.hex}22 0%, rgba(255,255,255,0.03) 72%)`,
              }}
            >
              <div className="w-12 h-12 rounded-full bg-black/85 border border-white/15 shadow-lg flex items-center justify-center">
                {mode === 'signup_otp' ? (
                  <ShieldCheck size={22} style={{ color: activeAccent.hex }} />
                ) : mode === 'forgot_password' || mode === 'forgot_confirm' ? (
                  <KeyRound size={21} style={{ color: activeAccent.hex }} />
                ) : (
                  <svg viewBox="0 0 100 100" className="w-7 h-7" aria-hidden="true">
                    <rect x="20" y="23" width="14" height="54" rx="7" fill="#FFFFFF" />
                    <rect x="66" y="23" width="14" height="54" rx="7" fill="#FFFFFF" />
                    <path
                      d="M40 37L40 63L60 50Z"
                      fill={activeAccent.hex}
                      stroke={activeAccent.hex}
                      strokeWidth="4"
                      strokeLinejoin="round"
                    />
                  </svg>
                )}
              </div>
            </div>
          </div>

          <h2 className="text-[22px] font-bold text-white tracking-[-0.025em] leading-[1.15] text-center">
            {meta.title}
          </h2>
          <p className="text-[12.5px] leading-[1.45] text-white/60 mt-1.5 text-center max-w-[330px]">
            {meta.subtitle}
          </p>

          {/* Banners */}
          {authRequiredNotice && (
            <div className="w-full mt-4 p-3 rounded-[16px] bg-amber-500/12 border border-amber-400/25 flex items-center gap-2.5 text-xs text-amber-300 font-medium">
              <AlertCircle size={15} className="flex-shrink-0" />
              <span>{authRequiredNotice}</span>
            </div>
          )}

          {error && !isOtpInvalid && (
            <div className="w-full mt-4 p-3 rounded-[16px] bg-red-500/12 border border-red-400/25 flex items-center gap-2.5 text-xs text-red-300 font-medium">
              <AlertCircle size={15} className="flex-shrink-0" />
              <span>{error}</span>
            </div>
          )}

          {info && (
            <div className="w-full mt-4 p-3 rounded-[16px] bg-emerald-500/12 border border-emerald-400/25 flex items-center gap-2.5 text-xs text-emerald-300 font-medium">
              <CheckCircle2 size={15} className="flex-shrink-0" />
              <span>{info}</span>
            </div>
          )}

          {/* Concentric Quick QR Pairing Card */}
          {(mode === 'sign_in' || mode === 'sign_up') && (
            <div className="w-full mt-5">
              <button
                type="button"
                onClick={() => {
                  onClose();
                  openLinkedDevicesModal();
                }}
                className="apple-concentric-card apple-tactile w-full p-2.5 rounded-[18px] hover:bg-white/[0.07] flex items-center justify-between text-xs font-semibold text-white group cursor-pointer"
              >
                <div className="flex items-center gap-3">
                  <div className="w-10 h-10 rounded-full border border-white/[0.12] bg-white/[0.04] flex items-center justify-center">
                    <div
                      className="w-7 h-7 rounded-full flex items-center justify-center text-white shadow-sm"
                      style={{ background: activeAccent.hex }}
                    >
                      <QrCode size={14} />
                    </div>
                  </div>
                  <div className="text-left">
                    <div className="text-[13px] font-semibold text-white">Link with Phone</div>
                    <div className="text-[11px] text-white/50 font-normal">
                      Instant QR or pairing code sign-in
                    </div>
                  </div>
                </div>
                <span className="text-[11px] text-white/55 group-hover:text-white pr-2 transition-colors">
                  Pair &rarr;
                </span>
              </button>

              <div className="flex items-center my-4">
                <div className="flex-1 h-[1px] bg-white/[0.08]" />
                <span className="px-3 text-[10px] uppercase tracking-[0.08em] font-semibold text-white/40">
                  Or continue with
                </span>
                <div className="flex-1 h-[1px] bg-white/[0.08]" />
              </div>
            </div>
          )}

          {/* Main Form */}
          <Form
            onSubmit={handleSubmit}
            className={`w-full flex flex-col gap-3.5 ${
              mode === 'sign_in' || mode === 'sign_up' ? 'mt-0' : 'mt-5'
            }`}
          >
            {/* Concentric Credential Fields Card for non-OTP modes */}
            {!isOtpMode && (
              <div className="apple-concentric-card rounded-[18px] p-4 flex flex-col gap-3">
                {mode === 'sign_up' && (
                  <div>
                    <label className="text-[11px] font-semibold text-white/65 tracking-[0.01em] block mb-1.5">
                      Full Name
                    </label>
                    <div className="relative flex items-center">
                      <User size={15} className="absolute left-3.5 text-white/40 pointer-events-none" />
                      <input
                        type="text"
                        value={name}
                        onChange={(e) => {
                          setName(e.target.value);
                          clearMessages();
                        }}
                        placeholder="Your Name"
                        className={INPUT_CLASS}
                      />
                    </div>
                  </div>
                )}

                <div>
                  <label className="text-[11px] font-semibold text-white/65 tracking-[0.01em] block mb-1.5">
                    Email Address
                  </label>
                  <div className="relative flex items-center">
                    <Mail size={15} className="absolute left-3.5 text-white/40 pointer-events-none" />
                    <input
                      type="email"
                      value={email}
                      onChange={(e) => {
                        setEmail(e.target.value);
                        clearMessages();
                      }}
                      placeholder="name@example.com"
                      className={INPUT_CLASS}
                    />
                  </div>
                </div>

                {(mode === 'sign_in' || mode === 'sign_up') && (
                  <div>
                    <div className="flex items-center justify-between mb-1.5">
                      <label className="text-[11px] font-semibold text-white/65 tracking-[0.01em]">
                        Password
                      </label>
                      {mode === 'sign_in' && (
                        <button
                          type="button"
                          onClick={() => handleSwitchMode('forgot_password')}
                          className="text-[11px] font-medium text-white/55 hover:text-white transition-colors cursor-pointer"
                        >
                          Forgot password?
                        </button>
                      )}
                    </div>
                    <div className="relative flex items-center">
                      <Lock size={15} className="absolute left-3.5 text-white/40 pointer-events-none" />
                      <input
                        type={showPassword ? 'text' : 'password'}
                        value={password}
                        onChange={(e) => {
                          setPassword(e.target.value);
                          clearMessages();
                        }}
                        placeholder="••••••••"
                        className={INPUT_CLASS}
                      />
                      <button
                        type="button"
                        onClick={() => setShowPassword(!showPassword)}
                        aria-label={showPassword ? 'Hide password' : 'Show password'}
                        className="absolute right-3 text-white/45 hover:text-white transition-colors cursor-pointer"
                      >
                        {showPassword ? <EyeOff size={15} /> : <Eye size={15} />}
                      </button>
                    </div>
                  </div>
                )}

                {mode === 'sign_up' && (
                  <div>
                    <label className="text-[11px] font-semibold text-white/65 tracking-[0.01em] block mb-1.5">
                      Confirm Password
                    </label>
                    <div className="relative flex items-center">
                      <Lock size={15} className="absolute left-3.5 text-white/40 pointer-events-none" />
                      <input
                        type={showPassword ? 'text' : 'password'}
                        value={confirmPassword}
                        onChange={(e) => {
                          setConfirmPassword(e.target.value);
                          clearMessages();
                        }}
                        placeholder="••••••••"
                        className={INPUT_CLASS}
                      />
                    </div>
                  </div>
                )}
              </div>
            )}

            {/* Sign-Up Agreement & Diagnostics HeroUI v3 Checkboxes in Concentric Surface */}
            {mode === 'sign_up' && (
              <Surface className="flex w-full flex-col gap-3 rounded-[18px] border border-white/[0.10] bg-white/[0.03] p-4">
                <Checkbox
                  id="signup-user-agreement"
                  isInvalid={agreementError}
                  isRequired
                  isSelected={agreedToTerms}
                  name="userAgreement"
                  variant="secondary"
                  onChange={(selected) => {
                    setAgreedToTerms(selected);
                    setAgreementError(false);
                    clearMessages();
                  }}
                >
                  <Checkbox.Content className="items-start gap-3">
                    <Checkbox.Control className="mt-0.5 border border-border/80 bg-default data-[selected=true]:border-accent before:bg-accent">
                      <Checkbox.Indicator />
                    </Checkbox.Control>
                    <span className="text-xs font-medium leading-relaxed text-foreground">
                      I accept the Harmonix User Agreement
                    </span>
                  </Checkbox.Content>
                  {agreementError ? (
                    <FieldError>You must accept the user agreement to continue</FieldError>
                  ) : (
                    <Description className="text-[11px] text-muted">
                      Required to create an account and sync your library safely across devices.
                    </Description>
                  )}
                </Checkbox>

                <Checkbox
                  id="signup-diagnostics-consent"
                  isSelected={diagnosticsConsent}
                  name="diagnosticsConsent"
                  variant="secondary"
                  onChange={handleDiagnosticsConsentChange}
                >
                  <Checkbox.Content className="items-start gap-3">
                    <Checkbox.Control className="mt-0.5 border border-border/80 bg-default data-[selected=true]:border-accent before:bg-accent">
                      <Checkbox.Indicator />
                    </Checkbox.Control>
                    <span className="text-xs font-medium leading-relaxed text-foreground">
                      Share crash logs &amp; diagnostics for improvements
                    </span>
                  </Checkbox.Content>
                  <Description className="text-[11px] text-muted">
                    Helps fix playback crashes and improve app stability. No passwords or personal library data are collected.
                  </Description>
                </Checkbox>
              </Surface>
            )}

            {/* OTP Verification / Recovery Code HeroUI v3 Surface */}
            {isOtpMode && (
              <Surface className="flex w-full flex-col gap-3 rounded-[18px] border border-white/[0.10] bg-white/[0.04] p-4">
                <div className="flex flex-col gap-1">
                  <Label isDisabled={busy}>
                    {isResetConfirm ? 'Recovery code' : 'Verification code'}
                  </Label>
                  <Description>
                    We&apos;ve sent a 6-digit code to{' '}
                    <span className="font-medium text-foreground">
                      {formatOtpTargetEmail(email, isResetConfirm)}
                    </span>
                  </Description>
                </div>

                <InputOTP
                  aria-describedby={isOtpInvalid ? 'otp-error' : undefined}
                  autoFocus
                  className="w-full justify-center py-1"
                  inputMode="numeric"
                  isDisabled={busy}
                  isInvalid={isOtpInvalid}
                  maxLength={6}
                  name="otp"
                  pasteTransformer={(pasted) => pasted.replace(/\D/g, '').slice(0, 6)}
                  pattern={REGEXP_ONLY_DIGITS}
                  textAlign="center"
                  value={otp}
                  variant="secondary"
                  onChange={(val) => {
                    setOtp(val);
                    clearMessages();
                  }}
                  onComplete={(completedCode) => {
                    if (mode === 'signup_otp' && !busy) {
                      verifySignupCode(completedCode);
                    } else if (isResetConfirm) {
                      passwordInputRef.current?.focus();
                    }
                  }}
                >
                  <InputOTP.Group className="flex-1">
                    <InputOTP.Slot className={slotClass} index={0} />
                    <InputOTP.Slot className={slotClass} index={1} />
                    <InputOTP.Slot className={slotClass} index={2} />
                  </InputOTP.Group>
                  <InputOTP.Separator className="bg-border" />
                  <InputOTP.Group className="flex-1">
                    <InputOTP.Slot className={slotClass} index={3} />
                    <InputOTP.Slot className={slotClass} index={4} />
                    <InputOTP.Slot className={slotClass} index={5} />
                  </InputOTP.Group>
                </InputOTP>

                <span className="field-error" data-visible={isOtpInvalid} id="otp-error">
                  {isOtpInvalid ? error : ''}
                </span>

                <div className="flex items-center justify-between gap-2 px-1 pt-0.5 text-sm">
                  <p className="text-muted">
                    {otp.length > 0 && otp.length < 6
                      ? `${otp.length}/6 digits`
                      : "Didn't receive a code?"}
                  </p>
                  <div className="flex items-center gap-3">
                    {otp.length > 0 && (
                      <button
                        type="button"
                        onClick={() => {
                          setOtp('');
                          clearMessages();
                        }}
                        className="text-xs font-medium text-foreground underline cursor-pointer"
                      >
                        Clear
                      </button>
                    )}
                    <Link
                      className="text-sm text-foreground underline cursor-pointer"
                      href="#"
                      onClick={handleResendOtp}
                    >
                      {resending ? 'Sending...' : 'Resend'}
                    </Link>
                  </div>
                </div>
              </Surface>
            )}

            {/* Reset Password Fields Card */}
            {isResetConfirm && (
              <div className="apple-concentric-card rounded-[18px] p-4 flex flex-col gap-3">
                <div>
                  <label className="text-[11px] font-semibold text-white/65 tracking-[0.01em] block mb-1.5">
                    New Password (min 6 chars)
                  </label>
                  <div className="relative flex items-center">
                    <Lock size={15} className="absolute left-3.5 text-white/40 pointer-events-none" />
                    <input
                      ref={passwordInputRef}
                      type={showPassword ? 'text' : 'password'}
                      value={password}
                      onChange={(e) => {
                        setPassword(e.target.value);
                        clearMessages();
                      }}
                      placeholder="••••••••"
                      className={INPUT_CLASS}
                    />
                    <button
                      type="button"
                      onClick={() => setShowPassword(!showPassword)}
                      aria-label={showPassword ? 'Hide password' : 'Show password'}
                      className="absolute right-3 text-white/45 hover:text-white transition-colors cursor-pointer"
                    >
                      {showPassword ? <EyeOff size={15} /> : <Eye size={15} />}
                    </button>
                  </div>
                </div>

                <div>
                  <label className="text-[11px] font-semibold text-white/65 tracking-[0.01em] block mb-1.5">
                    Confirm New Password
                  </label>
                  <div className="relative flex items-center">
                    <Lock size={15} className="absolute left-3.5 text-white/40 pointer-events-none" />
                    <input
                      type={showPassword ? 'text' : 'password'}
                      value={confirmPassword}
                      onChange={(e) => {
                        setConfirmPassword(e.target.value);
                        clearMessages();
                      }}
                      placeholder="••••••••"
                      className={INPUT_CLASS}
                    />
                  </div>
                </div>
              </div>
            )}

            {/* Primary Submit CTA */}
            <Button
              className="apple-tactile mt-1 w-full h-11 rounded-[16px] text-[13px] font-semibold shadow-lg"
              isDisabled={
                busy ||
                (mode === 'signup_otp' && otp.length !== 6) ||
                (mode === 'forgot_confirm' &&
                  (otp.length !== 6 || password.length < 6 || password !== confirmPassword))
              }
              isPending={busy}
              style={{ background: activeAccent.hex, color: '#FFFFFF' }}
              type="submit"
              variant="primary"
            >
              {busy ? (
                <>
                  <Spinner color="current" size="sm" />
                  <span>{meta.pending}</span>
                </>
              ) : (
                <span>{meta.cta}</span>
              )}
            </Button>
          </Form>

          {/* Forgot Password Helper Link */}
          {mode === 'forgot_password' && (
            <button
              type="button"
              onClick={() => handleSwitchMode('forgot_confirm')}
              className="mt-3 text-xs font-medium text-white/60 hover:text-white transition-colors cursor-pointer"
            >
              Already have a recovery code? Enter code
            </button>
          )}

          {/* Google Sign-In Section */}
          {(mode === 'sign_in' || mode === 'sign_up') && (
            <>
              <div className="w-full flex items-center my-4">
                <div className="flex-1 h-[1px] bg-white/[0.08]" />
                <span className="text-[10px] uppercase tracking-[0.08em] text-white/40 px-3 font-semibold">
                  or
                </span>
                <div className="flex-1 h-[1px] bg-white/[0.08]" />
              </div>

              <button
                type="button"
                onClick={handleGoogleSignIn}
                disabled={busy}
                className="apple-tactile w-full h-11 rounded-[16px] bg-white hover:bg-white/95 text-[#1F1F1F] text-[13px] font-semibold flex items-center justify-center gap-2.5 shadow-md disabled:opacity-50 cursor-pointer"
              >
                <GoogleLogo className="w-[18px] h-[18px]" />
                <span>Continue with Google</span>
              </button>
            </>
          )}

          {/* Mode Footer Wayfinding */}
          <div className="mt-5 text-center text-xs text-white/55">
            {mode === 'sign_up' || mode === 'signup_otp' ? (
              <>
                <span>Already have an account? </span>
                <button
                  type="button"
                  onClick={() => handleSwitchMode('sign_in')}
                  className="font-semibold text-white hover:underline cursor-pointer"
                >
                  Sign in
                </button>
              </>
            ) : mode === 'forgot_password' || mode === 'forgot_confirm' ? (
              <button
                type="button"
                onClick={() => handleSwitchMode('sign_in')}
                className="font-semibold text-white hover:underline cursor-pointer"
              >
                Back to Sign in
              </button>
            ) : (
              <>
                <span>New to Harmonix? </span>
                <button
                  type="button"
                  onClick={() => handleSwitchMode('sign_up')}
                  className="font-semibold text-white hover:underline cursor-pointer"
                >
                  Create one
                </button>
              </>
            )}
          </div>

          <div className="mt-2.5 text-[11px] text-white/40 text-center">
            Sign-in keeps your library synced across Mobile &amp; Desktop
          </div>
        </div>
      </div>
    </div>
  );
}
