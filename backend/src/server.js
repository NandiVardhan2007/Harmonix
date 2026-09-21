import { config, assertConfig } from './config.js';
import { connectDb, closeDb } from './db.js';
import { createApp } from './app.js';

/** Boot: validate config → connect Mongo → listen. */
async function main() {
  assertConfig();
  await connectDb();

  const app = createApp();
  const server = app.listen(config.port, () => {
    console.log(`Harmonix backend listening on :${config.port}`);
  });

  const shutdown = async (signal) => {
    console.log(`\n${signal} received, shutting down…`);
    server.close();
    await closeDb();
    process.exit(0);
  };
  process.on('SIGINT', () => shutdown('SIGINT'));
  process.on('SIGTERM', () => shutdown('SIGTERM'));
}

main().catch((err) => {
  console.error('Fatal boot error:', err?.message || err);
  process.exit(1);
});
