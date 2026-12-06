function loadConfig(env = process.env) {
  const port = Number(env.PORT || 3000);
  if (!Number.isInteger(port) || port < 1 || port > 65535) {
    throw new Error('PORT must be an integer between 1 and 65535');
  }

  let supabaseUrl = null;
  if (env.SUPABASE_URL) {
    try {
      const parsed = new URL(env.SUPABASE_URL);
      if (parsed.protocol !== 'https:' && parsed.hostname !== 'localhost') {
        throw new Error();
      }
      supabaseUrl = parsed.toString().replace(/\/$/, '');
    } catch {
      throw new Error('SUPABASE_URL must be a valid HTTPS URL (or localhost URL)');
    }
  }

  return {
    port,
    host: '0.0.0.0',
    supabaseUrl,
    supabaseAnonKey: env.SUPABASE_ANON_KEY || null,
    supabaseServiceRoleKey: env.SUPABASE_SERVICE_ROLE_KEY || null,
    fcmServiceAccountJson: env.FCM_SERVICE_ACCOUNT_JSON || null,
    brevoApiKey: env.BREVO_API_KEY || null,
    supportInbox: env.SUPPORT_INBOX || 'harmonixapplication@gmail.com',
    brevoSenderEmail: env.BREVO_SENDER_EMAIL || env.SUPPORT_INBOX || 'harmonixapplication@gmail.com',
    allowedOrigins: (env.CORS_ORIGINS || '').split(',').map((origin) => origin.trim()).filter(Boolean),
  };
}

module.exports = { loadConfig };
