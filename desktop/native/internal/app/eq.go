package app

import (
	"context"
	"time"

	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/player"
	"github.com/egoist/mygo/ui"
)

var eqLabels = [player.EQBandCount]string{"31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k"}

// eqBoostRangeDB is the reach of each band slider, ±12 dB as in the Android app.
const eqBoostRangeDB = 12.0

// eqSimpleRangeDB is the reach of the Bass, Mid and Treble sliders in simple mode.
const eqSimpleRangeDB = 10.0

const (
	eqModeSimple = iota
	eqModeAdvanced
)

type eqPreset struct {
	name  string
	bands []float64
}

// eqPresetGroups are the Android app's presets (AxionEqScreen), converted from
// its 1/50 dB slider units to dB.
var eqPresetGroups = []struct {
	title   string
	presets []eqPreset
}{
	{"Harmonix Signature", []eqPreset{
		{"Flat", []float64{0, 0, 0, 0, 0, 0, 0, 0, 0, 0}},
		{"Signature", []float64{3, 2, 1, 0, -0.4, 0, 1.6, 3, 4, 3}},
		{"Acoustic", []float64{3, 3, 1, 1.5, 2, 1.5, 2.5, 3.5, 3, 1.5}},
		{"Bass Boost", []float64{10, 8, 5, 2, 0, -1, 0, 2, 4, 6}},
		{"Pure Clarity", []float64{-2, -1, 0, 1, 3, 5, 6, 5, 3, 2}},
		{"Soft Bass", []float64{4, 3.6, 2.8, 1.6, 0.6, 0.4, 1.2, 1.8, 2.2, 2.6}},
		{"Electronic", []float64{7, 5.6, 2.4, -1, -3, 1, 3.6, 6, 8, 10}},
		{"Rock", []float64{6, 4.4, 3, 1, -2, 2.4, 4, 5, 6.4, 7.6}},
		{"Pop", []float64{-3, 0, 2, 3.6, 5, 4.4, 3, 1.6, -1, -2.4}},
		{"Jazz", []float64{3, 2, 1.2, 2.8, 4, 3.6, 2.4, 3.6, 4.4, 4}},
		{"Voice", []float64{-5, -3, 0, 4, 8, 7.6, 4, 2.4, 0, -2.4}},
	}},
	{"Dolby Atmos", []eqPreset{
		{"Dolby Open", []float64{3, 3.6, 4.4, 3.6, 3.2, 4.2, 5, 5.6, 3.6, 1.6}},
		{"Dolby Rich", []float64{2, 3.2, 4, 4.4, 5.6, 5.2, 4.8, 4, 3, 1}},
		{"Dolby Focused", []float64{-6, -1, 2.6, 3.6, 4.4, 2.4, 2.8, 2, -1, -6}},
	}},
	{"Dirac Audio", []eqPreset{
		{"Dirac Music", []float64{4, 2.8, 1.6, 0, 0.6, 1.6, 2.8, 4, 5.6, 7}},
		{"Dirac Movie", []float64{6, 5, 3, 0, 1.4, 2.4, 3.6, 5, 6.4, 8}},
		{"Dirac Game", []float64{3, 5, 4, 0, 1.6, 3, 6, 9, 8, 5.6}},
	}},
}

// eqPresets lists every preset across the groups.
var eqPresets = func() []eqPreset {
	var all []eqPreset
	for _, group := range eqPresetGroups {
		all = append(all, group.presets...)
	}
	return all
}()

// eqSimpleLevels reads Bass, Mid and Treble back from the ten bands, the same
// way the Android app's simple mode does.
func eqSimpleLevels(bands []float64) (bass, mid, treble float64) {
	if len(bands) != player.EQBandCount {
		return 0, 0, 0
	}
	return bands[1], (bands[4] + bands[5]) / 2, bands[8]
}

