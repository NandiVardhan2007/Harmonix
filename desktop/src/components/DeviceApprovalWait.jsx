import React, { useEffect } from 'react';
import { Smartphone, ShieldCheck } from 'lucide-react';

export default function DeviceApprovalWait({ approval, service, busy, onContinue, onRecover, onCancel }) {
  useEffect(() => {
    if (!approval?.request_id || approval.status !== 'pending') return undefined;
    let active = true;
    let timer;
    let delay = 2000;
    const check = async () => {
      try {
        const status = await service.refreshApproval(approval);
        if (active && status === 'pending') {
          timer = setTimeout(check, delay);
          delay = Math.min(Math.ceil(delay * 1.6), 10_000);
        }
      } catch {
        if (active) { timer = setTimeout(check, delay); delay = Math.min(Math.ceil(delay * 1.6), 10_000); }
      }
    };
    timer = setTimeout(check, delay);
    return () => { active = false; clearTimeout(timer); };
  }, [approval?.request_id, approval?.status, service]);
  return (
    <section className="rounded-2xl border border-white/10 bg-white/[0.04] p-4 space-y-3" aria-live="polite">
      <div className="flex items-start gap-3">
        <div className="rounded-xl bg-white/10 p-2"><Smartphone size={18} /></div>
        <div className="min-w-0">
          <h3 className="font-semibold">Approve on your Android device</h3>
          <p className="mt-1 text-sm text-white/60">{approval?.status === 'approved' ? 'Your trusted device approved this sign-in.' : approval?.status === 'denied' ? 'This request was denied. Start again to retry.' : approval?.status === 'expired' ? 'This request expired. Start again to retry.' : 'Open Harmonix on a trusted phone and approve this desktop sign-in.'}</p>
          {approval?.request_id && <p className="mt-2 text-xs text-white/40">Request ID · {approval.request_id.slice(0, 8)}</p>}
        </div>
      </div>
      <div className="grid grid-cols-2 gap-2">
        <button disabled={busy || approval?.status !== 'approved'} onClick={onContinue} className="rounded-xl bg-white px-3 py-2 text-sm font-semibold text-black disabled:opacity-50">
          {busy ? 'Continuing…' : approval?.status === 'approved' ? <span className="inline-flex items-center gap-1"><ShieldCheck size={15} /> Continue</span> : 'Waiting for approval…'}
        </button>
        <button disabled={busy || approval?.status !== 'pending'} onClick={onRecover} className="rounded-xl border border-white/15 px-3 py-2 text-sm hover:bg-white/5 disabled:opacity-50">Use email code</button>
      </div>
      <button disabled={busy} onClick={onCancel} className="w-full py-1 text-xs text-white/45 hover:text-white/75">Cancel request</button>
    </section>
  );
}
