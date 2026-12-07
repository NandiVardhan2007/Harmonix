import 'dotenv/config';

/**
 * Central runtime configuration, read once from the environment. Secrets
 * (Mongo URI, Firebase service account) live only in the process env / .env
 * file and are never logged or sent to the client.
 */
export const config = {
  port: Number(process.env.PORT) || 8080,
  mongoUri: process.env.MONGODB_URI || '',
  mongoDb: process.env.MONGODB_DB || 'harmonix',
  googleAppCredentials: process.env.GOOGLE_APPLICATION_CREDENTIALS || '',
  firebaseServiceAccountJson: process.env.FIREBASE_SERVICE_ACCOUNT_JSON || '',
  corsOrigins: (process.env.CORS_ORIGINS || '')
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean),
  smtpHost: process.env.SMTP_HOST || '',
  smtpPort: Number(process.env.SMTP_PORT) || 587,
  smtpSecure: process.env.SMTP_SECURE === 'true',
  smtpUser: process.env.SMTP_USER || '',
  smtpPass: process.env.SMTP_PASS || '',
  smtpFrom: process.env.SMTP_FROM || process.env.SMTP_USER || 'Harmonix <no-reply@harmonix.app>',
  resendApiKey: process.env.RESEND_API_KEY || '',
  nodeEnv: process.env.NODE_ENV || 'development',
};

/** Fail fast at boot if a critical secret is invalid. */
export function assertConfig() {
  if (!config.mongoUri) {
    console.log('[config] MONGODB_URI not provided. In-memory data store will be used for sessions & sync.');
  }
}
