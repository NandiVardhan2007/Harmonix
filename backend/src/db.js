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
      if (k === '$or' && Array.isArray(v)) {
        if (!v.some((sub) => this._matches(doc, sub))) return false;
        continue;
      }
      if (v && typeof v === 'object' && !Array.isArray(v) && !(v instanceof RegExp)) {
        if (v.$exists !== undefined && (doc[k] !== undefined) !== Boolean(v.$exists)) return false;
        if (v.$ne !== undefined && doc[k] === v.$ne) return false;
        if (v.$in !== undefined && !v.$in.includes(doc[k])) return false;
        if (v.$nin !== undefined && v.$nin.includes(doc[k])) return false;
        if (v.$gte !== undefined && !(doc[k] >= v.$gte)) return false;
        if (v.$lte !== undefined && !(doc[k] <= v.$lte)) return false;
        if (v.$regex !== undefined) {
          const re = v.$regex instanceof RegExp ? v.$regex : new RegExp(v.$regex, v.$options || '');
          if (!re.test(String(doc[k] ?? ''))) return false;
        }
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

    let skipCount = 0;
    let limitCount = 0;
    const cursor = {
      sort: (sortSpec) => {
        if (sortSpec) {
          const [key, dir] = Object.entries(sortSpec)[0];
          matched.sort((a, b) => {
            const av = a[key] ?? 0;
            const bv = b[key] ?? 0;
            if (av === bv) return 0;
            return dir === -1 ? (bv > av ? 1 : -1) : (av > bv ? 1 : -1);
          });
        }
        return cursor;
      },
      skip: (n) => {
        skipCount = Math.max(0, Number(n) || 0);
        return cursor;
      },
      limit: (n) => {
        limitCount = Math.max(0, Number(n) || 0);
        return cursor;
      },
      toArray: async () => {
        const sliced = skipCount ? matched.slice(skipCount) : matched;
        return limitCount ? sliced.slice(0, limitCount) : sliced;
      },
    };
    return cursor;
  }

  async countDocuments(filter = {}) {
    let count = 0;
    for (const doc of this.docs.values()) {
      if (this._matches(doc, filter)) count++;
    }
    return count;
  }

  async insertOne(doc) {
    const key = doc._id || `mem_${Date.now()}_${Math.random()}`;
    if (this.docs.has(key)) {
      throw Object.assign(new Error(`E11000 duplicate key error on ${this.name}._id: ${key}`), {
        code: 11000,
      });
    }
    const copy = JSON.parse(JSON.stringify({ ...doc, _id: key }));
    this.docs.set(key, copy);
    return { insertedId: key };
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

    // Enforce unique username constraint in memory mode just like MongoDB's unique index
    if (this.name === 'users' && update.$set && typeof update.$set.username === 'string' && update.$set.username) {
      for (const [k, d] of this.docs.entries()) {
        if (k !== existingKey && d.username === update.$set.username) {
          throw Object.assign(new Error(`E11000 duplicate key error on users.username: ${update.$set.username}`), {
            code: 11000,
          });
        }
      }
    }

    if (update.$set) {
      Object.assign(targetDoc, update.$set);
    }
    if (update.$inc) {
      for (const [k, v] of Object.entries(update.$inc)) {
        if (k.includes('.')) {
          const parts = k.split('.');
          let cur = targetDoc;
          for (let i = 0; i < parts.length - 1; i++) {
            if (!cur[parts[i]] || typeof cur[parts[i]] !== 'object') cur[parts[i]] = {};
            cur = cur[parts[i]];
          }
          const leaf = parts[parts.length - 1];
          cur[leaf] = (Number(cur[leaf]) || 0) + Number(v);
        } else {
          targetDoc[k] = (Number(targetDoc[k]) || 0) + Number(v);
        }
      }
    }
    if (update.$unset) {
      for (const k of Object.keys(update.$unset)) {
        delete targetDoc[k];
      }
    }

    this.docs.set(existingKey, targetDoc);
    return { matchedCount: 1, modifiedCount: 1, upsertedId: existingKey };
  }

  async findOneAndUpdate(filter, update, options = {}) {
    let existingKey = null;
    let targetDoc = null;
    for (const [key, doc] of this.docs.entries()) {
      if (this._matches(doc, filter)) {
        existingKey = key;
        targetDoc = doc;
        break;
      }
    }
    if (!targetDoc && !options.upsert) {
      return null;
    }
    const res = await this.updateOne(filter, update, options);
    if (!res.matchedCount && !res.upsertedId) return null;
    return JSON.parse(JSON.stringify(this.docs.get(existingKey || res.upsertedId)));
  }

  async bulkWrite(ops = []) {
    for (const op of ops) {
      if (op.updateOne) {
        await this.updateOne(op.updateOne.filter, op.updateOne.update, {
          upsert: Boolean(op.updateOne.upsert),
        });
      } else if (op.deleteOne) {
        await this.deleteOne(op.deleteOne.filter);
      }
    }
    return { ok: 1 };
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

export function isMongoConnected() {
  return Boolean(db && db !== memoryDbInstance);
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
  playlists: () => getDb().collection('playlists'),
  likedSongs: () => getDb().collection('liked_songs'),
  userStats: () => getDb().collection('user_stats'),
  userDownloads: () => getDb().collection('user_downloads'),
  friends: () => getDb().collection('friends'),
  tasteProfiles: () => getDb().collection('taste_profiles'),
  recommendations: () => getDb().collection('recommendations'),
  feedback: () => getDb().collection('feedback'),
  files: () => getDb().collection('files'),
  sessions: () => getDb().collection('sessions'),
  pairSessions: () => getDb().collection('pair_sessions'),
  emailOtps: () => getDb().collection('email_otps'),
  broadcasts: () => getDb().collection('broadcasts'),
};

async function ensureIndexes(database) {
  try {
    await database.collection('users').createIndex({ username: 1 }, { unique: true, sparse: true });
    await database.collection('users').createIndex({ email: 1 });
    await database.collection('users').createIndex({ displayName: 1 });
    await database.collection('users').createIndex({ status: 1, lastActiveAt: -1 });
    await database.collection('users').createIndex({ lastActiveAt: -1 });
    await database.collection('libraries').createIndex({ updatedAt: -1 });
    await database.collection('playlists').createIndex({ uid: 1, updatedAt: -1 });
    await database.collection('user_downloads').createIndex({ uid: 1, downloadedAt: -1 });
    await database.collection('friends').createIndex({ fromUid: 1, status: 1 });
    await database.collection('friends').createIndex({ toUid: 1, status: 1 });
    await database.collection('friends').createIndex({ fromUid: 1, toUid: 1 });
    await database.collection('feedback').createIndex({ createdAt: -1 });
    await database.collection('feedback').createIndex({ uid: 1, createdAt: -1 });
    await database.collection('files').createIndex({ uid: 1, createdAt: -1 });
    await database.collection('sessions').createIndex({ uid: 1, lastActive: -1 });
    await database.collection('sessions').createIndex({ sessionId: 1 }, { unique: true });
    await database.collection('pair_sessions').createIndex({ expiresAtDate: 1 }, { expireAfterSeconds: 0 });
    await database.collection('pair_sessions').createIndex({ pairingCode: 1 });
    await database.collection('email_otps').createIndex({ expiresAtDate: 1 }, { expireAfterSeconds: 0 });
    await database.collection('broadcasts').createIndex({ createdAt: -1 });
  } catch (err) {
    console.warn('Index creation notice:', err.message);
  }
}
