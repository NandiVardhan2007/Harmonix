package legacy

import (
	"crypto/sha256"
	"encoding/binary"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"os"
	"path/filepath"
	"runtime"
	"strings"
	"unicode/utf16"

	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/fsutil"
	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/lansync"
	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/offline"
	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/youtube"
	"github.com/syndtr/goleveldb/leveldb"
	"github.com/syndtr/goleveldb/leveldb/opt"
)

type preferences struct {
	Dynamic   *bool `json:"dynamicArtworkTheme"`
	Normalize *bool `json:"audioNormalization"`
	Autoplay  *bool `json:"autoplay"`
	Crossfade *int  `json:"crossfadeDuration"`
}
type track struct {
	ID, Title, Artist, Album, ImageURL, Source, LocalPath string
	DurationMS                                            int
}
type playStat struct {
	Track      track
	Count      int
	LastPlayed int64
}

type snapshot struct {
	Version   int
	Stats     []playStat
	downloads []track
	Lists     []lansync.PlaylistSyncDTO
	Settings  preferences
}

func tracks(items []track) []lansync.TrackDTO {
	result := make([]lansync.TrackDTO, 0, len(items))
	for _, item := range items {
		if item.Title == "" {
			continue
		}
		id := ""
		if item.Source == "youtube" || strings.HasPrefix(item.ID, "yt_") {
			id = strings.TrimPrefix(item.ID, "yt_")
		}
		result = append(result, lansync.TrackDTO{VideoID: id, Title: item.Title, Artist: item.Artist, Album: item.Album, Thumbnail: item.ImageURL, DurationSec: item.DurationMS / 1000})
	}
	return result
}
func decode(b []byte) ([]byte, error) {
	if len(b) == 0 {
		return nil, errors.New("empty Chromium value")
	}
	switch b[0] {
	case 1:
		r := make([]rune, len(b)-1)
		for i, v := range b[1:] {
			r[i] = rune(v)
		}
		return []byte(string(r)), nil
	case 0:
		if len(b)%2 != 1 {
			break
		}
		units := make([]uint16, (len(b)-1)/2)
		for i := range units {
			units[i] = binary.LittleEndian.Uint16(b[1+i*2:])
		}
		return []byte(string(utf16.Decode(units))), nil
	}
	return nil, errors.New("unknown Chromium string encoding")
}
func readOrigin(db *leveldb.DB, origin string) (snapshot, bool, error) {
	var result snapshot
	var liked, recent, downloads []track
	var playlists []struct {
		ID, Name string
		Tracks   []track
	}
	var stats []playStat
	found := false
	for key, dest := range map[string]any{"liked_songs": &liked, "history": &recent, "downloads": &downloads, "playlists": &playlists, "play_stats": &stats, "settings": &result.Settings} {
		raw, e := db.Get([]byte("_"+origin+"\x00\x01harmonix_"+key), nil)
		if errors.Is(e, leveldb.ErrNotFound) {
			continue
		}
		if e != nil {
			return result, false, e
		}
		value, e := decode(raw)
		if e != nil {
			return result, false, e
		}
		if e = json.Unmarshal(value, dest); e != nil {
			return result, false, fmt.Errorf("legacy %s: %w", key, e)
		}
		found = true
	}
	add := func(id, title string, items []track) {
		result.Lists = append(result.Lists, lansync.PlaylistSyncDTO{SyncID: "legacy:" + id, Title: title, Tracks: tracks(items)})
	}
	if len(liked) > 0 {
		add("liked", "Liked songs", liked)
	}
	if len(recent) > 0 {
		add("history", "Recently played", recent)
	}
	result.Version = 2
	result.Stats = stats
	result.downloads = downloads
	if len(downloads) > 0 {
		add("downloads", "Previously downloaded", downloads)
	}
	if len(stats) > 0 {
		var top []track
		for _, s := range stats {
			top = append(top, s.Track)
		}
		add("top", "Most played", top)
	}
	for _, p := range playlists {
		add("playlist:"+p.ID, p.Name, p.Tracks)
	}
	return result, found, nil
}

func profiles() []string {
	config, _ := os.UserConfigDir()
	var paths []string
	for _, name := range []string{"Harmonix", "harmonix-desktop"} {
		paths = append(paths, filepath.Join(config, name, "Local Storage", "leveldb"))
	}
	if runtime.GOOS == "windows" {
		paths = append(paths, filepath.Join(os.Getenv("LOCALAPPDATA"), "com.harmonix.music", "EBWebView", "Default", "Local Storage", "leveldb"))
	}
	return paths
}

