const SYNC_TITLE = 'harmonix-cloud-sync-v1';
const EMPTY_DOC = Object.freeze({ version: 1, likes: [], playlists: [], history: [], preferences: {}, tombstones: [] });

function createLibraryService() {
  return {
    async read(_userId, client) {
      const params = new URLSearchParams({ select: 'revision,data', title: `eq.${SYNC_TITLE}`, limit: '1' });
      const rows = await client.request(`libraries?${params}`);
      const row = rows?.[0];
      return { revision: Number(row?.revision || 0), doc: row?.data || { ...EMPTY_DOC } };
    },

    async write(userId, client, baseRevision, doc) {
      const result = await client.request('rpc/write_library_document', {
        method: 'POST',
        body: JSON.stringify({ p_user_id: userId, p_base_revision: baseRevision, p_doc: doc }),
      });
      const row = Array.isArray(result) ? result[0] : result;
      return {
        conflict: Boolean(row?.conflict),
        revision: Number(row?.revision || 0),
        doc: row?.doc || { ...EMPTY_DOC },
      };
    },
  };
}

module.exports = { createLibraryService, SYNC_TITLE, EMPTY_DOC };
