const FEATURE_DIM = 128;
const STOP_WORDS = new Set(['the', 'and', 'for', 'with', 'feat', 'remix', 'version', 'mix', 'edit']);

function fnv1a32(value) {
  let hash = 0x811c9dc5;
  for (let i = 0; i < value.length; i += 1) {
    hash ^= value.charCodeAt(i);
    hash = Math.imul(hash, 0x01000193);
  }
  return hash | 0;
}

function tokenize(text = '') {
  return String(text)
    .toLowerCase()
    .split(/[^a-z0-9]+/)
    .filter((tok) => tok.length >= 2 && !STOP_WORDS.has(tok));
}

function encodeTrackVector({ title = '', artist = '', genres = [], timeOfDay = 'evening' }) {
  const map = new Map();
  const add = (token, weight) => {
    if (!token) return;
    const h = fnv1a32(token);
    const dim = (h & 0x7fffffff) % FEATURE_DIM;
    const sign = (h >>> 31) === 0 ? 1 : -1;
    map.set(dim, (map.get(dim) || 0) + sign * weight);
  };

  const tod = String(timeOfDay || 'evening').toLowerCase();
  add(`tod:${tod}`, 0.35);

  const artists = String(artist || '')
    .split(/,|&|feat\.|ft\./i)
    .map((a) => a.trim().toLowerCase())
    .filter((a) => a.length >= 2)
    .slice(0, 4);

  artists.forEach((a, idx) => {
    add(`artist:${a}`, idx === 0 ? 1.6 : 1.0);
    add(`artist_tod:${a}@${tod}`, 0.55);
    tokenize(a)
      .slice(0, 4)
      .forEach((w) => add(`atok:${w}`, 0.45));
  });

  tokenize(title)
    .slice(0, 6)
    .forEach((w) => {
      add(`ttok:${w}`, 0.55);
      if (artists.length > 0) add(`pair:${artists[0]}|${w}`, 0.4);
    });

  (Array.isArray(genres) ? genres : [])
    .map((g) => String(g).trim().toLowerCase())
    .filter((g) => g.length >= 2)
    .slice(0, 5)
    .forEach((g) => {
      add(`genre:${g}`, 1.1);
      add(`genre_tod:${g}@${tod}`, 0.4);
    });

  let sq = 0;
  for (const v of map.values()) sq += v * v;
  const norm = Math.max(1, Math.sqrt(sq));
  for (const [k, v] of map.entries()) map.set(k, v / norm);
  return map;
}

function sigmoid(z) {
  const clamped = Math.max(-12, Math.min(12, z));
  return 1 / (1 + Math.exp(-clamped));
}

/**
 * Fits a regularized logistic taste model on the user's cloud taste profile, recent signals,
 * and play statistics, then scores candidate tracks with calibrated [0, 1] affinities.
 */
export function fitAndScoreCandidates({ tasteDoc = {}, statsDoc = {}, candidates = [], timeOfDay = 'evening' }) {
  const weights = new Float64Array(FEATURE_DIM);
  let bias = 0;
  const examples = [];

  const artistMap = tasteDoc?.artists || {};
  for (const [artist, rawWeight] of Object.entries(artistMap)) {
    const val = Number(rawWeight) || 0;
    examples.push({
      vec: encodeTrackVector({ title: '', artist, timeOfDay }),
      target: val > 0 ? 0.92 : 0.15,
      weight: Math.min(2.5, Math.max(0.3, Math.log1p(Math.abs(val)))),
    });
  }

  const genreMap = tasteDoc?.genres || {};
  for (const [genre, rawWeight] of Object.entries(genreMap)) {
    const val = Number(rawWeight) || 0;
    examples.push({
      vec: encodeTrackVector({ title: '', artist: '', genres: [genre], timeOfDay }),
      target: val > 0 ? 0.88 : 0.18,
      weight: Math.min(2.0, Math.max(0.3, Math.log1p(Math.abs(val)))),
    });
  }

  const signals = Array.isArray(tasteDoc?.recentSignals) ? tasteDoc.recentSignals : [];
  for (const sig of signals.slice(0, 150)) {
    const action = sig.action || 'play';
    const target = action === 'skip' ? 0.05 : action === 'like' ? 0.96 : 0.8;
    const weight = action === 'like' || action === 'skip' ? 1.4 : 0.9;
    examples.push({
      vec: encodeTrackVector({
        title: sig.title || '',
        artist: sig.artist || '',
        genres: sig.genre ? [sig.genre] : [],
        timeOfDay,
      }),
      target,
      weight,
    });
  }

  const topTracks = Array.isArray(statsDoc?.topTracks) ? statsDoc.topTracks : [];
  for (const tr of topTracks.slice(0, 40)) {
    examples.push({
      vec: encodeTrackVector({ title: tr.title || '', artist: tr.artist || '', timeOfDay }),
      target: 0.9,
      weight: Math.min(2.0, 0.7 + (Number(tr.count) || 1) * 0.15),
    });
  }

  if (examples.length > 0) {
    const epochs = 8;
    const lr = 0.28;
    const l2 = 0.005;
    for (let epoch = 0; epoch < epochs; epoch += 1) {
      const stepLr = lr / (1 + epoch * 0.2);
      for (const ex of examples) {
        let z = bias;
        for (const [dim, val] of ex.vec.entries()) z += weights[dim] * val;
        const p = sigmoid(z);
        const grad = (p - ex.target) * ex.weight;
        bias -= stepLr * 0.25 * grad;
        for (const [dim, val] of ex.vec.entries()) {
          weights[dim] = Math.max(-5, Math.min(5, weights[dim] - stepLr * (grad * val + l2 * weights[dim])));
        }
      }
    }
  }

  return (Array.isArray(candidates) ? candidates : []).map((cand) => {
    if (examples.length === 0) return { ...cand, score: 0.5 };
    const vec = encodeTrackVector({
      title: cand.title || '',
      artist: cand.artist || '',
      genres: cand.genres || (cand.genre ? [cand.genre] : []),
      timeOfDay,
    });
    let z = bias;
    for (const [dim, val] of vec.entries()) z += weights[dim] * val;
    const score = Number(sigmoid(z).toFixed(4));
    return { ...cand, score };
  }).sort((a, b) => b.score - a.score);
}
