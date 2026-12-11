package app

import (
	"fmt"
	"runtime"
	"strings"
	"sync/atomic"

	"github.com/egoist/mygo"
	"github.com/egoist/mygo/ui"

	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/keymap"
	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/lyrics"
	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/m3"
)

type popupSizePreset uint8

const (
	popupSizeCompact popupSizePreset = iota
	popupSizeMedium
	popupSizeLarge
)

var popupSizePresets = [...]struct {
	preset        popupSizePreset
	label, badge  string
	width, height int
}{
	{popupSizeCompact, "Compact", "S", 336, 184},
	{popupSizeMedium, "Player & Lyrics", "M", 372, 468},
	{popupSizeLarge, "Expanded", "L", 456, 600},
}

const (
	popupMiniMinWidth      = 296
	popupMiniMinHeight     = 148
	popupMiniMaxWidth      = 760
	popupMiniMaxHeight     = 840
	popupCompactBreakpoint = 250
	popupLargeWidth        = 420
	popupLargeHeight       = 530
)

type popupMiniState struct {
	open         bool
	pinned       bool
	sizeMenu     bool
	minimizeMain bool
	cover        coverState
	lyricsFollow lyricsFollow
	lyricsScroll ui.ScrollState
}

type popupMiniWindow struct {
	win atomic.Pointer[mygo.Window]
}

func popupMiniActivePreset(w, h float32) popupSizePreset {
	switch {
	case h > 0 && h < popupCompactBreakpoint:
		return popupSizeCompact
	case w >= popupLargeWidth && h >= popupLargeHeight:
		return popupSizeLarge
	default:
		return popupSizeMedium
	}
}

func (a *app) togglePopupMini() {
	if a.popupMini.open {
		a.closePopupMini(true)
		return
	}
	a.openPopupMini()
}

func (a *app) openPopupMini() {
	a.popupMini.open = true
	a.popupMini.sizeMenu = false
	a.popupMini.lyricsFollow.reset(&a.popupMini.lyricsScroll)
	if a.current.VideoID != "" {
		if a.current.IsEpisode() {
			a.loadDetails()
		} else {
			a.loadLyrics()
		}
	}
	if a.desktop == nil {
		return
	}
	if a.fullScreen.open {
		a.closeFullScreen()
	}
	a.desktop.showPopupMini(
		func(c *ui.Context) { a.guard(c, a.popupMiniView) },
		a.popupMini.pinned,
		func() {
			if a.popupMini.open {
				a.popupMini.open = false
				a.popupMini.sizeMenu = false
				if a.popupMini.minimizeMain && a.desktop != nil && a.desktop.win != nil && !a.desktop.quitting {
					a.popupMini.minimizeMain = false
					a.desktop.bringToFront()
				}
			}
		},
	)
	if a.desktop.win != nil {
		a.popupMini.minimizeMain = true
		a.desktop.win.Minimize()
	}
}

func (a *app) closePopupMini(restoreMain bool) {
	a.popupMini.open = false
	a.popupMini.sizeMenu = false
	shouldRestore := restoreMain || a.popupMini.minimizeMain
	a.popupMini.minimizeMain = false
	if a.desktop == nil {
		return
	}
	a.desktop.closePopupMini()
	if shouldRestore && a.desktop.win != nil && !a.desktop.quitting {
		a.desktop.bringToFront()
	}
}

func (a *app) togglePopupMiniPin() {
	a.popupMini.pinned = !a.popupMini.pinned
	if a.desktop != nil {
		if w := a.desktop.popupMini.win.Load(); w != nil {
			w.SetAlwaysOnTop(a.popupMini.pinned)
		}
	}
}

func (a *app) setPopupMiniSize(preset popupSizePreset) {
	a.popupMini.sizeMenu = false
	for _, spec := range popupSizePresets {
		if spec.preset == preset {
			if a.desktop != nil {
				if w := a.desktop.popupMini.win.Load(); w != nil {
					w.SetSize(spec.width, spec.height)
				}
			}
			return
		}
	}
}

