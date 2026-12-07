import { readFileSync } from 'node:fs';
import { applicationDefault, cert, getApps, initializeApp } from 'firebase-admin/app';
import { getAuth as getFirebaseAuth } from 'firebase-admin/auth';
import { config } from './config.js';

let firebaseReady = false;

function buildCredential() {
  if (config.firebaseServiceAccountJson) {
    let parsed;
    try {
      parsed = JSON.parse(config.firebaseServiceAccountJson);
    } catch (err) {
      throw new Error(
        `FIREBASE_SERVICE_ACCOUNT_JSON is not valid JSON: ${err.message}`,
      );
    }
    return cert(parsed);
  }
  if (config.googleAppCredentials) {
    const raw = readFileSync(config.googleAppCredentials, 'utf8');
    return cert(JSON.parse(raw));
  }
  return applicationDefault();
}

export function initFirebase() {
  if (getApps().length) {
    firebaseReady = true;
    return;
  }
  try {
    const credential = buildCredential();
    initializeApp({
      credential,
      ...(process.env.FIREBASE_PROJECT_ID ? { projectId: process.env.FIREBASE_PROJECT_ID } : {}),
    });
    firebaseReady = true;
    console.log('[firebase] Firebase Admin SDK initialized');
  } catch (err) {
    console.warn(`[firebase] Firebase Admin not initialized (${err.message}). Running in development JWT verification mode.`);
    firebaseReady = false;
  }
}

export function isFirebaseReady() {
  return firebaseReady;
}

export function getAuth() {
  if (!firebaseReady) return null;
  return getFirebaseAuth();
}
