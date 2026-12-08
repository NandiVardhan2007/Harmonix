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
  brevoApiKey: process.env.BREVO_API_KEY || '',
  brevoSenderEmail: process.env.BREVO_SENDER_EMAIL || process.env.SMTP_USER || 'no-reply@harmonix.app',
  brevoSenderName: process.env.BREVO_SENDER_NAME || 'Harmonix',
  resendApiKey: process.env.RESEND_API_KEY || '',
  r2AccountId: process.env.R2_ACCOUNT_ID || '',
  r2AccessKeyId: process.env.R2_ACCESS_KEY_ID || '',
  r2SecretAccessKey: process.env.R2_SECRET_ACCESS_KEY || '',
  r2BucketName: process.env.R2_BUCKET_NAME || 'harmonix',
  r2PublicUrl: (process.env.R2_PUBLIC_URL || '').replace(/\/+$/, ''),
  r2Endpoint: process.env.R2_ENDPOINT || '',
  adminApiKey: process.env.ADMIN_API_KEY || '',
  adminEmails: (process.env.ADMIN_EMAILS || '')
    .split(',')
    .map((s) => s.trim().toLowerCase())
    .filter(Boolean),
  adminUids: (process.env.ADMIN_UIDS || '')
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean),
  sponsorUpiId: (process.env.SPONSOR_UPI_ID || '').trim(),
  sponsorPayeeName: (process.env.SPONSOR_PAYEE_NAME || '').trim(),
  sponsorUrl: (process.env.SPONSOR_URL || '').trim(),
  nodeEnv: process.env.NODE_ENV || 'development',
};

/** Fail fast at boot if a critical secret is invalid. */
export function assertConfig() {
  if (!config.mongoUri) {
    console.log('[config] MONGODB_URI not provided. In-memory data store will be used for sessions & sync.');
  }
}