func (a *app) popupMiniView(c *ui.Context) {
	a.beginArtFrame()
	c.SetZoom(a.zoom())
	a.followArtwork()
	th := a.resolveTheme(c)
	m3.Provide(c, th)
	sc := th.Scheme
	w, h := c.Size()
	if w <= 0 {
		w = float32(popupSizePresets[popupSizeMedium].width)
	}
	if h <= 0 {
		h = float32(popupSizePresets[popupSizeMedium].height)
	}
	preset := popupMiniActivePreset(w, h)
	compact := preset == popupSizeCompact

	surface := sc.SurfaceContainer
	if c.Vibrancy() {
		surface = sc.SurfaceContainer.Alpha(0.92)
	}

	col := ui.Column(c.Key("popup-mini")).Fill().Padding(6, 10, 10, 10).Gap(6).Background(surface)
	if runtime.GOOS != "darwin" {
		c.Root().Background(ui.Transparent)
		col.Radius(m3.ExtraLarge)
	}
	a.reserveSpaceForPlayback(col)
	col.Children(func() {
		a.popupMiniHeader(c, w, h, preset)
		a.popupMiniPlayerCard(c, preset)
		if compact {
			if a.current.VideoID != "" {
				a.popupMiniCompactLyricsStrip(c)
			}
		} else {
			a.popupMiniLyricsPanel(c, preset != popupSizeLarge)
		}
	})
	a.lyricsSourceDialog(c)
	a.shortcuts(c)
}

func (a *app) popupMiniHeader(c *ui.Context, w, h float32, activePreset popupSizePreset) {
	sc := m3.Of(c).Scheme
	ui.Row(c.Key("pm-header")).FillWidth().Height(32).Padding(0, 2, 0, 4).Gap(2).
		AlignItems(ui.Center).Shrink(0).DragWindow().Children(func() {
		ui.Row(c.Key("pm-drag-area")).Grow(1).MinWidth(0).Height(32).Gap(8).
			AlignItems(ui.Center).DragWindow().Children(func() {
			ui.Box(c).Size(24, 4).Radius(m3.Full).Background(sc.OnSurfaceVariant.Alpha(0.36)).DragWindow()
			if w >= 330 {
				m3.EmphasizedText(c, m3.LabelMedium, "Mini player").SingleLine().TextColor(sc.OnSurfaceVariant)
			}
		})

		pinLabel := "Keep on top"
		if a.popupMini.pinned {
			pinLabel = "Unpin window"
		}
		if m3.IconButton(c, m3.IconButtonSpec{
			Icon:     m3.IconKeep,
			Label:    pinLabel,
			Key:      "pm-pin",
			Size:     m3.ExtraSmall32,
			Toggle:   true,
			Selected: a.popupMini.pinned,
		}).Clicked() {
			a.togglePopupMiniPin()
		}

		if w >= 330 {
			a.popupMiniSizePills(c, activePreset)
		} else if m3.IconButton(c, m3.IconButtonSpec{
			Icon:  m3.IconResize,
			Label: "Cycle size",
			Key:   "pm-cycle-size",
			Size:  m3.ExtraSmall32,
		}).Clicked() {
			next := popupSizePreset((int(activePreset) + 1) % len(popupSizePresets))
			a.setPopupMiniSize(next)
		}

		if m3.IconButton(c, m3.IconButtonSpec{
			Icon:  m3.IconOpenInNew,
			Label: "Open Harmonix",
			Key:   "pm-restore",
			Size:  m3.ExtraSmall32,
		}).Clicked() {
			a.closePopupMini(true)
		}
		if m3.IconButton(c, m3.IconButtonSpec{
			Icon:  m3.IconClose,
			Label: "Close mini player",
			Key:   "pm-close",
			Size:  m3.ExtraSmall32,
		}).Clicked() {
			a.closePopupMini(true)
		}
	})
}

func (a *app) popupMiniPlayerCard(c *ui.Context, preset popupSizePreset) {
	sc := m3.Of(c).Scheme
	compact := preset == popupSizeCompact
	large := preset == popupSizeLarge
	artSize := float32(44)
	if large {
		artSize = 60
	}
	padV, padH, gap := float32(8), float32(10), float32(6)
	if compact {
		padV, gap = 6, 4
	}
	card := ui.Column(c.Key("pm-player-card")).FillWidth().Padding(padV, padH).Gap(gap).
		Radius(m3.Large).Background(sc.SurfaceContainerLow).Border(1, sc.OutlineVariant.Alpha(0.22)).Shrink(0)
	card.Children(func() {
		ui.Row(c.Key("pm-track-row")).FillWidth().Gap(10).AlignItems(ui.Center).Shrink(0).Children(func() {
			a.playerArtwork(&a.popupMini.cover, c, a.current.Thumbnail, playerArt, artSize, 10, func() {
				if a.current.IsVideo() {
					m3.VideoBadge(c, artSize)
				}
			})
			if a.current.VideoID == "" {
				ui.Column(c).Grow(1).MinWidth(0).Gap(2).Children(func() {
					m3.EmphasizedText(c, m3.TitleSmall, "Nothing playing").TextColor(sc.OnSurface)
					m3.Text(c, m3.BodySmall, "Pick a song in Harmonix").TextColor(sc.OnSurfaceVariant)
				})
			} else {
				titleRole, subRole := m3.TitleSmall, m3.BodySmall
				if large {
					titleRole = m3.TitleMedium
				}
				a.trackLine(c, titleRole, subRole, false).Grow(1)
				a.likeButton(c)
			}
		})
		if a.current.VideoID == "" {
			return
		}
		ui.Row(c.Key("pm-scrubber")).FillWidth().Justify(ui.Center).AlignItems(ui.Center).Shrink(0).Children(func() {
			a.barScrubber(c)
		})
		ui.Row(c.Key("pm-controls")).FillWidth().Justify(ui.SpaceBetween).AlignItems(ui.Center).Shrink(0).Children(func() {
			a.compactVolumeControl(c)
			btnSize := float32(34)
			if large {
				btnSize = 40
			}
			a.transport(c, btnSize, 2)
			a.speedButton(c, "pm-speed")
		})
	})
}

