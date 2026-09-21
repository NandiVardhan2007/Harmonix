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
    return admin.credential.cert(JSON.parse(config.firebaseServiceAccountJson));
  }
  if (config.googleAppCredentials) {
    const raw = readFileSync(config.googleAppCredentials, 'utf8');
    return admin.credential.cert(JSON.parse(raw));
  }
  // Falls back to ADC (GOOGLE_APPLICATION_CREDENTIALS env or GCP metadata).
  return admin.credential.applicationDefault();
}

if (!admin.apps.length) {
  admin.initializeApp({ credential: buildCredential() });
}

export const auth = admin.auth();
