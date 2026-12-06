require('dotenv').config();
const { createApp } = require('./app');
const { loadConfig } = require('./config');
const { createServiceRoleClient } = require('./supabase');
const { createLoginRequests } = require('./services/login-requests');
const { createPushService } = require('./services/push');
const { createSessions, createPushDevices } = require('./services/sessions');
const { createLibraryService } = require('./services/library');
const { createAccountService } = require('./routes/account');
const { createSupportService } = require('./routes/support');
const { createBrevoService } = require('./services/brevo');

const config = loadConfig();
let checkSupabase = async () => false;
if (config.supabaseUrl && (config.supabaseServiceRoleKey || config.supabaseAnonKey)) {
  checkSupabase = async () => {
    const useServiceRole = Boolean(config.supabaseServiceRoleKey);
    const url = useServiceRole
      ? `${config.supabaseUrl}/rest/v1/`
      : `${config.supabaseUrl}/auth/v1/health`;
    const headers = useServiceRole
      ? { apikey: config.supabaseServiceRoleKey, accept: 'application/openapi+json' }
      : { apikey: config.supabaseAnonKey };
    const response = await fetch(url, {
      headers,
      signal: AbortSignal.timeout(5000),
    });
    if (!response.ok) {
      console.error(`Supabase health check failed with status ${response.status}`);
    }
    return response.ok;
  };
}

const env = {
  SUPABASE_URL: config.supabaseUrl,
  SUPABASE_ANON_KEY: config.supabaseAnonKey,
  SUPABASE_SERVICE_ROLE_KEY: config.supabaseServiceRoleKey,
};
const adminClient = config.supabaseUrl && config.supabaseServiceRoleKey
  ? createServiceRoleClient({ env })
  : null;
const push = createPushService({ serviceAccount: config.fcmServiceAccountJson ? JSON.parse(config.fcmServiceAccountJson) : null, adminClient });
const loginRequests = adminClient ? createLoginRequests({ adminClient, push }) : null;
const app = createApp({
  allowedOrigins: config.allowedOrigins,
  checkSupabase,
  loginRequests,
  sessions: createSessions(),
  pushDevices: createPushDevices(),
  library: createLibraryService(),
  account: createAccountService({ adminClient }),
  support: createSupportService({ adminClient, brevo: createBrevoService({ apiKey: config.brevoApiKey, supportInbox: config.supportInbox, senderEmail: config.brevoSenderEmail }) }),
});
app.listen(config.port, config.host, () => {
  console.log(`Harmonix API listening on ${config.host}:${config.port}`);
});
