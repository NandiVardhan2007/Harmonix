package app

import (
	"context"
	"encoding/base64"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"net/url"
	"path/filepath"
	"strings"
	"sync"
	"testing"
	"time"

	"github.com/egoist/mygo/ui"

	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/cloudauth"
	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/cookies"
	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/secretfile"
	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/youtube"
)

func cloudTestServer(t *testing.T, initialDoc *cloudauth.Document) (*httptest.Server, func() cloudauth.Document) {
	t.Helper()
	var mu sync.Mutex
	var rev int64
	var stored cloudauth.Document
	hasDoc := false
	if initialDoc != nil {
		stored = *initialDoc
		rev = 100
		hasDoc = true
	} else {
		stored = cloudauth.EmptyDocument()
	}

	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		switch {
		case strings.HasPrefix(r.URL.Path, "/v1/accounts:signUp"):
			_, _ = w.Write([]byte(`{"idToken":"tok-signup","refreshToken":"ref-1","localId":"uid-desktop","email":"nandu.test@gmail.com","expiresIn":"3600"}`))
		case strings.HasPrefix(r.URL.Path, "/v1/accounts:signInWithPassword"):
			_, _ = w.Write([]byte(`{"idToken":"tok-login","refreshToken":"ref-1","localId":"uid-desktop","email":"nandu.test@gmail.com","expiresIn":"3600"}`))
		case strings.HasPrefix(r.URL.Path, "/v1/accounts:signInWithIdp"):
			_, _ = w.Write([]byte(`{"idToken":"tok-google","refreshToken":"ref-g","localId":"uid-desktop","email":"nandu.test@gmail.com","fullName":"Nandu","expiresIn":"3600"}`))
		case strings.HasPrefix(r.URL.Path, "/v1/accounts:update"):
			_, _ = w.Write([]byte(`{}`))
		case r.URL.Path == "/api/v1/auth/otp/send":
			_, _ = w.Write([]byte(`{"ok":true,"sent":true}`))
		case r.URL.Path == "/api/v1/auth/otp/verify":
			_, _ = w.Write([]byte(`{"ok":true,"verified":true}`))
		case r.URL.Path == "/api/v1/auth/password-reset/send":
			_, _ = w.Write([]byte(`{"ok":true,"sent":true}`))
		case r.URL.Path == "/api/v1/auth/password-reset/confirm":
			_, _ = w.Write([]byte(`{"ok":true,"updated":true}`))
		case r.URL.Path == "/api/v1/me/sessions/register":
			_, _ = w.Write([]byte(`{"ok":true}`))
		case r.URL.Path == "/api/v1/library/events":
			w.Header().Set("Content-Type", "text/event-stream")
			w.WriteHeader(http.StatusOK)
			if fl, ok := w.(http.Flusher); ok {
				fl.Flush()
			}
			<-r.Context().Done()
		case r.URL.Path == "/api/v1/library" && r.Method == http.MethodGet:
			mu.Lock()
			defer mu.Unlock()
			if !hasDoc {
				_, _ = w.Write([]byte(`{"updatedAt":0,"revision":0,"doc":null}`))
				return
			}
			_ = json.NewEncoder(w).Encode(map[string]any{
				"updatedAt": rev,
				"revision":  rev,
				"doc":       stored,
			})
		case r.URL.Path == "/api/v1/library" && r.Method == http.MethodPut:
			mu.Lock()
			defer mu.Unlock()
			var body struct {
				BaseRevision int64              `json:"baseRevision"`
				Doc          cloudauth.Document `json:"doc"`
			}
			_ = json.NewDecoder(r.Body).Decode(&body)
			stored = body.Doc
			hasDoc = true
			rev++
			_ = json.NewEncoder(w).Encode(map[string]any{
				"updatedAt": rev,
				"revision":  rev,
			})
		default:
			w.WriteHeader(http.StatusNotFound)
		}
	}))
	t.Cleanup(srv.Close)

	return srv, func() cloudauth.Document {
		mu.Lock()
		defer mu.Unlock()
		return stored
	}
}

