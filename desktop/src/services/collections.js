import { SaavnService } from './saavn';

export const COLLECTIONS = [
  {
    id: 'telugu_top',
    title: 'Telugu Top 50',
    description: 'Tollywood blockbusters and viral chartbusters.',
    queries: ['telugu top songs', 'latest telugu songs', 'tollywood hits'],
    artwork: 'https://images.unsplash.com/photo-1511671782779-c97d3d27a1d4?w=500&auto=format&fit=crop&q=80',
  },
  {
    id: 'tamil_hits',
    title: 'Tamil Hotlist',
    description: 'Kollywood viral anthems & energetic beats.',
    queries: ['tamil trending hits', 'anirudh hits', 'tamil top songs'],
    artwork: 'https://images.unsplash.com/photo-1493225457124-a3eb161ffa5f?w=500&auto=format&fit=crop&q=80',
  },
  {
    id: 'malayalam_chill',
    title: 'Malayalam Melodies',
    description: "Soothing God's Own Country acoustic & lush melodies.",
    queries: ['malayalam top songs', 'malayalam melodies', 'hesham abdul wahab'],
    artwork: 'https://images.unsplash.com/photo-1470225620780-dba8ba36b745?w=500&auto=format&fit=crop&q=80',
  },
  {
    id: 'kannada_hits',
    title: 'Kannada Top Hits',
    description: 'Sandalwood trending tracks & hits.',
    queries: ['kannada top hits', 'kannada trending songs'],
    artwork: 'https://images.unsplash.com/photo-1514525253161-7a46d19cd819?w=500&auto=format&fit=crop&q=80',
  },
  {
    id: 'south_mass',
    title: 'South Mass Energy',
    description: 'High-voltage hero intro tracks & festival dance beats.',
    queries: ['telugu mass songs', 'tamil mass songs', 'dsp mass hits'],
    artwork: 'https://images.unsplash.com/photo-1501386761578-eac5c94b800a?w=500&auto=format&fit=crop&q=80',
  },
  {
    id: 'south_love',
    title: 'South Romantic Melodies',
    description: 'Heartfelt Telugu, Tamil & Malayalam love melodies.',
    queries: ['telugu love songs', 'tamil romantic hits', 'sid sriram hits'],
    artwork: 'https://images.unsplash.com/photo-1518609878373-06d740f60d8b?w=500&auto=format&fit=crop&q=80',
  },
  {
    id: 'made_for_you',
    title: 'Made For You',
    description: 'Daily mixes and discovery, tuned to what you play.',
    queries: ['telugu hits', 'tamil hits', 'lofi chill'],
    artwork: 'https://images.unsplash.com/photo-1487180144351-b8472da7d491?w=500&auto=format&fit=crop&q=80',
  },
  {
    id: 'charts',
    title: 'Global & Indian Charts',
    description: "What's trending hot across streaming platforms.",
    queries: ['south trending', 'viral songs', 'top hits'],
    artwork: 'https://images.unsplash.com/photo-1465847899084-d164df4dedc6?w=500&auto=format&fit=crop&q=80',
  },
  {
    id: 'featured_playlists',
    title: 'Featured Playlists',
    description: 'Viral playlists, party anthems & chartbusters.',
    queries: ['trending playlist', 'viral hits', 'party songs'],
    artwork: 'https://images.unsplash.com/photo-1516450360452-9312f5e86fc7?w=500&auto=format&fit=crop&q=80',
  },
];

const collectionTracksCache = new Map();

export const CollectionService = {
  getCollections() {
    return COLLECTIONS;
  },

  getById(id) {
    return COLLECTIONS.find((c) => c.id === id);
  },

  async getTracksFor(id) {
    if (collectionTracksCache.has(id)) {
      return collectionTracksCache.get(id);
    }
    const col = this.getById(id) || COLLECTIONS[0];
    const trackLists = await Promise.all(
      col.queries.map((q) => SaavnService.search(q, 15))
    );

    const merged = [];
    const seen = new Set();
    for (const list of trackLists) {
      for (const t of list) {
        const key = `${t.title.toLowerCase()}|${t.artist.toLowerCase()}`;
        if (!seen.has(key)) {
          seen.add(key);
          merged.push(t);
        }
      }
    }

    collectionTracksCache.set(id, merged);
    return merged;
  },
};
