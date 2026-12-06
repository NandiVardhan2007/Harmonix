const host = process.env.PING_HOST;
if (!host) {
  console.error('PING_HOST is required');
  process.exit(1);
}

const url = new URL(host.includes('://') ? host : `https://${host}`);
url.pathname = `${url.pathname.replace(/\/$/, '')}/ping`;

(async () => {
  try {
    const response = await fetch(url, { signal: AbortSignal.timeout(15000) });
    if (!response.ok) throw new Error(`Ping returned HTTP ${response.status}`);
    console.log(`Ping succeeded: ${url.origin}`);
  } catch (error) {
    console.error(`Ping failed: ${error.message}`);
    process.exitCode = 1;
  }
})();
