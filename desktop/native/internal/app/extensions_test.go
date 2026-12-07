package app

import (
	"context"
	"encoding/json"
	"errors"
	"net/http"
	"net/http/httptest"
	"strings"
	"sync/atomic"
	"testing"
	"time"

	"github.com/egoist/mygo/ui"

	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/audio"
	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/extensions"
	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/settings"
	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/youtube"
)

// fakeLosslessAddon serves the add-on contract with one known song.
func fakeLosslessAddon(t *testing.T) *httptest.Server {
	t.Helper()
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		switch {
		case r.URL.Path == "/manifest.json":
			json.NewEncoder(w).Encode(map[string]string{"id": "lossless", "name": "Lossless Test", "version": "1"})
		case r.URL.Path == "/search":
			json.NewEncoder(w).Encode(map[string]any{"tracks": []map[string]any{
				{"id": "t1", "title": "Tum Hi Ho", "artist": "Arijit Singh", "duration": 262},
			}})
		case strings.HasPrefix(r.URL.Path, "/stream/"):
			json.NewEncoder(w).Encode(map[string]string{"url": "https://cdn.example/t1.flac", "format": "flac", "quality": "LOSSLESS"})
		default:
			http.NotFound(w, r)
		}
	}))
	t.Cleanup(server.Close)
	return server
}

func waitForFrames(t *testing.T, tt *ui.Tester, what string, done func() bool) {
	t.Helper()
	deadline := time.Now().Add(5 * time.Second)
	for !done() {
		if time.Now().After(deadline) {
			t.Fatalf("timed out waiting for %s", what)
		}
		time.Sleep(10 * time.Millisecond)
		tt.Frame()
	}
}

func TestPlaybackAsksAddonsFirstAndRespectsTheSwitch(t *testing.T) {
	server := fakeLosslessAddon(t)
	a := newTestApp(t)
	a.settings.Addons = []extensions.Addon{{ID: "l", Name: "Lossless Test", URL: server.URL, Enabled: true}}
	song := youtube.MusicItem{VideoID: "yt1", Title: "Tum Hi Ho", Artists: "Arijit Singh", Duration: "4:22"}

	stream, ok := a.extensionSource().resolve(context.Background(), song)
	if !ok || !strings.HasPrefix(stream.URL, "http://127.0.0.1:") {
		t.Fatalf("resolve = %+v, %v; want the add-on's lossless stream, served by the local stream cache", stream, ok)
	}
	if got := addonCodec(stream); got != "FLAC • Lossless" {
		t.Errorf("addonCodec = %q", got)
	}

	other := youtube.MusicItem{VideoID: "yt2", Title: "Some Other Song", Artists: "Arijit Singh"}
	if _, ok := a.extensionSource().resolve(context.Background(), other); ok {
		t.Error("a song the add-on does not have did not fall back to YouTube")
	}

	episode := song
	episode.Kind = youtube.KindEpisode
	if _, ok := a.extensionSource().resolve(context.Background(), episode); ok {
		t.Error("a podcast episode was sent to an add-on")
	}

	// As on Android: with "Prefer extension audio" off, add-ons are still used
	// at qualities that permit them (Auto, High, Lossless), and not otherwise.
	off := false
	a.settings.PreferAddons = &off
	if _, ok := a.extensionSource().resolve(context.Background(), song); !ok {
		t.Error("Auto quality did not use add-ons with the switch off")
	}
	a.settings.AudioQuality = settings.QualityMedium
	if _, ok := a.extensionSource().resolve(context.Background(), song); ok {
		t.Error("add-ons were used at Medium quality with Prefer extension audio switched off")
	}
}

func TestAddonLookupsAreRemembered(t *testing.T) {
	var searches atomic.Int64
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		switch {
		case r.URL.Path == "/search":
			searches.Add(1)
			json.NewEncoder(w).Encode(map[string]any{"tracks": []map[string]any{{"id": "t9", "title": "Kesariya", "artist": "Arijit Singh"}}})
		case strings.HasPrefix(r.URL.Path, "/stream/"):
			json.NewEncoder(w).Encode(map[string]string{"url": "https://cdn.example/t9.flac", "format": "flac"})
		}
	}))
	defer server.Close()
	forgetLookup("remember-me")
	source := extensionSource{addons: []extensions.Addon{{ID: "x", URL: server.URL, Enabled: true}}}
	song := youtube.MusicItem{VideoID: "remember-me", Title: "Kesariya", Artists: "Arijit Singh"}
	for range 3 {
		if _, ok := source.lookup(context.Background(), song); !ok {
			t.Fatal("lookup failed")
		}
	}
	if n := searches.Load(); n != 1 {
		t.Errorf("searched the add-on %d times for one song, want once", n)
	}
	forgetLookup("remember-me")
	source.lookup(context.Background(), song)
	if n := searches.Load(); n != 2 {
		t.Errorf("after forgetting, searches = %d, want a fresh search", n)
	}
}

func TestTheNextSongIsWarmedFromTheAddonNotYouTube(t *testing.T) {
	server := fakeLosslessAddon(t)
	forgetLookup("yt-next")
	a := newTestApp(t)
	a.settings.Addons = []extensions.Addon{{ID: "l", Name: "Lossless Test", URL: server.URL, Enabled: true}}
	next := youtube.MusicItem{VideoID: "yt-next", Title: "Tum Hi Ho", Artists: "Arijit Singh"}
	if !a.extensionSource().usable(next) {
		t.Fatal("the next song is not usable with add-ons on")
	}
	var resolvedFromYouTube atomic.Bool
	a.streams = audio.NewURLs(func(ctx context.Context, videoID string) (string, time.Duration, error) {
		resolvedFromYouTube.Store(true)
		return "", 0, errors.New("unused")
	})
	a.queue.items = []youtube.MusicItem{{VideoID: "now", Title: "Now", Artists: "Someone"}, next}
	a.queue.index = 0
	a.current = a.queue.items[0]
	a.warmNext()
	deadline := time.Now().Add(3 * time.Second)
	for time.Now().Before(deadline) {
		addonLookups.Lock()
		_, warmed := addonLookups.streams["/yt-next"]
		addonLookups.Unlock()
		if warmed {
			break
		}
		time.Sleep(20 * time.Millisecond)
	}
	addonLookups.Lock()
	_, warmed := addonLookups.streams["/yt-next"]
	addonLookups.Unlock()
	if !warmed {
		t.Error("the next song was not looked up on the add-on")
	}
	if resolvedFromYouTube.Load() {
		t.Error("the next song was warmed from YouTube while add-ons are on")
	}
}
