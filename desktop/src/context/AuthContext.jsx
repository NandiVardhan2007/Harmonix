import React, { createContext, useContext, useState, useEffect, useCallback } from 'react';
import { AuthService } from '../services/auth';
import { DiagnosticsService } from '../services/diagnostics';
import { SyncService, SyncStatus } from '../services/sync';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [currentUser, setCurrentUser] = useState(() => AuthService.getCurrentUser());
  const [isAuthModalOpen, setIsAuthModalOpen] = useState(false);
  const [isAccountModalOpen, setIsAccountModalOpen] = useState(false);
  const [isLinkedDevicesOpen, setIsLinkedDevicesOpen] = useState(false);
  const [activeSessions, setActiveSessions] = useState([]);
  const [loadingSessions, setLoadingSessions] = useState(false);
  const [authRequiredNotice, setAuthRequiredNotice] = useState(null);

  const [syncState, setSyncState] = useState({
    status: SyncStatus.IDLE,
    lastSyncTime: null,
    lastError: null,
  });

  const loadActiveSessions = useCallback(async () => {
    if (!AuthService.getCurrentUser()) {
      setActiveSessions([]);
      return;
    }
    setLoadingSessions(true);
    try {
      const list = await AuthService.getActiveSessions();
      setActiveSessions(list);
    } catch {
      setActiveSessions([]);
    } finally {
      setLoadingSessions(false);
    }
  }, []);

  useEffect(() => {
    const unsubAuth = AuthService.subscribe((user) => {
      setCurrentUser(user);
      if (user) {
        loadActiveSessions();
      } else {
        setActiveSessions([]);
      }
    });

    const unsubSync = SyncService.subscribe((state) => {
      setSyncState(state);
    });

    const onSessionsChanged = () => {
      loadActiveSessions();
    };
    window.addEventListener('harmonix:sessions-changed', onSessionsChanged);

    return () => {
      unsubAuth();
      unsubSync();
      window.removeEventListener('harmonix:sessions-changed', onSessionsChanged);
    };
  }, [loadActiveSessions]);

  const signInWithEmail = async (email, password) => {
    const res = await AuthService.signInWithEmail(email, password);
    if (res.success) {
      setIsAuthModalOpen(false);
      setIsLinkedDevicesOpen(false);
      setAuthRequiredNotice(null);
      SyncService.sync();
      loadActiveSessions();
      DiagnosticsService.flushQueuedReports();
    }
    return res;
  };

  const registerWithEmail = async (name, email, password) => {
    const res = await AuthService.registerWithEmail(name, email, password);
    if (res.success && !res.needsOtp) {
      setIsAuthModalOpen(false);
      setIsLinkedDevicesOpen(false);
      setAuthRequiredNotice(null);
      SyncService.sync();
      loadActiveSessions();
      DiagnosticsService.flushQueuedReports();
    }
    return res;
  };

  const confirmSignupOtp = async (email, code) => {
    const res = await AuthService.confirmSignupOtp(email, code);
    if (res.success && !res.needsSignIn) {
      setIsAuthModalOpen(false);
      setIsLinkedDevicesOpen(false);
      setAuthRequiredNotice(null);
      SyncService.sync();
      loadActiveSessions();
      DiagnosticsService.flushQueuedReports();
    }
    return res;
  };

  const resendSignupOtp = async (email) => {
    return await AuthService.resendSignupOtp(email);
  };

  const sendPasswordReset = async (email) => {
    return await AuthService.sendPasswordReset(email);
  };

  const confirmPasswordReset = async (email, code, newPassword) => {
    return await AuthService.confirmPasswordReset(email, code, newPassword);
  };

  const signInWithGoogle = async () => {
    const res = await AuthService.signInWithGoogle();
    if (res.success) {
      setIsAuthModalOpen(false);
      setIsLinkedDevicesOpen(false);
      setAuthRequiredNotice(null);
      SyncService.sync();
      loadActiveSessions();
      DiagnosticsService.flushQueuedReports();
    }
    return res;
  };

  const updateDisplayName = async (name) => {
    const res = await AuthService.updateDisplayName(name);
    if (res.success) {
      SyncService.sync();
    }
    return res;
  };

  const signOut = () => {
    AuthService.signOut();
    setIsAccountModalOpen(false);
    setActiveSessions([]);
  };

  const deleteAccount = async () => {
    await SyncService.deleteRemote();
    const res = await AuthService.deleteAccount?.() || { success: true };
    AuthService.signOut();
    setIsAccountModalOpen(false);
    return res;
  };

  const revokeSession = async (sessionId) => {
    const res = await AuthService.revokeSession(sessionId);
    if (res.success) {
      loadActiveSessions();
    }
    return res;
  };

  const revokeAllOtherSessions = async () => {
    const res = await AuthService.revokeAllOtherSessions();
    if (res.success) {
      loadActiveSessions();
    }
    return res;
  };

  const syncNow = () => {
    return SyncService.sync();
  };

  /**
   * Triggers the mandatory Auth Gate when unauthenticated users attempt to play music.
   */
  const triggerAuthRequired = (reason = 'Sign in required to listen to music on Harmonix') => {
    setAuthRequiredNotice(reason);
    setIsLinkedDevicesOpen(true);
  };

  return (
    <AuthContext.Provider
      value={{
        currentUser,
        isAuthenticated: !!currentUser,
        currentSessionId: AuthService.getSessionId(),
        isAuthModalOpen,
        openAuthModal: () => setIsAuthModalOpen(true),
        closeAuthModal: () => {
          setIsAuthModalOpen(false);
          setAuthRequiredNotice(null);
        },
        isAccountModalOpen,
        openAccountModal: () => setIsAccountModalOpen(true),
        closeAccountModal: () => setIsAccountModalOpen(false),
        isLinkedDevicesOpen,
        openLinkedDevicesModal: () => setIsLinkedDevicesOpen(true),
        closeLinkedDevicesModal: () => {
          setIsLinkedDevicesOpen(false);
          setAuthRequiredNotice(null);
        },
        authRequiredNotice,
        setAuthRequiredNotice,
        triggerAuthRequired,
        activeSessions,
        loadingSessions,
        loadActiveSessions,
        revokeSession,
        revokeAllOtherSessions,
        syncStatus: syncState.status,
        lastSyncTime: syncState.lastSyncTime,
        lastSyncError: syncState.lastError,
        syncNow,
        signInWithEmail,
        registerWithEmail,
        confirmSignupOtp,
        resendSignupOtp,
        sendPasswordReset,
        confirmPasswordReset,
        signInWithGoogle,
        updateDisplayName,
        signOut,
        deleteAccount,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
}
