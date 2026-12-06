require('dotenv').config();
const { createApp } = require('./app');
const { loadConfig } = require('./config');

const config = loadConfig();
let checkSupabase = async () => false;
if (config.supabaseUrl && config.supabaseAnonKey) {
  checkSupabase = async () => {
    const response = await fetch(`${config.supabaseUrl}/rest/v1/`, {
      headers: { apikey: config.supabaseAnonKey, accept: 'application/openapi+json' },
      signal: AbortSignal.timeout(5000),
    });
    return response.ok;
  };
}

const app = createApp({ allowedOrigins: config.allowedOrigins, checkSupabase });
app.listen(config.port, config.host, () => {
  console.log(`Harmonix API listening on ${config.host}:${config.port}`);
});
