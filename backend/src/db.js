import { MongoClient } from 'mongodb';
import { config } from './config.js';

let client;
let db;

// In-memory backing store for local/offline dev when MongoDB is not connected
class MemoryCollection {
  constructor(name) {
    this.name = name;
    this.docs = new Map();
  }

  _matches(doc, filter) {
    if (!filter || Object.keys(filter).length === 0) return true;
    for (const [k, v] of Object.entries(filter)) {
      if (v && typeof v === 'object' && v.$ne !== undefined) {
        if (doc[k] === v.$ne) return false;
      } else if (doc[k] !== v) {
        return false;
      }
    }
    return true;
  }

  async findOne(filter) {
    for (const doc of this.docs.values()) {
      if (this._matches(doc, filter)) {
        return JSON.parse(JSON.stringify(doc));
      }
    }
    return null;
  }

  find(filter) {
    const matched = [];
    for (const doc of this.docs.values()) {
      if (this._matches(doc, filter)) {
        matched.push(JSON.parse(JSON.stringify(doc)));
      }
    }

    return {
      sort: (sortSpec) => {
        if (sortSpec) {
          const [key, dir] = Object.entries(sortSpec)[0];
          matched.sort((a, b) => (dir === -1 ? (b[key] > a[key] ? 1 : -1) : (a[key] > b[key] ? 1 : -1)));
        }
        return {
          toArray: async () => matched,
        };
      },
      toArray: async () => matched,
    };
  }

  async updateOne(filter, update, options = {}) {
    let existingKey = null;
    let targetDoc = null;

    for (const [key, doc] of this.docs.entries()) {
      if (this._matches(doc, filter)) {
        existingKey = key;
        targetDoc = doc;
        break;
      }
    }

    if (!targetDoc && options.upsert) {
      existingKey = filter._id || filter.sessionId || `mem_${Date.now()}_${Math.random()}`;
      targetDoc = { ...filter, _id: existingKey };
      if (update.$setOnInsert) {
        Object.assign(targetDoc, update.$setOnInsert);
      }
    }

    if (!targetDoc) return { matchedCount: 0, modifiedCount: 0 };

    if (update.$set) {
      Object.assign(targetDoc, update.$set);
    }
    if (update.$unset) {
      for (const k of Object.keys(update.$unset)) {
        delete targetDoc[k];
      }
    }

    this.docs.set(existingKey, targetDoc);
    return { matchedCount: 1, modifiedCount: 1, upsertedId: existingKey };
  }

  async updateMany(filter, update) {
    let matchedCount = 0;
    let modifiedCount = 0;
    for (const [key, doc] of this.docs.entries()) {
      if (this._matches(doc, filter)) {
        matchedCount++;
        if (update.$set) Object.assign(doc, update.$set);
        if (update.$unset) {
          for (const k of Object.keys(update.$unset)) delete doc[k];
        }
        this.docs.set(key, doc);
        modifiedCount++;
      }
    }
    return { matchedCount, modifiedCount };
  }

  async deleteOne(filter) {
    for (const [key, doc] of this.docs.entries()) {
      if (this._matches(doc, filter)) {
        this.docs.delete(key);
        return { deletedCount: 1 };
      }
    }
    return { deletedCount: 0 };
  }

  async deleteMany(filter) {
    let count = 0;
    for (const [key, doc] of this.docs.entries()) {
      if (this._matches(doc, filter)) {
        this.docs.delete(key);
        count++;
      }
    }
    return { deletedCount: count };
  }

  async createIndex() {
    return true;
  }
}

class MemoryDb {
  constructor() {
    this.colls = new Map();
  }

  collection(name) {
    if (!this.colls.has(name)) {
      this.colls.set(name, new MemoryCollection(name));
    }
    return this.colls.get(name);
  }

  async command() {
    return { ok: 1 };
  }
}

const memoryDbInstance = new MemoryDb();

export async function connectDb() {
  if (db) return db;

  if (!config.mongoUri) {
    console.log('ℹ️ [db] MONGODB_URI not set. Using high-performance in-memory database store.');
    db = memoryDbInstance;
    return db;
  }

  try {
    client = new MongoClient(config.mongoUri, {
      maxPoolSize: 20,
      serverSelectionTimeoutMS: 5000,
    });
    await client.connect();
    db = client.db(config.mongoDb);
    await ensureIndexes(db);
    console.log('[db] Connected to MongoDB Atlas cluster successfully');
    return db;
  } catch (err) {
    console.warn(`[db] MongoDB connection failed (${err.message}). Falling back to memory store.`);
    db = memoryDbInstance;
    return db;
  }
}

export function getDb() {
  if (!db) return memoryDbInstance;
  return db;
}

export async function closeDb() {
  await client?.close();
  client = undefined;
  db = undefined;
}

/** Collection handles */
export const collections = {
  users: () => getDb().collection('users'),
  libraries: () => getDb().collection('libraries'),
  sessions: () => getDb().collection('sessions'),
  emailOtps: () => getDb().collection('email_otps'),
};

async function ensureIndexes(database) {
  try {
    await database.collection('libraries').createIndex({ updatedAt: -1 });
    await database.collection('sessions').createIndex({ uid: 1, lastActive: -1 });
    await database.collection('sessions').createIndex({ sessionId: 1 }, { unique: true });
    await database.collection('email_otps').createIndex({ expiresAtDate: 1 }, { expireAfterSeconds: 0 });
  } catch (err) {
    console.warn('Index creation notice:', err.message);
  }
}
