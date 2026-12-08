package app

import (
	"context"
	"errors"
	"log"
	"os"
	"slices"
	"strings"
	"sync"
	"time"

	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/addonstream"
	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/extensions"
	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/youtube"
)

// addonBudget bounds how long playback waits on add-ons before falling back
// to YouTube, so a slow server never eats the whole resolve timeout.
const addonBudget = 30 * time.Second

// addonClient is shared by playback and the settings page; tests replace it.
var addonClient = extensions.NewClient()

var (
	addonStreamsMu    sync.Mutex
	addonStreamsProxy *addonstream.Proxy
	addonStreamsErr   error
	addonStreamsInit  bool
)

func addonStreams() (*addonstream.Proxy, error) {
	addonStreamsMu.Lock()
	defer addonStreamsMu.Unlock()
	if !addonStreamsInit {
		addonStreamsProxy, addonStreamsErr = addonstream.New(os.TempDir(), nil)
		addonStreamsInit = true
	}
	return addonStreamsProxy, addonStreamsErr
}

// closeAddonStreams stops the downloads and removes their files on quit.
func closeAddonStreams() {
	addonStreamsMu.Lock()
	proxy := addonStreamsProxy
	addonStreamsProxy = nil
	addonStreamsErr = nil
	addonStreamsInit = false
	addonStreamsMu.Unlock()
	if proxy != nil {
		proxy.Close()
	}
}

// cacheSource is the address the song cache copies a song from. An add-on
// song comes from the local stream cache, marked as a background copy so it
// never keeps a skipped song downloading.
func cacheSource(url string) string {
	if strings.HasPrefix(url, "http://127.0.0.1:") {
		return addonstream.BackgroundCopy(url)
	}
	return url
}

// addonContentType is the MIME type for an add-on's stream format.
func addonContentType(format string) string {
	switch strings.ToLower(format) {
	case "flac":
		return "audio/flac"
	case "mp3":
		return "audio/mpeg"
	case "m4a", "mp4", "aac", "alac":
		return "audio/mp4"
	case "ogg", "opus", "vorbis":
		return "audio/ogg"
	case "wav":
		return "audio/wav"
	}
	return ""
}

// extensionSource is what playback needs to ask add-ons for a song. It is a
// copy taken on the UI thread, because resolving runs in the background.
type extensionSource struct {
	addons    []extensions.Addon
	preferred string
}

// addonsAllowed is the Android app's rule: add-ons are asked when "Prefer
// extension audio" is on, or the audio quality is one that uses them
// (Auto, High, Lossless).
func (a *app) addonsAllowed() bool {
	return a.settings.ExtensionAudio() || a.settings.AudioQuality.PermitsAddons()
}

func (a *app) extensionSource() extensionSource {
	if !a.addonsAllowed() || !extensions.Enabled(a.settings.Addons) {
		return extensionSource{}
	}
	return extensionSource{addons: slices.Clone(a.settings.Addons), preferred: a.settings.PreferredAddonID}
}

// usable reports whether item can come from the add-ons at all.
func (e extensionSource) usable(item youtube.MusicItem) bool {
	return len(e.addons) > 0 && !item.IsEpisode() && strings.TrimSpace(item.Title) != "" && itemArtist(item) != ""
}

func itemArtist(item youtube.MusicItem) string {
	artist := item.Artists
	if artist == "" {
		artist = item.Artist
	}
	return strings.TrimSpace(strings.ReplaceAll(artist, " - Topic", ""))
}

// addonLookups remembers which add-on stream answered for a song, so playing
// it again, or the next song warmed up beforehand, skips the add-on search.
var addonLookups = struct {
	sync.Mutex
	streams map[string]addonLookup
}{streams: map[string]addonLookup{}}

type addonLookup struct {
	stream extensions.Stream
	at     time.Time
}

const addonLookupTTL = 15 * time.Minute

// lookup finds item on the add-ons, using a recent answer when there is one.
func (e extensionSource) lookup(ctx context.Context, item youtube.MusicItem) (extensions.Stream, bool) {
	key := e.preferred + "/" + item.VideoID
	addonLookups.Lock()
	cached, ok := addonLookups.streams[key]
	addonLookups.Unlock()
	if ok && time.Since(cached.at) < addonLookupTTL {
		return cached.stream, true
	}
	ctx, cancel := context.WithTimeout(ctx, addonBudget)
	defer cancel()
	stream, err := addonClient.Resolve(ctx, e.addons, e.preferred, item.Title, itemArtist(item), parseDuration(item.Duration))
	if err != nil {
		if !errors.Is(err, extensions.ErrNoMatch) {
			log.Printf("playback: add-ons failed video_id=%s: %v", item.VideoID, err)
		}
		return extensions.Stream{}, false
	}
	addonLookups.Lock()
	if len(addonLookups.streams) > 200 {
		addonLookups.streams = map[string]addonLookup{}
	}
	addonLookups.streams[key] = addonLookup{stream, time.Now()}
	addonLookups.Unlock()
	return stream, true
}

// forgetLookup drops a remembered answer that stopped working.
func forgetLookup(videoID string) {
	addonLookups.Lock()
	defer addonLookups.Unlock()
	for key := range addonLookups.streams {
		if strings.HasSuffix(key, "/"+videoID) {
			delete(addonLookups.streams, key)
		}
	}
}

// resolve asks the add-ons for item, the way the Android app does before
// YouTube, and returns a stream served by the local stream cache.
func (e extensionSource) resolve(ctx context.Context, item youtube.MusicItem) (extensions.Stream, bool) {
	if !e.usable(item) {
		return extensions.Stream{}, false
	}
	proxy, proxyErr := addonStreams()
	if proxyErr == nil && proxy.Failed(item.VideoID) {
		log.Printf("playback: add-on could not deliver video_id=%s recently, using YouTube", item.VideoID)
		forgetLookup(item.VideoID)
		return extensions.Stream{}, false
	}
	stream, ok := e.lookup(ctx, item)
	if !ok {
		log.Printf("playback: no add-on stream video_id=%s, using YouTube", item.VideoID)
		return extensions.Stream{}, false
	}
	log.Printf("playback: add-on %q stream video_id=%s format=%s quality=%s", stream.Addon, item.VideoID, stream.Format, stream.Quality)
	if proxyErr != nil {
		log.Printf("playback: add-on streams play directly: %v", proxyErr)
		return stream, true
	}
	local, err := proxy.Open(item.VideoID, stream.URL, addonContentType(stream.Format))
	if err != nil {
		log.Printf("playback: add-on stream plays directly video_id=%s: %v", item.VideoID, err)
		return stream, true
	}
	stream.URL = local
	return stream, true
}

// prefetch looks up the next song and fetches the start of its add-on
// stream while the current song plays, so it starts at once.
func (e extensionSource) prefetch(ctx context.Context, item youtube.MusicItem) {
	if !e.usable(item) {
		return
	}
	proxy, err := addonStreams()
	if err != nil || proxy.Failed(item.VideoID) {
		return
	}
	if stream, ok := e.lookup(ctx, item); ok {
		log.Printf("playback: warming add-on stream for next video_id=%s", item.VideoID)
		proxy.Prefetch(item.VideoID, stream.URL, addonContentType(stream.Format))
	}
}