// Import stores only library metadata and compatible preferences. The old profile is read-only.
func Import(dir string) ([]lansync.PlaylistSyncDTO, error) {
	file := filepath.Join(dir, "legacy-library.json")
	var s snapshot
	raw, e := os.ReadFile(file)
	if e == nil {
		if e = json.Unmarshal(raw, &s); e != nil || s.Version >= 2 {
			return s.Lists, e
		}
	}
	if e != nil && !errors.Is(e, os.ErrNotExist) {
		return nil, e
	}
	previous := s.Lists
	for _, path := range profiles() {
		if _, e = os.Stat(filepath.Join(path, "CURRENT")); errors.Is(e, os.ErrNotExist) {
			continue
		} else if e != nil {
			return nil, e
		}
		db, e := leveldb.OpenFile(path, &opt.Options{ReadOnly: true, ErrorIfMissing: true})
		if e != nil {
			return nil, e
		}
		found := false
		for _, origin := range []string{"http://localhost:42800", "file://", "http://tauri.localhost", "https://tauri.localhost", "tauri://localhost", "http://localhost:5173"} {
			s, found, e = readOrigin(db, origin)
			if found || e != nil {
				break
			}
		}
		db.Close()
		if e != nil {
			return nil, e
		}
		if !found {
			continue
		}
		settingsPath := filepath.Join(dir, "settings.json")
		if _, e = os.Stat(settingsPath); errors.Is(e, os.ErrNotExist) {
			p := s.Settings
			fields := map[string]any{}
			if p.Dynamic != nil {
				fields["dynamic"] = *p.Dynamic
			}
			if p.Normalize != nil {
				fields["normalizeLoudness"] = *p.Normalize
			}
			if p.Autoplay != nil {
				fields["autoPlay"] = *p.Autoplay
			}
			if p.Crossfade != nil {
				fields["crossfade"] = *p.Crossfade > 0
				fields["crossfadeSeconds"] = *p.Crossfade
			}
			if len(fields) > 0 {
				raw, _ = json.Marshal(fields)
				if e = fsutil.WriteFileAtomic(settingsPath, raw, 0600); e != nil {
					return nil, e
				}
			}
		} else if e != nil {
			return nil, e
		}
		if e = importDownloads(filepath.Join(dir, "Downloads"), s.downloads); e != nil {
			return nil, e
		}
		raw, e = json.Marshal(s)
		if e != nil {
			return nil, e
		}
		if e = fsutil.WriteFileAtomic(file, raw, 0600); e != nil {
			return nil, e
		}
		return s.Lists, nil
	}
	return previous, nil
}

func importDownloads(dir string, entries []track) error {
	if len(entries) == 0 {
		return nil
	}
	if err := os.MkdirAll(dir, 0700); err != nil {
		return err
	}
	lib := offline.Read(dir)
	for _, entry := range entries {
		ext := strings.ToLower(filepath.Ext(entry.LocalPath))
		switch ext {
		case ".mp3", ".m4a", ".aac", ".ogg", ".opus", ".flac", ".wav", ".webm", ".mp4":
		default:
			continue
		}
		if !filepath.IsAbs(entry.LocalPath) || entry.ID == "" {
			continue
		}
		id := "legacy:" + entry.Source + ":" + entry.ID
		if entry.Source == "youtube" || strings.HasPrefix(entry.ID, "yt_") {
			id = strings.TrimPrefix(entry.ID, "yt_")
		}
		if _, exists := lib.Song(id); exists {
			continue
		}
		name := fmt.Sprintf("%x%s", sha256.Sum256([]byte(id)), ext)
		err := copyAudio(entry.LocalPath, filepath.Join(dir, name))
		if errors.Is(err, os.ErrNotExist) {
			continue
		}
		if err != nil {
			return err
		}
		lib.Add(offline.Song{Item: youtube.MusicItem{VideoID: id, Title: entry.Title, Artist: entry.Artist, Album: entry.Album, Thumbnail: entry.ImageURL, Kind: youtube.KindTrack}, File: name, Single: true})
	}
	return offline.Write(dir, lib)
}

func copyAudio(src, dst string) error {
	in, err := os.Open(src)
	if err != nil {
		return err
	}
	defer in.Close()
	info, err := in.Stat()
	if err != nil {
		return err
	}
	if !info.Mode().IsRegular() {
		return fmt.Errorf("download is not a regular file")
	}
	tmp, err := os.CreateTemp(filepath.Dir(dst), ".audio-import-*")
	if err != nil {
		return err
	}
	defer os.Remove(tmp.Name())
	_, copyErr := io.Copy(tmp, in)
	closeErr := tmp.Close()
	if copyErr != nil {
		return copyErr
	}
	if closeErr != nil {
		return closeErr
	}
	return os.Rename(tmp.Name(), dst)
}