func (a *app) popupMiniCompactLyricsStrip(c *ui.Context) {
	sc := m3.Of(c).Scheme
	l := &a.nowPlaying.lyrics
	btn := ui.ButtonBase(c.Key("pm-compact-lyric")).FillWidth().Radius(m3.Medium).Padding(6, 10).
		Cursor(ui.CursorPointer).Label("Expand live lyrics").Tooltip("Show full live lyrics")
	btn.Background(m3.StateFill(sc.SurfaceContainerLow, sc.OnSurface, btn.Hovered(), btn.Pressed(), btn.FocusVisible()))
	btn.Border(1, sc.OutlineVariant.Alpha(0.2))
	btn.Children(func() {
		ui.Row(c).FillWidth().Gap(8).AlignItems(ui.Center).Children(func() {
			ui.Icon(c, m3.IconLyrics).FontSize(16).TextColor(sc.Primary).Shrink(0)
			switch {
			case l.load.busy():
				m3.Text(c, m3.BodySmall, "Loading live lyrics…").SingleLine().Grow(1).MinWidth(0).TextColor(sc.OnSurfaceVariant)
			case len(l.synced) > 0 && !a.settings.StaticLyrics:
				at := a.playbackPosition()
				if a.player.Playing() {
					c.AnimationFrame()
				}
				now := lyrics.IndexAt(l.synced, at)
				switch {
				case now >= 0 && now < len(l.synced):
					line := l.synced[now]
					if len(line.Words) > 0 {
						ui.Column(c).Grow(1).MinWidth(0).Children(func() {
							m3.EmphasizedRichText(c, m3.BodyMedium, lyricWords(line, at, sc.OnSurface, sc.Primary.Alpha(0.45))...).
								FontWeight(700).SingleLine()
						})
					} else {
						text := line.Text
						if text == "" {
							text = "♪"
						}
						m3.EmphasizedText(c, m3.BodyMedium, text).SingleLine().Grow(1).MinWidth(0).
							FontWeight(700).TextColor(sc.OnSurface)
					}
				case len(l.synced) > 0:
					first := strings.TrimSpace(l.synced[0].Text)
					if first == "" {
						first = "♪"
					}
					m3.Text(c, m3.BodySmall, "♪ "+first).SingleLine().Grow(1).MinWidth(0).TextColor(sc.OnSurfaceVariant)
				}
			case l.text != "":
				firstLine := firstNonEmptyLine(l.text)
				m3.Text(c, m3.BodySmall, firstLine).SingleLine().Grow(1).MinWidth(0).TextColor(sc.OnSurface)
			case l.err != "":
				m3.Text(c, m3.BodySmall, l.err).SingleLine().Grow(1).MinWidth(0).TextColor(sc.OnSurfaceVariant)
			default:
				m3.Text(c, m3.BodySmall, "Tap to view live lyrics").SingleLine().Grow(1).MinWidth(0).TextColor(sc.OnSurfaceVariant)
			}
			ui.Icon(c, m3.IconExpandLess).FontSize(16).TextColor(sc.OnSurfaceVariant).Shrink(0)
		})
	})
	if btn.Clicked() {
		a.setPopupMiniSize(popupSizeMedium)
	}
}

func firstNonEmptyLine(s string) string {
	for _, line := range strings.Split(s, "\n") {
		if t := strings.TrimSpace(line); t != "" {
			return t
		}
	}
	return strings.TrimSpace(s)
}

