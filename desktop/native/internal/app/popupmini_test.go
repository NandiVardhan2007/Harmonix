package app

import (
	"context"
	"testing"
	"time"

	"github.com/egoist/mygo/ui"

	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/keymap"
	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/lyrics"
	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/playstate"
)

func TestPopupMiniActivePresetFollowsWindowSize(t *testing.T) {
	if got := popupMiniActivePreset(336, 184); got != popupSizeCompact {
		t.Fatalf("compact size classified as %v", got)
	}
	if got := popupMiniActivePreset(372, 468); got != popupSizeMedium {
		t.Fatalf("medium size classified as %v", got)
	}
	if got := popupMiniActivePreset(456, 600); got != popupSizeLarge {
		t.Fatalf("large size classified as %v", got)
	}
}

func TestPopupMiniShowsPlayerAndLiveLyricsAcrossSizes(t *testing.T) {
	a := newTestApp(t)
	a.lyricsSource = func(context.Context, lyrics.Query) (lyrics.Result, error) {
		return lyrics.Result{
			Plain: "first live line\nsecond live line",
			Synced: []lyrics.Line{
				{At: 0, Text: "first live line"},
				{At: 30 * time.Second, Text: "second live line"},
			},
		}, nil
	}
	a.queue.restore(playstate.State{Items: tracks("a", "b"), Index: 0, RecStart: -1})
	a.current = a.queue.current()
	a.openPopupMini()
	if !a.popupMini.open {
		t.Fatal("openPopupMini did not open popup mini state")
	}

	// Medium size (Player + full live lyrics)
	med := ui.NewTester(a.popupMiniView, popupSizePresets[popupSizeMedium].width, popupSizePresets[popupSizeMedium].height)
	med.Frame()
	if !med.HasText("Track a") || !med.HasText("Live lyrics") || !med.HasText("first live line") {
		t.Fatalf("medium popup missing player or live lyrics: %q", med.Texts())
	}

	// Pin toggle works cleanly
	if !a.popupMini.pinned {
		t.Fatal("popup mini should start pinned on top")
	}
	if err := med.Click("Unpin window"); err != nil {
		t.Fatal(err)
	}
	if a.popupMini.pinned {
		t.Fatal("Unpin window did not unpin")
	}

	// Playback controls inside popup work
	if err := med.Click("Next"); err != nil {
		t.Fatal(err)
	}
	med.Frame()
	if a.current.VideoID != "b" || !med.HasText("Track b") {
		t.Fatalf("Next in popup did not advance track: current=%q, texts=%q", a.current.VideoID, med.Texts())
	}

	// Compact size still shows player and active live lyric strip
	small := ui.NewTester(a.popupMiniView, popupSizePresets[popupSizeCompact].width, popupSizePresets[popupSizeCompact].height)
	small.Frame()
	if !small.HasText("Track b") || !small.HasText("first live line") {
		t.Fatalf("compact popup missing track or active live lyric line: %q", small.Texts())
	}

	// Large size renders cleanly
	large := ui.NewTester(a.popupMiniView, popupSizePresets[popupSizeLarge].width, popupSizePresets[popupSizeLarge].height)
	large.Frame()
	if !large.HasText("Track b") || !large.HasText("first live line") {
		t.Fatalf("large popup missing track or live lyrics: %q", large.Texts())
	}
}

func TestPlayerBarButtonAndShortcutTogglePopupMiniMode(t *testing.T) {
	a := newTestApp(t)
	a.queue.restore(playstate.State{Items: tracks("a"), Index: 0, RecStart: -1})
	a.current = a.queue.current()

	tt := ui.NewTester(a.view, 1000, 700)
	tt.Frame()
	if err := tt.Click("Mini player"); err != nil {
		t.Fatal(err)
	}
	if !a.popupMini.open {
		t.Fatal("clicking Mini player in player bar did not open popup mini")
	}

	a.perform(keymap.MiniPlayer)
	if a.popupMini.open {
		t.Fatal("MiniPlayer shortcut did not toggle popup mini closed")
	}
}
