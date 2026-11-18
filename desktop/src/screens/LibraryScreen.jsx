import React, { useState, useEffect } from 'react';
import {
  Heart,
  Download,
  FolderOpen,
  Link as LinkIcon,
  Music,
  Play,
  FileMusic,
} from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';
import { useTheme } from '../context/ThemeContext';
import { StorageService } from '../services/storage';
import { SaavnService } from '../services/saavn';
import TrackRow from '../components/TrackRow';

export default function LibraryScreen({ onSelectPlaylist, defaultSubTab = 'playlists' }) {
  const { playQueue } = usePlayer();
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
      const lines = importInput.split(/\r?\n/).map((l) => l.trim()).filter(Boolean);
      const importedTracks = [];

      for (const line of lines.slice(0, 30)) {
        const clean = line.replace(/^\d+[\.\-\s]+/, '');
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
    <div className="flex-1 overflow-y-auto px-7 lg:px-9 py-6 pb-28 space-y-6 select-none scrollbar-none">
      {/* Header & Apple Segmented Control */}
      <div className="space-y-4 border-b border-white/[0.06] pb-5">
        <h1 className="text-2xl lg:text-3xl font-bold text-white tracking-tight">
          Library
        </h1>

        <div className="p-0.5 rounded-lg bg-white/[0.06] border border-white/[0.06] inline-flex items-center overflow-x-auto max-w-full scrollbar-none">
          {[
            { id: 'playlists', label: 'Playlists' },
            { id: 'downloads', label: `Downloaded (${downloads.length})` },
            { id: 'local', label: 'Local Files' },
            { id: 'import', label: 'Universal Importer' },
          ].map((tab) => (
            <button
              key={tab.id}
              onClick={() => setSubTab(tab.id)}
              className={`px-3.5 py-1 rounded-md text-xs font-medium transition-all flex-shrink-0 cursor-pointer ${
                subTab === tab.id
                  ? 'bg-white text-black font-semibold shadow-xs'
                  : 'text-white/60 hover:text-white'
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
          {/* Liked Songs Editorial Card */}
          <div
            onClick={() => {
              if (likedSongs.length > 0) {
                playQueue(likedSongs, 0);
              }
            }}
            className="p-6 rounded-2xl bg-gradient-to-tr from-[#FA2D48]/80 via-[#991B1B]/70 to-[#1C1C22] text-white shadow-md flex flex-col justify-between h-44 cursor-pointer relative overflow-hidden group border border-white/[0.08]"
          >
            <div className="space-y-1">
              <span className="text-[10px] font-semibold tracking-wider text-white/60 uppercase">
                Harmonix Collection
              </span>
              <div className="font-bold text-2xl tracking-tight">Liked Songs</div>
              <div className="text-xs text-white/70">
                {likedSongs.length} favorites
              </div>
            </div>

            <div className="flex items-center justify-between">
              <span className="text-xs text-white/80">
                {likedSongs.length > 0 ? 'Click to play all favorites' : 'Heart any song to save here'}
              </span>
              <button
                className="w-10 h-10 rounded-full bg-white text-black flex items-center justify-center shadow-lg group-hover:scale-105 active:scale-95 transition-all"
                title="Play All"
              >
                <Play size={16} fill="black" strokeWidth={0} className="ml-0.5" />
              </button>
            </div>
          </div>

          {/* Liked Songs List Preview */}
          {likedSongs.length > 0 && (
            <div className="space-y-3">
              <div className="flex items-center justify-between">
                <h2 className="text-[17px] font-semibold text-white tracking-tight">
                  Favorite Tracks
                </h2>
                <button
                  onClick={() => playQueue(likedSongs, 0)}
                  className="text-xs font-medium text-white/50 hover:text-white transition-colors cursor-pointer"
                >
                  Play All
                </button>
              </div>
              <div className="bg-white/[0.03] border border-white/[0.06] rounded-xl p-1.5 divide-y divide-white/[0.04]">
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

          {/* Custom Playlists Grid */}
          {playlists.length > 0 && (
            <div className="space-y-3">
              <h2 className="text-[17px] font-semibold text-white tracking-tight">
                Your Playlists
              </h2>
              <div className="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-3 gap-2.5">
                {playlists.map((pl) => (
                  <div
                    key={pl.id}
                    onClick={() => onSelectPlaylist(pl)}
                    className="p-3.5 rounded-xl bg-white/[0.04] hover:bg-white/[0.08] border border-white/[0.06] hover:border-white/[0.12] cursor-pointer transition-all flex items-center justify-between group shadow-xs"
                  >
                    <div className="flex items-center gap-3 truncate">
                      <div className="w-10 h-10 rounded-lg bg-white/[0.06] flex items-center justify-center text-white/60 group-hover:text-white flex-shrink-0">
                        <Music size={16} />
                      </div>
                      <div className="truncate">
                        <div className="font-medium text-xs text-white truncate">{pl.name}</div>
                        <div className="text-[11px] text-white/50">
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
            <h2 className="text-[17px] font-semibold text-white tracking-tight">
              Downloaded Music
            </h2>
            {downloads.length > 0 && (
              <button
                onClick={() => playQueue(downloads, 0)}
                className="flex items-center gap-2 px-4 py-1.5 rounded-lg text-xs font-semibold text-white shadow-xs hover:brightness-110 active:scale-95 transition-all"
                style={{ background: activeAccent.hex }}
              >
                <Play size={13} fill="white" strokeWidth={0} />
                <span>Play All Offline</span>
              </button>
            )}
          </div>

          {downloads.length === 0 ? (
            <div className="py-16 text-center text-white/40 bg-white/[0.02] border border-white/[0.06] rounded-2xl space-y-2">
              <Download size={28} className="mx-auto text-white/30" />
              <div className="text-sm font-semibold text-white/80">No Downloads Yet</div>
              <div className="text-xs text-white/40">
                Click the download icon on any song to save it for offline listening.
              </div>
            </div>
          ) : (
            <div className="bg-white/[0.03] border border-white/[0.06] rounded-xl p-1.5 divide-y divide-white/[0.04]">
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
              <h2 className="text-[17px] font-semibold text-white tracking-tight">
                Local Music Files
              </h2>
              <p className="text-[12px] text-white/50 mt-0.5">
                Scan your computer for audio files (.mp3, .m4a, .flac, .wav)
              </p>
            </div>
            <button
              onClick={handleScanLocal}
              className="flex items-center gap-2 px-3.5 py-1.5 rounded-lg text-xs font-medium text-white bg-white/[0.08] hover:bg-white/[0.12] border border-white/[0.08] transition-all cursor-pointer"
            >
              <FolderOpen size={15} />
              <span>{localFolder ? 'Change Folder' : 'Choose Music Folder'}</span>
            </button>
          </div>

          {localFolder && (
            <div className="text-xs font-mono text-white/50 bg-white/[0.03] px-3 py-1.5 rounded-lg border border-white/[0.06] truncate">
              {localFolder}
            </div>
          )}

          {localTracks.length > 0 ? (
            <div className="bg-white/[0.03] border border-white/[0.06] rounded-xl p-1.5 divide-y divide-white/[0.04]">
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
            <div className="py-16 text-center text-white/40 bg-white/[0.02] border border-white/[0.06] rounded-2xl space-y-2">
              <FileMusic size={28} className="mx-auto text-white/30" />
              <div className="text-sm font-semibold text-white/80">No Local Files Found</div>
              <div className="text-xs text-white/40">
                Click "Choose Music Folder" to select your music directory.
              </div>
            </div>
          )}
        </div>
      )}

      {/* UNIVERSAL IMPORTER TAB */}
      {subTab === 'import' && (
        <div className="max-w-2xl space-y-4">
          <div>
            <h2 className="text-[17px] font-semibold text-white tracking-tight">
              Universal Playlist Importer
            </h2>
            <p className="text-[12px] text-white/50 mt-0.5">
              Paste a tracklist (one song per line). Harmonix matches and compiles the lossless playlist automatically.
            </p>
          </div>

          <form onSubmit={handleImport} className="space-y-3">
            <textarea
              rows={6}
              value={importInput}
              onChange={(e) => setImportInput(e.target.value)}
              placeholder={`Samayama - Anurag Kulkarni\nNaatu Naatu - Rahul Sipligunj\nOo Antava - Indravathi Chauhan`}
              className="w-full bg-white/[0.04] border border-white/[0.08] rounded-xl p-3.5 text-xs text-white placeholder-white/30 outline-none leading-relaxed font-mono focus:border-white/[0.22]"
            />
            <button
              type="submit"
              disabled={importing || !importInput.trim()}
              className="flex items-center gap-2 px-5 py-2 rounded-lg text-xs font-semibold text-white shadow-xs transition-all hover:brightness-110 active:scale-95 disabled:opacity-40 cursor-pointer"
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
