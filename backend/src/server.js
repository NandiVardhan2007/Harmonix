import { config, assertConfig } from './config.js';
import { connectDb, closeDb } from './db.js';
import { createApp } from './app.js';
import { initFirebase } from './firebase.js';
import { setupJamWebSocket } from './jam/jamServer.js';

/** Boot: validate config → init Firebase → connect Mongo → listen. */
async function main() {
  assertConfig();
  // Initialise Firebase here (not at import time) so a malformed/missing service
  // account surfaces through main().catch below as a friendly "Fatal boot error".
  initFirebase();
  await connectDb();

  const app = createApp();
  const server = app.listen(config.port, '0.0.0.0', () => {
    console.log(`Harmonix backend listening on 0.0.0.0:${config.port}`);
  });

  // Attach Jam (Listen Together) WebSocket handler on /ws
  setupJamWebSocket(server);

  // A listen() failure (e.g. EADDRINUSE) is emitted on the server, not thrown into
  // main(), so catch it here and exit cleanly instead of hanging with Mongo connected.
  server.on('error', (err) => {
    console.error('Server listen error:', err?.message || err);
    closeDb().finally(() => process.exit(1));
  });

  let shuttingDown = false;
  const shutdown = async (signal, code = 0) => {
    if (shuttingDown) return;
    shuttingDown = true;
    console.log(`\n${signal} received, shutting down…`);
    // Stop accepting new connections and WAIT for in-flight requests to drain
    // before tearing down the DB — otherwise every Render deploy aborts live
    // requests mid-flight.
    await new Promise((resolve) => server.close(resolve));
    await closeDb();
    process.exit(code);
  };
  process.on('SIGINT', () => shutdown('SIGINT'));
  process.on('SIGTERM', () => shutdown('SIGTERM'));

  // Last-resort guards so an unexpected rejection/exception outside a route is logged
  // and the process shuts down cleanly rather than dying silently.
  process.on('unhandledRejection', (reason) => {
    console.error('Unhandled promise rejection:', reason);
  });
  process.on('uncaughtException', (err) => {
    console.error('Uncaught exception:', err?.message || err);
    // Exit non-zero so the platform sees a crash, not a clean stop.
    shutdown('uncaughtException', 1);
  });
}

main().catch((err) => {
  console.error('Fatal boot error:', err?.message || err);
  process.exit(1);
});
