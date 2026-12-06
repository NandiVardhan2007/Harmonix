import React, { createContext, useContext, useEffect, useMemo, useState } from 'react';
import { createAuthService } from '../services/auth';
import { deviceLogin } from '../services/deviceLogin';
import { isSupabaseConfigured, supabase } from '../services/supabase';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const service = useMemo(() => isSupabaseConfigured ? createAuthService({ supabase, deviceLogin }) : null, []);
  const [auth, setAuth] = useState({ user: null, session: null, loading: true, approval: null });

  useEffect(() => {
    if (!service) { setAuth({ user: null, session: null, loading: false, approval: null }); return undefined; }
    const unsubscribe = service.subscribe(setAuth);
    const handleCallback = (event) => service.handleOAuthCallback(event.detail).catch((error) => {
      window.dispatchEvent(new CustomEvent('harmonix:auth-error', { detail: error.message }));
    });
    window.addEventListener('harmonix:oauth-callback', handleCallback);
    const unlistenDesktop = window.harmonixDesktop?.onOAuthCallback?.((url) => handleCallback({ detail: url }));
    return () => { unsubscribe(); unlistenDesktop?.(); window.removeEventListener('harmonix:oauth-callback', handleCallback); };
  }, [service]);

  useEffect(() => {
    if (!service || !auth.session) return undefined;
    const timer = setInterval(() => { service.validateSession(); }, 5 * 60 * 1000);
    return () => clearInterval(timer);
  }, [service, auth.session?.access_token]);

  const value = useMemo(() => ({ ...auth, service, configured: isSupabaseConfigured }), [auth, service]);
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) throw new Error('useAuth must be used within AuthProvider');
  return context;
}
