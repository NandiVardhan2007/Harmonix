import { MongoClient } from 'mongodb';
import { config } from './config.js';

/**
 * A single shared MongoClient (it pools connections internally). Collections
 * are keyed by the Firebase UID; indexes are created once at startup.
 */
let client;
let db;

export async function connectDb() {
  if (db) return db;
  client = new MongoClient(config.mongoUri, {
    maxPoolSize: 20,
    serverSelectionTimeoutMS: 8000,
  });
  await client.connect();
  db = client.db(config.mongoDb);
  await ensureIndexes(db);
  return db;
}

export function getDb() {
  if (!db) throw new Error('DB not connected — call connectDb() first.');
  return db;
}

export async function closeDb() {
  await client?.close();
  client = undefined;
  db = undefined;
}

/** Collection handles, named once so route code stays consistent. */
export const collections = {
  users: () => getDb().collection('users'),
  // One document per user (_id = uid) holding the whole library blob.
  libraries: () => getDb().collection('libraries'),
};

async function ensureIndexes(database) {
  // Both collections are keyed by _id = uid, so the default _id index already
  // covers every lookup. updatedAt is indexed only to allow future
  // "recently synced" style admin queries; harmless and cheap.
  await database.collection('libraries').createIndex({ updatedAt: -1 });
}
