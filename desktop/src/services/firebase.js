import { initializeApp, getApps, getApp } from 'firebase/app';
import {
  getAuth,
  GoogleAuthProvider,
  signInWithEmailAndPassword,
  createUserWithEmailAndPassword,
  sendPasswordResetEmail,
  signInWithPopup,
  signOut as firebaseSignOut,
  updateProfile,
  onAuthStateChanged,
} from 'firebase/auth';

/**
 * Official Firebase Web SDK Configuration
 * Synchronized with com.nandu.harmonix (Project ID: harmonix-d7bf0)
 */
export const firebaseConfig = {
  apiKey: 'AIzaSyA7SkTtF0mP377ESqe34_tR5phWUMk4yOQ',
  authDomain: 'harmonix-d7bf0.firebaseapp.com',
  projectId: 'harmonix-d7bf0',
  storageBucket: 'harmonix-d7bf0.firebasestorage.app',
  messagingSenderId: '669585321314',
  appId: '1:669585321314:web:harmonix-desktop',
};

// Initialize Firebase App singleton
export const firebaseApp = !getApps().length ? initializeApp(firebaseConfig) : getApp();

// Auth Instance
export const auth = getAuth(firebaseApp);

// Google Auth Provider
export const googleProvider = new GoogleAuthProvider();
googleProvider.setCustomParameters({ prompt: 'select_account' });

export {
  signInWithEmailAndPassword,
  createUserWithEmailAndPassword,
  sendPasswordResetEmail,
  signInWithPopup,
  firebaseSignOut,
  updateProfile,
  onAuthStateChanged,
};