func wireCloudTestApp(t *testing.T, srv *httptest.Server) *app {
	t.Helper()
	a := newTestApp(t)
	dir := t.TempDir()
	a.cloud.client = &cloudauth.Client{
		FirebaseAPIKey:  "test-key",
		GoogleClientID:  "test-client",
		BackendURL:      srv.URL,
		FirebaseBase:    srv.URL,
		SecureTokenBase: srv.URL,
		HTTP:            srv.Client(),
	}
	a.openCloudAuthStorage(secretfile.File{
		Path:     filepath.Join(dir, "cloud.json"),
		Keychain: secretfile.NoKeychain{},
		Name:     "test",
	}, filepath.Join(dir, "library.json"))
	t.Cleanup(a.stopCloudAuth)
	return a
}

func TestDesktopCloudSignUpOTPAndResetFlows(t *testing.T) {
	srv, _ := cloudTestServer(t, nil)
	a := wireCloudTestApp(t, srv)
	a.openCloudAuthDialog("signin")

	tt := ui.NewTester(a.view, 1100, 820)
	tt.Frame()
	if !tt.HasText("Welcome to Harmonix") || !tt.HasText("Continue with Google") {
		t.Fatalf("missing cloud auth dialog: %q", tt.Texts())
	}

	if err := tt.Click("Create account"); err != nil {
		t.Fatal(err)
	}
	tt.Frame()
	a.cloud.ui.email = "nandu.test@gmail.com"
	a.cloud.ui.password = "secret123"
	a.cloud.ui.confirm = "secret123"
	a.cloud.ui.agreedTerms = false
	tt.Frame()

	// Without user agreement, signup must stay in signup mode with error.
	a.submitCloudSignUp()
	tt.Frame()
	if a.cloud.ui.mode != "signup" || !strings.Contains(a.cloud.ui.err, "User Agreement") {
		t.Fatalf("expected user agreement validation, got mode=%q err=%q", a.cloud.ui.mode, a.cloud.ui.err)
	}

	a.cloud.ui.agreedTerms = true
	a.submitCloudSignUp()
	pollUntil(t, a, "signup_otp mode", func() bool { return a.cloud.ui.mode == "signup_otp" })
	tt.Frame()
	if !tt.HasText("We've sent a 6-digit code to nandu.test@gmail.com") {
		t.Fatalf("signup OTP subtitle should show full email: %q", tt.Texts())
	}

	a.cloud.ui.otp = "123456"
	a.submitCloudVerifyOTP()
	pollUntil(t, a, "cloud signed in", a.cloudSignedIn)

	// Test forgot password masking rule (****last4@domain).
	a.cloudSignOut()
	a.openCloudAuthDialog("reset_request")
	a.cloud.ui.email = "nandivardhan@gmail.com"
	a.submitCloudResetRequest()
	pollUntil(t, a, "reset_confirm mode", func() bool { return a.cloud.ui.mode == "reset_confirm" })
	tt.Frame()
	if !tt.HasText("We've sent a code to ****dhan@gmail.com") {
		t.Fatalf("reset confirm should show masked email: %q", tt.Texts())
	}
}

func TestDesktopGoogleSignInSyncsSameCloudLibraryAcrossDevices(t *testing.T) {
	initial := &cloudauth.Document{
		Version: 1,
		Likes: []cloudauth.Track{
			{ID: "song-mobile-1", Source: "youtube", Title: "Starboy", Artist: "The Weeknd", DurationSec: 230},
		},
		Playlists: []cloudauth.Playlist{
			{
				ID:   "pl-mobile-1",
				Name: "Late Night Drive",
				Tracks: []cloudauth.Track{
					{ID: "song-mobile-2", Source: "youtube", Title: "Blinding Lights", Artist: "The Weeknd", DurationSec: 200},
				},
			},
		},
	}
	srv, snapshot := cloudTestServer(t, initial)
	a := wireCloudTestApp(t, srv)
	a.cloud.googleOAuth = func(_ context.Context, opts cookies.OAuthOptions) (string, error) {
		parsed, _ := url.Parse(opts.URL)
		nonce := parsed.Query().Get("nonce")
		hdr := base64.RawURLEncoding.EncodeToString([]byte(`{"alg":"none","typ":"JWT"}`))
		payload := base64.RawURLEncoding.EncodeToString([]byte(`{"sub":"uid-desktop","nonce":"` + nonce + `"}`))
		return cloudauth.FirebaseAuthHandlerURI + "#id_token=" + hdr + "." + payload + ".sig", nil
	}
	a.openCloudAuthDialog("signin")

	tt := ui.NewTester(a.view, 1100, 820)
	tt.Frame()
	if err := tt.Click("Continue with Google"); err != nil {
		t.Fatal(err)
	}
	pollUntil(t, a, "google signed in and pulled", func() bool {
		return a.cloudSignedIn() && a.cloud.hasInitialPull && len(a.cloud.likes) == 1 && len(a.cloud.playlists) == 1
	})

	a.router.Push("/library")
	tt.Frame()
	if !tt.HasText("Liked songs") || !tt.HasText("Late Night Drive") {
		t.Fatalf("library missing synced cloud items: %q", tt.Texts())
	}

	// Liking a track on desktop pushes immediately to backend for mobile/other PCs.
	a.toggleLike(youtube.MusicItem{VideoID: "song-desktop-9", Title: "After Hours", Artist: "The Weeknd", Duration: "6:01"})
	deadline := time.Now().Add(4 * time.Second)
	for time.Now().Before(deadline) {
		tt.Frame()
		doc := snapshot()
		if len(doc.Likes) == 2 {
			return
		}
		time.Sleep(15 * time.Millisecond)
	}
	t.Fatalf("expected desktop like to push to cloud library, got %+v", snapshot().Likes)
}

