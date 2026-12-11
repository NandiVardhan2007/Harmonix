package app

import (
	"context"
	"math"
	"testing"
	"time"

	"github.com/egoist/mygo/ui"

	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/cloudauth"
	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/lyrics"
	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/playstate"
)

func TestInterludeDetection(t *testing.T) {
	lines := []lyrics.Line{
		{At: 6 * time.Second, Text: "Opening verse"},
		{At: 10 * time.Second, Text: ""},
		{At: 16 * time.Second, Text: "Chorus"},
		{At: 30 * time.Second, Text: "Outro"},
	}

	if after, st := interludeAt(lines, 3*time.Second); !st.active || after != -1 || math.Abs(float64(st.progress-0.5)) > 0.02 {
		t.Fatalf("intro interlude got (after=%d, st=%+v), want active progress ~0.5", after, st)
	}
	if _, st := interludeAt(lines, 7*time.Second); st.active {
		t.Fatalf("did not expect interlude while opening verse is active: %+v", st)
	}
	if after, st := interludeAt(lines, 13*time.Second); !st.active || after != 1 || math.Abs(float64(st.progress-0.5)) > 0.02 {
		t.Fatalf("empty-line interlude got (after=%d, st=%+v), want after=1 progress ~0.5", after, st)
	}
	if after, st := interludeAt(lines, 25*time.Second); !st.active || after != 2 {
		t.Fatalf("mid-track gap interlude got (after=%d, st=%+v), want after=2 active", after, st)
	}
}

func TestEQCurveSplineCalculation(t *testing.T) {
	bands := []float64{12, 6, 0, -6, -12, 0, 18, -18, 3, 0}
	rect := ui.Rect{X: 0, Y: 0, W: 220, H: 120}
	pts := eqCurvePoints(bands, rect, 10, 10)
	if len(pts) != 10 {
		t.Fatalf("got %d points, want 10", len(pts))
	}
	if pts[0].X != 10 || pts[9].X != 210 {
		t.Fatalf("endpoints X = (%v, %v), want (10, 210)", pts[0].X, pts[9].X)
	}
	if pts[0].Y != 10 || pts[4].Y != 110 || math.Abs(float64(pts[2].Y-60)) > 0.1 {
		t.Fatalf("gain mapping unexpected: +12=%v, 0=%v, -12=%v", pts[0].Y, pts[2].Y, pts[4].Y)
	}
	if pts[6].Y != 10 || pts[7].Y != 110 {
		t.Fatalf("extreme dB values should clamp: got %v and %v", pts[6].Y, pts[7].Y)
	}
	stroke, fill := eqSplinePaths(pts, 10, 110, 110)
	_ = stroke
	_ = fill
}

func TestFullScreenSplitPaneAndNarrowToggle(t *testing.T) {
	a := newTestApp(t)
	a.lyricsSource = func(context.Context, lyrics.Query) (lyrics.Result, error) {
		return lyrics.Result{
			Plain: "First vocal line",
			Synced: []lyrics.Line{
				{At: 6 * time.Second, Text: "First vocal line"},
				{At: 12 * time.Second, Text: "Second vocal line"},
			},
		}, nil
	}
	a.queue.restore(playstate.State{Items: tracks("a", "b"), Index: 0, RecStart: -1})
	a.current = a.queue.current()
	a.openFullScreen()

	// Wide desktop shows art + controls AND synced lyrics simultaneously.
	tt := ui.NewTester(a.view, 1120, 720)
	tt.Advance(200 * time.Millisecond)
	if !tt.HasText("First vocal line") || !tt.HasText(a.current.Title) {
		t.Fatalf("split-pane fullscreen missing art title or lyrics: %q", tt.Texts())
	}
	if tt.HasText("Instrumental interlude") == false {
		t.Fatalf("expected intro Instrumental interlude indicator at t=0: %q", tt.Texts())
	}
	if tt.HasText("Music art") {
		t.Fatal("wide split-pane fullscreen should not render narrow Music art toggle")
	}

	// Narrow window falls back to Music art / Lyrics toggle.
	tt.SetSize(640, 700)
	tt.Advance(100 * time.Millisecond)
	if !tt.HasText("Music art") || !tt.HasText("Lyrics") {
		t.Fatalf("narrow fullscreen missing mode switcher: %q", tt.Texts())
	}
	if err := tt.Click("Lyrics"); err != nil {
		t.Fatal(err)
	}
	tt.Frame()
	if !tt.HasText("First vocal line") {
		t.Fatalf("narrow fullscreen Lyrics tab did not display lyrics: %q", tt.Texts())
	}
}

