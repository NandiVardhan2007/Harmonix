import React, { useEffect, useState } from 'react';
import { Monitor, Smartphone, X, RefreshCw, ShieldOff } from 'lucide-react';

export default function LinkedDevicesModal({ service, currentSessionId, onClose }) {
  const [sessions, setSessions] = useState([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const load = async () => {
    setBusy(true); setError('');
    try { setSessions(await service.listSessions()); }
    catch (err) { setError(err.message || 'Could not load linked devices.'); }
    finally { setBusy(false); }
  };
  useEffect(() => { load(); }, []);
  const revoke = async (id) => {
    setBusy(true); setError('');
    try { await service.revokeSession(id); await load(); }
    catch (err) { setError(err.message || 'Could not revoke this device.'); setBusy(false); }
  };
  const revokeOthers = async () => {
    setBusy(true); setError('');
    try { await service.revokeOtherSessions(); await load(); }
    catch (err) { setError(err.message || 'Could not revoke other devices.'); setBusy(false); }
  };

  return (
    <div className="fixed inset-0 z-[90] flex items-center justify-center bg-black/65 p-4" role="presentation" onMouseDown={(event) => { if (event.target === event.currentTarget) onClose(); }}>
      <section role="dialog" aria-modal="true" aria-labelledby="linked-devices-title" className="w-full max-w-lg rounded-3xl border border-white/10 bg-[#1b1b1e] p-5 text-white shadow-2xl">
        <header className="flex items-center justify-between"><div><h2 id="linked-devices-title" className="text-lg font-semibold">Linked devices</h2><p className="mt-1 text-sm text-white/50">Review and sign out devices using your account.</p></div><button aria-label="Close" onClick={onClose} className="rounded-full p-2 hover:bg-white/10"><X size={18} /></button></header>
        <div className="mt-5 space-y-2">
          {sessions.map((session) => {
            const Icon = session.device_type === 'android' ? Smartphone : Monitor;
            return <article key={session.id} className="flex items-center gap-3 rounded-2xl border border-white/10 bg-white/[0.03] p-3">
              <Icon size={18} className="text-white/60" />
              <div className="min-w-0 flex-1"><p className="truncate text-sm font-medium">{session.device_name || 'Harmonix device'}{session.device_type === 'desktop' && <span className="ml-2 text-xs text-emerald-300">Desktop</span>}</p><p className="mt-1 text-xs text-white/45">Last active {session.last_seen_at ? new Date(session.last_seen_at).toLocaleString() : 'recently'}</p></div>
              {session.id !== currentSessionId && <button disabled={busy} onClick={() => revoke(session.id)} className="inline-flex items-center gap-1 rounded-lg border border-white/10 px-2.5 py-2 text-xs text-white/70 hover:bg-white/10 disabled:opacity-40"><ShieldOff size={14} /> Revoke</button>}
            </article>;
          })}
          {!sessions.length && !busy && <p className="rounded-2xl border border-white/10 p-5 text-center text-sm text-white/50">No linked devices found.</p>}
        </div>
        {error && <p role="alert" className="mt-3 text-sm text-rose-300">{error}</p>}
        <footer className="mt-4 flex items-center justify-between">
          <button disabled={busy} onClick={load} className="inline-flex items-center gap-2 rounded-lg px-3 py-2 text-sm text-white/65 hover:bg-white/5"><RefreshCw size={15} className={busy ? 'animate-spin' : ''} /> Refresh</button>
          <button disabled={busy} onClick={revokeOthers} className="rounded-lg px-3 py-2 text-xs text-rose-200 hover:bg-rose-300/10 disabled:opacity-40">Revoke other devices</button>
        </footer>
      </section>
    </div>
  );
}
