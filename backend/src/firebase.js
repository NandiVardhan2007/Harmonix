import { readFileSync } from 'node:fs';
import admin from 'firebase-admin';
import { config } from './config.js';

/**
 * Initialise the Firebase Admin SDK once. Credentials are resolved in order:
 *   1. FIREBASE_SERVICE_ACCOUNT_JSON — inline JSON (for env-only hosts).
 *   2. GOOGLE_APPLICATION_CREDENTIALS — path to the service-account file.
 *   3. Application Default Credentials — e.g. when running on GCP.
 * Only the Admin SDK ever holds these; they never reach the client.
 */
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
    return admin.credential.cert(parsed);
  }
  if (config.googleAppCredentials) {
    const raw = readFileSync(config.googleAppCredentials, 'utf8');
    return admin.credential.cert(JSON.parse(raw));
  }
  // Falls back to ADC (GOOGLE_APPLICATION_CREDENTIALS env or GCP metadata).
  return admin.credential.applicationDefault();
}

/**
 * Explicitly initialise Firebase from boot (see server.js), AFTER assertConfig(),
 * so a malformed/missing service account fails through main().catch with a friendly
 * message instead of throwing a raw stack trace during module evaluation.
 */
export function initFirebase() {
  if (!admin.apps.length) {
    admin.initializeApp({ credential: buildCredential() });
  }
}

/** Admin Auth handle. Call only after initFirebase(). */
export function getAuth() {
  return admin.auth();
}