func TestClickingCloudLikedSongsOpensLikedPlaylistWithoutPlayingOtherSongs(t *testing.T) {
	initial := &cloudauth.Document{
		Version: 1,
		Likes: []cloudauth.Track{
			{ID: "song-liked-1", Source: "youtube", Title: "Starboy", Artist: "The Weeknd", DurationSec: 230},
			{ID: "song-liked-2", Source: "youtube", Title: "Die For You", Artist: "The Weeknd", DurationSec: 260},
		},
	}
	srv, _ := cloudTestServer(t, initial)
	a := wireCloudTestApp(t, srv)
	a.cloud.googleOAuth = func(_ context.Context, opts cookies.OAuthOptions) (string, error) {
		parsed, _ := url.Parse(opts.URL)
		nonce := parsed.Query().Get("nonce")
		hdr := base64.RawURLEncoding.EncodeToString([]byte(`{"alg":"none","typ":"JWT"}`))
		payload := base64.RawURLEncoding.EncodeToString([]byte(`{"sub":"uid-desktop","nonce":"` + nonce + `"}`))
		return cloudauth.FirebaseAuthHandlerURI + "#id_token=" + hdr + "." + payload + ".sig", nil
	}
	a.openCloudAuthDialog("signin")

	tt := ui.NewTester(a.view, 1100, 820)
	tt.Frame()
	if err := tt.Click("Continue with Google"); err != nil {
		t.Fatal(err)
	}
	pollUntil(t, a, "google signed in", func() bool {
		return a.cloudSignedIn() && a.cloud.hasInitialPull && len(a.cloud.likes) == 2
	})

	a.router.Push("/library")
	tt.Frame()
	if err := tt.Click("Liked songs"); err != nil {
		t.Fatal(err)
	}
	tt.Frame()

	r, id := a.route()
	if r.id != routePlaylist || id != cloudLikedListID {
		t.Fatalf("expected route %v (%q), got %v (%q)", routePlaylist, cloudLikedListID, r.id, id)
	}
	if a.current.VideoID != "" {
		t.Fatalf("clicking Liked songs card should open it, not auto-play track %q (%q)", a.current.Title, a.current.VideoID)
	}
	if !tt.HasText("Starboy") || !tt.HasText("Die For You") {
		t.Fatalf("liked songs page missing expected tracks: %q", tt.Texts())
	}

	var resolved []youtube.MusicItem
	var resolveErr error
	a.withCollectionTracksResult(youtube.MusicItem{
		ID:         cloudLikedListID,
		PlaylistID: cloudLikedListID,
		Title:      "Liked songs",
		Kind:       youtube.KindPlaylist,
	}, "liked-play", false, func(songs []youtube.MusicItem, _ string, err error) {
		resolved = songs
		resolveErr = err
	})
	if resolveErr != nil || len(resolved) != 2 || resolved[0].VideoID != "song-liked-1" {
		t.Fatalf("withCollectionTracksResult(cloud:liked) = %+v, err=%v", resolved, resolveErr)
	}
}
