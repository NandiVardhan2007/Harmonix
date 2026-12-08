package app

import (
	"log"
	"time"

	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/systemmedia"
	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/youtube"
)

func (a *app) systemMediaControls() systemmedia.Controls {
	on := func(fn func()) func() { return func() { a.update(fn) } }
	return systemmedia.Controls{
		Play:     on(a.resume),
		Pause:    on(a.pause),
		Toggle:   on(a.togglePlay),
		Stop:     on(a.stopAtQueueEnd),
		Next:     on(a.advance),
		Previous: on(a.previous),
		Seek: func(position time.Duration) {
			a.update(func() { a.seek(position) })
		},
		SetVolume: func(volume float64) {
			a.update(func() {
				a.setVolume(volume * 100)
				a.saveSettings()
			})
		},
		SetShuffle: func(shuffle bool) {
			a.update(func() { a.setShuffle(shuffle) })
		},
		SetLoop: func(loop systemmedia.Loop) {
			a.update(func() {
				a.repeat = repeatFromLoop(loop)
				a.syncSystemMedia()
			})
		},
	}
}

var repeatLoops = [...]systemmedia.Loop{
	repeatOff:   systemmedia.LoopNone,
	repeatQueue: systemmedia.LoopPlaylist,
	repeatTrack: systemmedia.LoopTrack,
}

func repeatFromLoop(loop systemmedia.Loop) repeatMode {
	for mode, l := range repeatLoops {
		if l == loop {
			return repeatMode(mode)
		}
	}
	return repeatOff
}

func (a *app) syncSystemMedia() {
	a.syncDesktop()
	if a.media == nil {
		return
	}
	status := systemmedia.Stopped
	switch {
	case a.player.Playing():
		status = systemmedia.Playing
	case a.player.Paused():
		status = systemmedia.Paused
	}
	position := time.Duration(0)
	if a.player.Active() {
		position = a.player.Position()
	}
	hasTrack := a.current.VideoID != ""
	canNext := false
	if hasTrack {
		_, canNext = a.queue.nextEligible(a.settings.AutoPlay, a.repeat, a.settings.AutoSkipDisliked)
		if !canNext && a.settings.AutoPlay {
			canNext = a.upNext.load.busy() || !a.upNext.fetched || a.upNext.token != ""
		}
	}
	if err := a.media.Update(systemmedia.State{
		VideoID:     a.current.VideoID,
		Title:       a.current.Title,
		Artist:      shownArtist(a.current),
		Album:       a.current.Album,
		ArtworkURL:  a.current.Thumbnail,
		Duration:    a.total,
		Position:    position,
		SeekVersion: a.seekVersion,
		Status:      status,
		Loop:        repeatLoops[a.repeat],
		Volume:      a.volume / 100,
		CanPlay:     hasTrack,
		CanPause:    a.player.Playing(),
		CanNext:     canNext,
		CanPrevious: hasTrack,
		CanSeek:     a.total > 0 && a.player.Active(),
		Shuffle:     a.shuffle,
	}); err != nil {
		log.Printf("system media controls unavailable: %v", err)
		if closeErr := a.media.Close(); closeErr != nil {
			log.Printf("close system media controls: %v", closeErr)
		}
		a.media = nil
	}
}

func shownArtist(item youtube.MusicItem) string {
	if item.Artists != "" {
		return item.Artists
	}
	if item.Artist != "" {
		return item.Artist
	}
	if item.Kind == youtube.KindEpisode {
		return ""
	}
	return item.Subtitle
}