// eqSimpleBands spreads Bass, Mid and Treble across the ten bands with the
// Android app's weights, so both apps shape the sound the same way.
func eqSimpleBands(bass, mid, treble float64) []float64 {
	limit := func(v float64) float64 { return min(max(v, -eqBoostRangeDB), eqBoostRangeDB) }
	bass, mid, treble = limit(bass), limit(mid), limit(treble)
	return []float64{
		bass * 1.1,
		bass,
		bass*0.7 + mid*0.3,
		bass*0.2 + mid*0.8,
		mid,
		mid,
		mid*0.8 + treble*0.2,
		mid*0.3 + treble*0.7,
		treble,
		treble * 1.15,
	}
}

func (a *app) eqBands() []float64 {
	if !a.settings.EQOn || len(a.settings.EQBands) != player.EQBandCount {
		return nil
	}
	return a.settings.EQBands
}

func (a *app) applyEQ() {
	a.eqDebounce.stop()
	a.player.SetEQ(a.eqBands())
	a.saveSettings()
}

func (a *app) scheduleEQ() {
	startTask(a, &a.eqDebounce, noTimeout,
		func(ctx context.Context) (struct{}, error) {
			if err := a.sleep(ctx, 250*time.Millisecond); err != nil {
				return struct{}{}, err
			}
			return struct{}{}, nil
		},
		func(_ struct{}, err error) {
			if err != nil {
				return
			}
			a.saveSettings()
		})
}

func (a *app) loadEQ() {
	a.normalizeEQBands()
	copy(a.eqApplied[:], a.settings.EQBands)
	a.player.SetEQ(a.eqBands())
}

func (a *app) normalizeEQBands() {
	if len(a.settings.EQBands) == player.EQBandCount {
		return
	}
	bands := make([]float64, player.EQBandCount)
	copy(bands, a.settings.EQBands)
	a.settings.EQBands = bands
	copy(a.eqApplied[:], bands)
}

// eqCurvePoints maps ten dB values into visual plot coordinates within rect.
func eqCurvePoints(bands []float64, rect ui.Rect, padX, padY float32) []ui.Point {
	count := player.EQBandCount
	usableW := max(rect.W-2*padX, 1)
	usableH := max(rect.H-2*padY, 1)
	pts := make([]ui.Point, count)
	for i := range count {
		db := 0.0
		if i < len(bands) {
			db = min(max(bands[i], -eqBoostRangeDB), eqBoostRangeDB)
		}
		x := rect.X + padX + usableW*float32(i)/float32(count-1)
		normY := float32((eqBoostRangeDB - db) / (2 * eqBoostRangeDB))
		y := rect.Y + padY + usableH*normY
		pts[i] = ui.Point{X: x, Y: y}
	}
	return pts
}

// eqSplinePaths converts ten EQ band coordinates into a smooth Catmull-Rom
// stroke path and an enclosed fill path down to baselineY.
func eqSplinePaths(pts []ui.Point, topY, bottomY, baselineY float32) (stroke, fill ui.Path) {
	if len(pts) < 2 {
		return stroke, fill
	}
	clampY := func(y float32) float32 { return min(max(y, topY), bottomY) }
	stroke.MoveTo(pts[0].X, pts[0].Y)
	fill.MoveTo(pts[0].X, baselineY)
	fill.LineTo(pts[0].X, pts[0].Y)
	for i := 0; i < len(pts)-1; i++ {
		p0 := pts[max(i-1, 0)]
		p1 := pts[i]
		p2 := pts[i+1]
		p3 := pts[min(i+2, len(pts)-1)]
		c1x := p1.X + (p2.X-p0.X)/6
		c1y := clampY(p1.Y + (p2.Y-p0.Y)/6)
		c2x := p2.X - (p3.X-p1.X)/6
		c2y := clampY(p2.Y - (p3.Y-p1.Y)/6)
		stroke.CubeTo(c1x, c1y, c2x, c2y, p2.X, p2.Y)
		fill.CubeTo(c1x, c1y, c2x, c2y, p2.X, p2.Y)
	}
	last := pts[len(pts)-1]
	fill.LineTo(last.X, baselineY)
	fill.Close()
	return stroke, fill
}
