import React, { useEffect, useState } from 'react';
import { Music2, Mail, LockKeyhole, LoaderCircle } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import DeviceApprovalWait from './DeviceApprovalWait';

export default function AuthModal() {
  const { service, configured, approval } = useAuth();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [code, setCode] = useState('');
  const [mode, setMode] = useState('signin');
  const [provider, setProvider] = useState('email');
  const [step, setStep] = useState('credentials');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  useEffect(() => {
    const handleAuthError = (event) => setError(event.detail || 'Google sign-in could not be completed.');
    window.addEventListener('harmonix:auth-error', handleAuthError);
    return () => window.removeEventListener('harmonix:auth-error', handleAuthError);
  }, []);

  const run = async (operation) => {
    setBusy(true); setError(''); setNotice('');
    try { await operation(); } catch (err) { setError(err?.message || 'Sign-in failed. Try again.'); }
    finally { setBusy(false); }
  };

  const startApproval = async () => {
    await run(async () => { await service.startDesktopLogin(email); setStep('approval'); });
  };
  const submit = async (event) => {
    event.preventDefault();
    if (mode === 'signup') {
      return run(async () => {
        const result = await service.signUpWithEmail(email, password, approval?.status === 'approved' ? approval : undefined);
        if (!result.session) { setStep('signup-code'); setNotice('Check your email for the confirmation code.'); }
      });
    }
    if (!approval || !['pending', 'approved'].includes(approval.status)) return startApproval();
    await run(async () => {
      await service.signInWithEmail(email, password, approval);
    });
  };
  const continueGoogle = () => run(async () => {
    if (!approval || !['pending', 'approved'].includes(approval.status)) {
      await service.startDesktopLogin(email);
      setProvider('google');
      setStep('approval');
      return;
    }
    const result = await service.signInWithGoogle(email, approval);
    if (!result.url) throw new Error('Google sign-in could not be opened.');
    if (window.harmonixDesktop?.openExternal) await window.harmonixDesktop.openExternal(result.url);
    else window.location.assign(result.url);
  });
  const continueAfterApproval = (event) => provider === 'google' ? continueGoogle() : submit(event);
  const beginRecovery = () => run(async () => {
    await service.requestDesktopLoginEmailOtp(email, approval);
    setStep('recovery-code'); setNotice('A sign-in code was sent to your email.');
  });

  return (
    <div className="fixed inset-0 z-[100] flex items-center justify-center bg-[#0e0e10] px-5 py-8 text-white">
      <div className="w-full max-w-md space-y-6">
        <div className="text-center">
          <div className="mx-auto mb-4 flex h-14 w-14 items-center justify-center rounded-2xl bg-white text-black"><Music2 size={27} /></div>
          <p className="text-xs font-semibold uppercase tracking-[0.22em] text-white/45">Harmonix account</p>
          <h1 className="mt-2 text-2xl font-semibold">Sign in to continue</h1>
          <p className="mt-2 text-sm text-white/55">Approve this desktop on a trusted Android device first.</p>
        </div>
        {!configured ? <p className="rounded-xl border border-amber-300/20 bg-amber-300/10 p-4 text-sm text-amber-100">Account sign-in is not configured for this build.</p> : (
          <>
            {step === 'credentials' && <form onSubmit={submit} className="space-y-3">
              <label className="block text-xs text-white/55">Email address
                <span className="mt-1 flex items-center gap-2 rounded-xl border border-white/10 bg-white/[0.04] px-3"><Mail size={16} className="text-white/45" /><input type="email" autoComplete="email" required value={email} onChange={(event) => setEmail(event.target.value)} className="w-full bg-transparent py-3 text-sm outline-none" placeholder="you@example.com" /></span>
              </label>
              <label className="block text-xs text-white/55">Password
                <span className="mt-1 flex items-center gap-2 rounded-xl border border-white/10 bg-white/[0.04] px-3"><LockKeyhole size={16} className="text-white/45" /><input type="password" autoComplete={mode === 'signup' ? 'new-password' : 'current-password'} required minLength={mode === 'signup' ? 8 : undefined} value={password} onChange={(event) => setPassword(event.target.value)} className="w-full bg-transparent py-3 text-sm outline-none" placeholder={mode === 'signup' ? 'At least 8 characters' : 'Password'} /></span>
              </label>
              <button disabled={busy} className="flex w-full items-center justify-center gap-2 rounded-xl bg-white py-3 text-sm font-semibold text-black disabled:opacity-60">
                {busy && <LoaderCircle size={16} className="animate-spin" />}{mode === 'signup' ? 'Create account' : approval?.status === 'pending' ? 'Start secure sign-in' : 'Sign in'}
              </button>
              <button type="button" disabled={busy} onClick={() => setMode(mode === 'signin' ? 'signup' : 'signin')} className="w-full py-2 text-sm text-white/60 hover:text-white">{mode === 'signin' ? 'Create an account' : 'Already have an account? Sign in'}</button>
              {mode === 'signin' && <button type="button" disabled={busy || !email} onClick={() => run(async () => { await service.sendPasswordRecovery(email); setStep('forgot-code'); setNotice('Password recovery code sent.'); })} className="w-full py-1 text-xs text-white/45 hover:text-white/75 disabled:opacity-40">Forgot password?</button>}
              {approval?.request_id && <DeviceApprovalWait approval={approval} service={service} busy={busy} onContinue={submit} onRecover={beginRecovery} onCancel={() => run(async () => { await service.cancelDesktopLogin(approval); setStep('credentials'); })} />}
              <button type="button" disabled={busy || !email} onClick={continueGoogle} className="w-full rounded-xl border border-white/15 py-3 text-sm hover:bg-white/5 disabled:opacity-50">Continue with Google</button>
            </form>}
            {step === 'approval' && <DeviceApprovalWait approval={approval} service={service} busy={busy} onContinue={continueAfterApproval} onRecover={beginRecovery} onCancel={() => run(async () => { await service.cancelDesktopLogin(approval); setProvider('email'); setStep('credentials'); })} />}
            {(step === 'signup-code' || step === 'recovery-code') && <form onSubmit={(event) => { event.preventDefault(); run(() => step === 'signup-code' ? service.verifySignupOtp(email, code, approval) : service.verifyDesktopLoginEmailOtp(email, approval, code)); }} className="space-y-3">
              <label className="block text-sm">Email code<input inputMode="numeric" autoComplete="one-time-code" required value={code} onChange={(event) => setCode(event.target.value)} className="mt-2 w-full rounded-xl border border-white/10 bg-white/[0.04] px-3 py-3 outline-none" /></label>
              <button disabled={busy} className="w-full rounded-xl bg-white py-3 text-sm font-semibold text-black">Verify code</button>
            </form>}
            {step === 'forgot-code' && <form onSubmit={(event) => { event.preventDefault(); run(async () => { await service.verifyPasswordRecoveryOtp(email, code, password); setStep('credentials'); setNotice('Password updated. Sign in with your new password.'); }); }} className="space-y-3">
              <label className="block text-sm">Recovery code<input inputMode="numeric" autoComplete="one-time-code" required value={code} onChange={(event) => setCode(event.target.value)} className="mt-2 w-full rounded-xl border border-white/10 bg-white/[0.04] px-3 py-3 outline-none" /></label>
              <label className="block text-sm">New password<input type="password" autoComplete="new-password" minLength={8} required value={password} onChange={(event) => setPassword(event.target.value)} className="mt-2 w-full rounded-xl border border-white/10 bg-white/[0.04] px-3 py-3 outline-none" /></label>
              <button disabled={busy} className="w-full rounded-xl bg-white py-3 text-sm font-semibold text-black">Reset password</button>
            </form>}
            {notice && <p className="text-center text-sm text-emerald-200">{notice}</p>}
            {error && <p role="alert" className="text-center text-sm text-rose-300">{error}</p>}
          </>
        )}
      </div>
    </div>
  );
}