func (a *app) popupMiniLyricsPanel(c *ui.Context, compact bool) {
	sc := m3.Of(c).Scheme
	card := ui.Column(c.Key("pm-lyrics-panel")).Grow(1).MinWidth(0).MinHeight(0).
		Radius(m3.Large).Background(sc.SurfaceContainerLow).Clip().
		Border(1, sc.OutlineVariant.Alpha(0.2)).Padding(8, 0, 0).Gap(4)
	card.Children(func() {
		if a.current.VideoID == "" {
			ui.Column(c).Grow(1).Center().Padding(16).Gap(8).Children(func() {
				ui.Icon(c, m3.IconLyrics).FontSize(32).TextColor(sc.Primary)
				m3.EmphasizedText(c, m3.TitleMedium, "No track playing").TextColor(sc.OnSurface)
				m3.Text(c, m3.BodySmall, "Start a song in Harmonix to see live synced lyrics here.").
					TextColor(sc.OnSurfaceVariant).TextAlign(ui.Center).MaxWidth(240)
				if m3.Button(c, m3.ButtonSpec{
					Label: "Open Harmonix",
					Icon:  m3.IconOpenInNew,
					Kind:  m3.Tonal,
					Size:  m3.Small40,
					Key:   "pm-empty-open",
				}).Clicked() {
					a.closePopupMini(true)
				}
			})
			return
		}
		ui.Row(c).Padding(0, 12, 0, 14).AlignItems(ui.Center).Children(func() {
			m3.EmphasizedText(c, m3.LabelLarge, "Live lyrics").TextColor(sc.Primary)
			ui.Box(c).Grow(1)
			m3.Text(c, m3.LabelSmall, keyHintLabel(a.keyMap(), keymap.MiniPlayer)).TextColor(sc.OnSurfaceVariant.Alpha(0.75))
		})
		if a.current.IsEpisode() {
			a.detailsView(c)
			return
		}
		a.lyricsViewFor(c, compact, &a.popupMini.lyricsFollow, &a.popupMini.lyricsScroll)
	})
}

func keyHintLabel(m keymap.Map, action keymap.Action) string {
	return m.Label(action, runtime.GOOS)
}

func (a *app) popupMiniSizePills(c *ui.Context, active popupSizePreset) {
	sc := m3.Of(c).Scheme
	ui.Row(c.Key("pm-size-pills")).Padding(2).Gap(2).Radius(m3.Full).
		Background(sc.SurfaceContainerHigh).AlignItems(ui.Center).Children(func() {
		for _, spec := range popupSizePresets {
			selected := spec.preset == active
			bg, fg := ui.Transparent, sc.OnSurfaceVariant
			if selected {
				bg, fg = sc.SecondaryContainer, sc.OnSecondaryContainer
			}
			b := ui.ButtonBase(c.Key("pm-size-" + spec.badge)).Height(22).Padding(0, 7).Radius(m3.Full).
				Center().Cursor(ui.CursorPointer).Label(spec.label + " size").Tooltip(fmt.Sprintf("%s (%d×%d)", spec.label, spec.width, spec.height))
			b.Background(m3.StateFill(bg, fg, b.Hovered(), b.Pressed(), b.FocusVisible()))
			b.Children(func() {
				txt := m3.Text(c, m3.LabelSmall, spec.badge).TextColor(fg)
				if selected {
					txt.FontWeight(700)
				}
			})
			if b.Clicked() {
				a.setPopupMiniSize(spec.preset)
			}
		}
	})
}

func (d *desktop) invalidatePopupMini() {
	if d == nil {
		return
	}
	if w := d.popupMini.win.Load(); w != nil {
		w.Invalidate()
	}
}

func (d *desktop) showPopupMini(view func(*ui.Context), pinned bool, onClosed func()) {
	if d == nil {
		return
	}
	if existing := d.popupMini.win.Load(); existing != nil {
		existing.Show()
		existing.Restore()
		existing.Focus()
		return
	}
	w := mygo.NewWindow(mygo.WindowOptions{
		Title:             "Harmonix Mini Player",
		Width:             popupSizePresets[popupSizeMedium].width,
		Height:            popupSizePresets[popupSizeMedium].height,
		MinWidth:          popupMiniMinWidth,
		MinHeight:         popupMiniMinHeight,
		MaxWidth:          popupMiniMaxWidth,
		MaxHeight:         popupMiniMaxHeight,
		TitleBarStyle:     mygo.TitleBarHidden,
		HideWindowButtons: true,
		AlwaysOnTop:       pinned,
		Vibrancy:          mygo.VibrancyPopover,
		CornerRadius:      int(m3.ExtraLarge),
		StateKey:          "harmonix-mini-popup",
		Content:           ui.View(view),
	})
	d.popupMini.win.Store(w)
	w.OnClosed(func() {
		d.popupMini.win.CompareAndSwap(w, nil)
		d.update(onClosed)
	})
}

func (d *desktop) closePopupMini() {
	if d == nil {
		return
	}
	if w := d.popupMini.win.Load(); w != nil {
		w.Close()
	}
}
