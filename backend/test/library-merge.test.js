const test = require('node:test');
const assert = require('node:assert/strict');
const { mergeLibraries } = require('../src/services/library-merge');

const track = (id, source = 'saavn', title = id) => ({ id, source, title });

test('merges concurrent likes by stable track identity without dropping either device change', () => {
  const merged = mergeLibraries(
    { likes: [{ track: track('a'), updatedAt: '2026-01-02T00:00:00Z' }] },
    { likes: [{ track: track('b'), updatedAt: '2026-01-01T00:00:00Z' }] },
  );
  assert.deepEqual(merged.likes.map((like) => like.track.id).sort(), ['a', 'b']);
});

test('sorts history newest first, deduplicates events, and caps the result', () => {
  const local = { history: Array.from({ length: 4 }, (_, i) => ({ id: `t${i}`, source: 'saavn', playedAt: `2026-01-0${i + 1}T00:00:00Z` })) };
  const cloud = { history: [{ id: 't3', source: 'saavn', playedAt: '2026-01-04T00:00:00Z' }, { id: 'new', source: 'yt', playedAt: '2026-01-05T00:00:00Z' }] };
  const merged = mergeLibraries(local, cloud, { maxHistory: 3 });
  assert.deepEqual(merged.history.map((item) => item.id), ['new', 't3', 't2']);
});

test('merges playlist membership by stable track identity', () => {
  const merged = mergeLibraries(
    { playlists: [{ id: 'p', tracks: [{ ...track('a'), addedAt: '2026-01-02T00:00:00Z' }] }] },
    { playlists: [{ id: 'p', tracks: [{ ...track('b'), addedAt: '2026-01-01T00:00:00Z' }] }] },
  );
  assert.deepEqual(merged.playlists[0].tracks.map((item) => item.id).sort(), ['a', 'b']);
});

test('uses the newest playlist metadata snapshot', () => {
  const merged = mergeLibraries(
    { playlists: [{ id: 'p', name: 'Local', updatedAt: '2026-01-02T00:00:00Z', tracks: [] }] },
    { playlists: [{ id: 'p', name: 'Cloud', updatedAt: '2026-01-01T00:00:00Z', tracks: [] }] },
  );
  assert.equal(merged.playlists[0].name, 'Local');
});

test('merges preferences using each setting timestamp', () => {
  const merged = mergeLibraries(
    { preferences: { accent: { value: 2, updatedAt: '2026-01-02T00:00:00Z' } } },
    { preferences: { accent: { value: 1, updatedAt: '2026-01-01T00:00:00Z' }, locale: { value: 'en', updatedAt: '2026-01-01T00:00:00Z' } } },
  );
  assert.deepEqual(merged.preferences, {
    accent: { value: 2, updatedAt: '2026-01-02T00:00:00Z' },
    locale: { value: 'en', updatedAt: '2026-01-01T00:00:00Z' },
  });
});

test('retains tombstones and applies newer deletions over stale entities', () => {
  const merged = mergeLibraries(
    { likes: [{ track: track('a'), updatedAt: '2026-01-01T00:00:00Z' }] },
    { likes: [{ track: track('a'), updatedAt: '2026-01-02T00:00:00Z' }], tombstones: [{ type: 'like', id: 'a', source: 'saavn', deletedAt: '2026-01-03T00:00:00Z' }] },
  );
  assert.deepEqual(merged.likes, []);
  assert.equal(merged.tombstones[0].id, 'a');
});
