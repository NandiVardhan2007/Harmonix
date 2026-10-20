import React, { useState, useEffect } from 'react';
import {
  Heart,
  Download,
  FolderOpen,
  PlusCircle,
  Link as LinkIcon,
  Music,
  Trash2,
  Play,
  FileMusic,
} from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';
import { useTheme } from '../context/ThemeContext';
import { StorageService } from '../services/storage';
import { SaavnService } from '../services/saavn';
import TrackRow from '../components/TrackRow';

export default function LibraryScreen({ onSelectPlaylist, defaultSubTab = 'playlists' }) {
  const { playQueue, playTrack } = usePlayer();
  const { activeAccent } = useTheme();

  const [subTab, setSubTab] = useState(defaultSubTab); // 'playlists' | 'downloads' | 'local' | 'import'
  const [likedSongs, setLikedSongs] = useState(() => StorageService.getLikedSongs());
  const [downloads, setDownloads] = useState(() => StorageService.getDownloads());
  const [playlists, setPlaylists] = useState(() => StorageService.getPlaylists());
  const [localTracks, setLocalTracks] = useState([]);
  const [localFolder, setLocalFolder] = useState('');
  const [scanning, setScanning] = useState(false);

  // Importer
  const [importInput, setImportInput] = useState('');
  const [importing, setImporting] = useState(false);

  useEffect(() => {
    const handleStorageChange = () => {
      setLikedSongs(StorageService.getLikedSongs());
      setDownloads(StorageService.getDownloads());
      setPlaylists(StorageService.getPlaylists());
    };
    handleStorageChange();
    window.addEventListener('harmonix:storage-change', handleStorageChange);
    return () => window.removeEventListener('harmonix:storage-change', handleStorageChange);
  }, []);

  const handleScanLocal = async () => {
    if (window.harmonixDesktop?.chooseFolder) {
      const chosen = await window.harmonixDesktop.chooseFolder();
      if (chosen) {
        setLocalFolder(chosen);
        setScanning(true);
        const files = await window.harmonixDesktop.scanLocalDirectory(chosen);
        setLocalTracks(files);
        setScanning(false);
      }
    }
  };

  const handleImport = async (e) => {
    e.preventDefault();
    if (!importInput.trim()) return;
    setImporting(true);

    try {
      // Check if it's plaintext tracklist or search term
      const lines = importInput.split(/\r?\n/).map((l) => l.trim()).filter(Boolean);
      const importedTracks = [];

      for (const line of lines.slice(0, 30)) {
        const clean = line.replace(/^\d+[\.\-\s]+/, ''); // strip numbers
        const res = await SaavnService.search(clean, 1);
        if (res.length > 0) importedTracks.push(res[0]);
      }

      if (importedTracks.length > 0) {
        const newPl = StorageService.createPlaylist(`Imported Playlist (${importedTracks.length})`);
        importedTracks.forEach((t) => StorageService.addTrackToPlaylist(newPl.id, t));
        setPlaylists(StorageService.getPlaylists());
        setImportInput('');
        setSubTab('playlists');
        if (onSelectPlaylist) onSelectPlaylist(newPl);
      }
    } catch (err) {
      console.warn('Import failed:', err);
    } finally {
      setImporting(false);
    }
  };

  return (
    <div className="flex-1 overflow-y-auto px-8 py-7 pb-36 space-y-7 select-none">
      {/* Header & Sub-Tabs */}
      <div>
        <h1 className="text-3xl font-extrabold text-white tracking-tight mb-4">
          Your Library
        </h1>

        <div className="flex items-center gap-2 border-b border-[#24242E] pb-3">
          {[
            { id: 'playlists', label: 'Playlists' },
            { id: 'downloads', label: `Downloads (${downloads.length})` },
            { id: 'local', label: 'Local Files' },
            { id: 'import', label: 'Universal Importer' },
          ].map((tab) => (
            <button
              key={tab.id}
              onClick={() => setSubTab(tab.id)}
              className={`px-4 py-1.5 rounded-full text-xs font-bold transition-all ${
                subTab === tab.id
                  ? 'bg-white text-black shadow'
                  : 'bg-[#1C1C24] text-gray-400 hover:text-white hover:bg-[#262632]'
              }`}
            >
              {tab.label}
            </button>
          ))}
        </div>
      </div>

      {/* PLAYLISTS TAB */}
      {subTab === 'playlists' && (
        <div className="space-y-6">
          {/* Liked Songs Big Card */}
          <div
            onClick={() => {
              if (likedSongs.length > 0) {
                playQueue(likedSongs, 0);
              }
            }}
            className="p-6 rounded-2xl bg-gradient-to-br from-indigo-700 via-purple-700 to-pink-800 text-white shadow-2xl flex flex-col justify-between h-48 cursor-pointer relative overflow-hidden group"
          >
            <div className="space-y-1">
              <div className="font-extrabold text-2xl tracking-tight">Liked Songs</div>
              <div className="text-xs text-white/80 font-medium">
                {likedSongs.length} favorite tracks
              </div>
            </div>

            <div className="flex items-center justify-between">
              <span className="text-xs font-semibold text-white/90">
                {likedSongs.length > 0 ? 'Click to Play All' : 'Heart any song to save here'}
              </span>
              <button
                className="w-12 h-12 rounded-full bg-white text-black flex items-center justify-center shadow-xl group-hover:scale-105 active:scale-95 transition-all"
                title="Play All"
              >
                <Play size={20} fill="black" className="ml-0.5" />
              </button>
            </div>
          </div>

          {/* Liked Songs Tracklist Preview */}
          {likedSongs.length > 0 && (
            <div className="space-y-2">
              <h2 className="text-base font-bold text-white">Favorite Songs</h2>
              <div className="bg-[#16161C] border border-[#262632] rounded-2xl overflow-hidden divide-y divide-[#22222E]">
                {likedSongs.map((t, i) => (
                  <TrackRow
                    key={t.id || i}
                    track={t}
                    index={i}
                    onPlay={() => playQueue(likedSongs, i)}
                  />
                ))}
              </div>
            </div>
          )}

          {/* Custom Playlists list */}
          {playlists.length > 0 && (
            <div className="space-y-3">
              <h2 className="text-base font-bold text-white">Your Playlists</h2>
              <div className="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-3 gap-3">
                {playlists.map((pl) => (
                  <div
                    key={pl.id}
                    onClick={() => onSelectPlaylist(pl)}
                    className="p-4 rounded-xl bg-[#1A1A22] hover:bg-[#22222E] border border-[#282836] cursor-pointer transition-colors flex items-center justify-between group"
                  >
                    <div className="flex items-center gap-3 truncate">
                      <div className="w-10 h-10 rounded-lg bg-[#282834] flex items-center justify-center text-white">
                        <Music size={18} />
                      </div>
                      <div className="truncate">
                        <div className="font-bold text-xs text-white truncate">{pl.name}</div>
                        <div className="text-[11px] text-gray-400">
                          {pl.tracks?.length || 0} songs
                        </div>
                      </div>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          )}
        </div>
      )}

      {/* DOWNLOADS TAB */}
      {subTab === 'downloads' && (
        <div className="space-y-4">
          <div className="flex items-center justify-between">
            <h2 className="text-lg font-bold text-white tracking-tight">Offline Music Downloads</h2>
            {downloads.length > 0 && (
              <button
                onClick={() => playQueue(downloads, 0)}
                className="flex items-center gap-2 px-5 py-2 rounded-full text-xs font-bold text-white shadow"
                style={{ background: activeAccent.hex }}
              >
                <Play size={14} fill="white" />
                <span>Play All Offline</span>
              </button>
            )}
          </div>

          {downloads.length === 0 ? (
            <div className="py-16 text-center text-gray-500 bg-[#16161C] border border-[#262632] rounded-2xl space-y-2">
              <Download size={32} className="mx-auto text-gray-600" />
              <div className="text-sm font-semibold text-gray-400">No Downloads Yet</div>
              <div className="text-xs text-gray-600">
                Tap the Download icon on any song to save it for 100% offline playback with embedded LRC lyrics!
              </div>
            </div>
          ) : (
            <div className="bg-[#16161C] border border-[#262632] rounded-2xl overflow-hidden divide-y divide-[#22222E]">
              {downloads.map((track, i) => (
                <TrackRow
                  key={track.id || i}
                  track={track}
                  index={i}
                  onPlay={() => playQueue(downloads, i)}
                />
              ))}
            </div>
          )}
        </div>
      )}

      {/* LOCAL FILES TAB */}
      {subTab === 'local' && (
        <div className="space-y-4">
          <div className="flex items-center justify-between">
            <div>
              <h2 className="text-lg font-bold text-white tracking-tight">Local Music Library</h2>
              <p className="text-xs text-gray-400 mt-0.5">
                Scan your computer folders (.mp3, .m4a, .flac, .wav)
              </p>
            </div>
            <button
              onClick={handleScanLocal}
              className="flex items-center gap-2 px-4 py-2 rounded-xl text-xs font-bold text-white bg-[#22222E] hover:bg-[#2C2C3A] border border-[#333344] transition-colors"
            >
              <FolderOpen size={16} />
              <span>{localFolder ? 'Change Folder' : 'Choose Music Folder'}</span>
            </button>
          </div>

          {localFolder && (
            <div className="text-xs font-mono text-gray-500 bg-[#141418] px-3 py-1.5 rounded-lg border border-[#222228] truncate">
              {localFolder}
            </div>
          )}

          {localTracks.length > 0 ? (
            <div className="bg-[#16161C] border border-[#262632] rounded-2xl overflow-hidden divide-y divide-[#22222E]">
              {localTracks.map((track, i) => (
                <TrackRow
                  key={track.id || i}
                  track={track}
                  index={i}
                  onPlay={() => playQueue(localTracks, i)}
                />
              ))}
            </div>
          ) : (
            <div className="py-16 text-center text-gray-500 bg-[#16161C] border border-[#262632] rounded-2xl space-y-2">
              <FileMusic size={32} className="mx-auto text-gray-600" />
              <div className="text-sm font-semibold text-gray-400">No Local Files Scanned</div>
              <div className="text-xs text-gray-600">
                Click "Choose Music Folder" to select your music directory.
              </div>
            </div>
          )}
        </div>
      )}

      {/* UNIVERSAL IMPORTER TAB */}
      {subTab === 'import' && (
        <div className="max-w-2xl space-y-4">
          <h2 className="text-lg font-bold text-white tracking-tight">Universal Playlist Importer</h2>
          <p className="text-xs text-gray-400">
            Paste a tracklist (one song per line) or Spotify/YouTube title list. Harmonix will match and build a complete streaming playlist automatically.
          </p>

          <form onSubmit={handleImport} className="space-y-3">
            <textarea
              rows={6}
              value={importInput}
              onChange={(e) => setImportInput(e.target.value)}
              placeholder={`Samayama - Anurag Kulkarni\nNaatu Naatu - Rahul Sipligunj\nOo Antava - Indravathi Chauhan`}
              className="w-full bg-[#16161C] border border-[#262632] rounded-xl p-4 text-xs text-white placeholder-gray-500 outline-none leading-relaxed font-mono"
            />
            <button
              type="submit"
              disabled={importing || !importInput.trim()}
              className="flex items-center gap-2 px-6 py-2.5 rounded-xl text-xs font-bold text-white shadow transition-all hover:scale-105 disabled:opacity-50"
              style={{ background: activeAccent.hex }}
            >
              <LinkIcon size={14} />
              <span>{importing ? 'Matching Songs...' : 'Import Playlist'}</span>
            </button>
          </form>
        </div>
      )}
    </div>
  );
}