func TestSettingsHorizontalTabsAndEQCurve(t *testing.T) {
	a := newTestApp(t)
	a.router.Push("/settings")
	tt := ui.NewTester(a.view, 1100, 740)
	tt.Frame()

	if !tt.HasText("Account") || !tt.HasText("Playback & Sound") {
		t.Fatalf("missing horizontal settings tabs: %q", tt.Texts())
	}
	if err := tt.Click("Playback & Sound"); err != nil {
		t.Fatal(err)
	}
	tt.Frame()
	if !tt.HasText("Frequency response") || !tt.HasText("+12 dB to -12 dB") {
		t.Fatalf("EQ frequency curve visualizer missing on Playback & Sound tab: %q", tt.Texts())
	}
}

func TestExpandedRailPlaylistsAndSlideOverQueueDrawer(t *testing.T) {
	a := newTestApp(t)
	a.settings.RailExpanded = true
	a.cloud.session = &cloudauth.Session{
		AccessToken: "tok",
		User:        cloudauth.User{UID: "u1", DisplayName: "Nandi", Email: "nandi@example.com"},
	}
	a.cloud.playlists = []cloudauth.Playlist{
		{
			ID:   "night-drive",
			Name: "Night Drive",
			Tracks: []cloudauth.Track{
				{ID: "nd-1", Source: "ytm", Title: "Midnight Signal", Artist: "Aurora", DurationSec: 215},
			},
		},
	}
	a.queue.restore(playstate.State{Items: tracks("a", "b"), Index: 0, RecStart: -1})
	a.current = a.queue.current()
	a.router.Push("/home")

	tt := ui.NewTester(a.view, 1200, 760)
	tt.Advance(300 * time.Millisecond)

	if !tt.HasText("PLAYLISTS") || !tt.HasText("Night Drive") {
		t.Fatalf("expanded rail missing playlist shortcuts: %q", tt.Texts())
	}
	if !tt.HasText("Nandi") || !tt.HasText("Harmonix Cloud") {
		t.Fatalf("expanded rail missing docked profile footer: %q", tt.Texts())
	}

	if err := tt.Click("Open playlist: Night Drive"); err != nil {
		t.Fatal(err)
	}
	tt.Advance(200 * time.Millisecond)
	if a.router.Path() != "/playlist/cloud:night-drive" {
		t.Fatalf("sidebar playlist click routed to %q", a.router.Path())
	}
	if !tt.HasText("#") || !tt.HasText("Track") || !tt.HasText("Album") || !tt.HasText("Time") || !tt.HasText("Midnight Signal") {
		t.Fatalf("wide playlist missing table column headers or track: %q", tt.Texts())
	}

	if err := tt.Click("Up next"); err != nil {
		t.Fatal(err)
	}
	tt.Advance(400 * time.Millisecond)
	if !a.nowPlaying.open || !a.nowPlaying.queueOnly {
		t.Fatalf("Up next did not open queue drawer state: open=%v queueOnly=%v", a.nowPlaying.open, a.nowPlaying.queueOnly)
	}
	if !tt.HasText("Full player") || !tt.HasText("Close queue") {
		t.Fatalf("queue drawer controls missing: %q", tt.Texts())
	}

	if err := tt.Click("Close queue"); err != nil {
		t.Fatal(err)
	}
	tt.Advance(400 * time.Millisecond)
	if a.nowPlaying.open {
		t.Fatal("Close queue did not dismiss the queue drawer")
	}
}
