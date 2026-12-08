package app

import (
	"context"
	"crypto/rand"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"log"
	"os"
	"path/filepath"
	"runtime"
	"slices"
	"strconv"
	"strings"
	"time"

	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/cloudauth"
	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/cookies"
	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/fsutil"
	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/secretfile"
	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/youtube"
)

const (
	cloudRequestTimeout = 30 * time.Second
	cloudOAuthTimeout   = cookies.SignInTimeout + 30*time.Second
	cloudLikedListID    = "cloud:liked"
	cloudPlaylistPrefix = "cloud:"
)

type cloudState struct {
	client *cloudauth.Client
	store  *secretfile.File
	cache  string

	session   *cloudauth.Session
	sessionID string
	authGen   uint64

	likes             []cloudauth.Track
	likeSet           map[string]bool
	playlists         []cloudauth.Playlist
	history           []cloudauth.Track
	preferences       json.RawMessage
	tombstones        json.RawMessage
	revision          int64
	hasInitialPull    bool
	pushQueued        bool
	syncedLikeIDs     map[string]bool
	syncedPlaylistIDs map[string]bool

	lastSyncAt time.Time
	syncErr    string

	restoreTask task
	syncTask    task
	authTask    task
	sseCancel   context.CancelFunc

	googleOAuth func(ctx context.Context, opts cookies.OAuthOptions) (string, error)
	ui          cloudAuthUI
}

func newCloudState() cloudState {
	return cloudState{
		client:            cloudauth.NewClient(),
		likeSet:           make(map[string]bool),
		syncedLikeIDs:     make(map[string]bool),
		syncedPlaylistIDs: make(map[string]bool),
		preferences:       json.RawMessage(`{}`),
		tombstones:        json.RawMessage(`[]`),
		googleOAuth:       cookies.SignInOAuth,
	}
}

func (a *app) cloudSignedIn() bool {
	return a.cloud.session != nil && a.cloud.session.User.UID != ""
}

func (a *app) cloudAutoSyncEnabled() bool {
	return a.settings.CloudAutoSync == nil || *a.settings.CloudAutoSync
}

func (a *app) openCloudAuthStorage(store secretfile.File, cachePath string) {
	a.cloud.store = &store
	a.cloud.cache = cachePath
	a.loadCloudCache()
}

func (a *app) startCloudAuth() {
	if a.cloud.store == nil {
		return
	}
	store, client := a.cloud.store, a.cloud.client
	type loaded struct {
		sess  *cloudauth.Session
		err   error
		isNew bool
	}
	startTask(a, &a.cloud.restoreTask, cloudRequestTimeout, func(ctx context.Context) (loaded, error) {
		raw, err := store.Load(ctx)
		if errors.Is(err, secretfile.ErrNotSaved) {
			return loaded{isNew: true}, nil
		}
		if err != nil {
			return loaded{err: err}, nil
		}
		var sess cloudauth.Session
		if jerr := json.Unmarshal([]byte(raw), &sess); jerr != nil || sess.User.UID == "" {
			return loaded{isNew: true}, nil
		}
		if sess.ExpiresAtUnix <= time.Now().Unix()+300 && sess.RefreshToken != "" {
			if refreshed, rerr := client.Refresh(ctx, sess); rerr == nil {
				sess = refreshed
				if b, merr := json.Marshal(sess); merr == nil {
					_ = store.Save(ctx, string(b))
				}
			}
		}
		return loaded{sess: &sess}, nil
	}, func(res loaded, _ error) {
		if res.sess != nil {
			a.useCloudSession(*res.sess, false)
			return
		}
		if res.isNew {
			a.openCloudAuthDialog("signin")
		}
	})
}

func (a *app) stopCloudAuth() {
	a.cloud.restoreTask.stop()
	a.cloud.syncTask.stop()
	a.cloud.authTask.stop()
	if a.cloud.sseCancel != nil {
		a.cloud.sseCancel()
		a.cloud.sseCancel = nil
	}
}

func (a *app) useCloudSession(sess cloudauth.Session, pushLocalFirst bool) {
	prevUID := ""
	if a.cloud.session != nil {
		prevUID = a.cloud.session.User.UID
	}
	if prevUID != "" && prevUID != sess.User.UID {
		a.resetCloudLibraryState()
	}
	a.cloud.authGen++
	gen := a.cloud.authGen
	copySess := sess
	a.cloud.session = &copySess
	a.cloud.ui.reset()
	if a.cloud.sessionID == "" {
		a.cloud.sessionID = newDesktopSessionID()
	}
	if a.cloud.store != nil {
		b, _ := json.Marshal(sess)
		store := a.cloud.store
		a.run(func() {
			ctx, cancel := context.WithTimeout(context.Background(), credentialTimeout)
			defer cancel()
			if err := store.Save(ctx, string(b)); err != nil {
				log.Printf("cloud auth save: %v", err)
			}
		})
	}
	client, sid := a.cloud.client, a.cloud.sessionID
	name, _ := os.Hostname()
	if name == "" {
		name = "Harmonix Desktop"
	}
	a.run(func() {
		ctx, cancel := context.WithTimeout(context.Background(), 15*time.Second)
		defer cancel()
		_ = client.RegisterSession(ctx, sess.AccessToken, sid, name, runtime.GOOS)
		_ = gen
	})
	a.syncCloudLikesToUI()
	a.refreshCloudVisiblePages()
	a.startCloudSSE()
	if pushLocalFirst {
		a.cloud.hasInitialPull = false
	}
	if a.cloudAutoSyncEnabled() {
		a.syncCloudLibrary(false)
	}
}

func (a *app) cloudSignOut() {
	a.cloud.authGen++
	if a.cloud.sseCancel != nil {
		a.cloud.sseCancel()
		a.cloud.sseCancel = nil
	}
	a.cloud.restoreTask.stop()
	a.cloud.authTask.stop()
	a.cloud.syncTask.stop()
	a.cloud.pushQueued = false
	a.cloud.session = nil
	a.cloud.ui.reset()
	a.resetCloudLibraryState()
	if a.cloud.store != nil {
		store := a.cloud.store
		a.run(func() {
			ctx, cancel := context.WithTimeout(context.Background(), credentialTimeout)
			defer cancel()
			if err := store.Delete(ctx); err != nil {
				log.Printf("cloud auth delete: %v", err)
			}
		})
	}
	if a.cloud.cache != "" {
		_ = os.Remove(a.cloud.cache)
	}
	a.syncCloudLikesToUI()
	a.refreshCloudVisiblePages()
	a.notice = "Signed out of Harmonix Cloud"
}

func (a *app) resetCloudLibraryState() {
	a.cloud.likes = nil
	a.cloud.likeSet = make(map[string]bool)
	a.cloud.playlists = nil
	a.cloud.history = nil
	a.cloud.preferences = json.RawMessage(`{}`)
	a.cloud.tombstones = json.RawMessage(`[]`)
	a.cloud.revision = 0
	a.cloud.hasInitialPull = false
	a.cloud.syncedLikeIDs = make(map[string]bool)
	a.cloud.syncedPlaylistIDs = make(map[string]bool)
	a.cloud.lastSyncAt = time.Time{}
	a.cloud.syncErr = ""
}

func (a *app) startCloudSSE() {
	if a.cloud.sseCancel != nil {
		a.cloud.sseCancel()
		a.cloud.sseCancel = nil
	}
	if !a.cloudSignedIn() || !a.cloudAutoSyncEnabled() {
		return
	}
	if a.cloud.session.AccessToken == "" {
		return
	}
	ctx, cancel := context.WithCancel(context.Background())
	a.cloud.sseCancel = cancel
	client := a.cloud.client
	gen := a.cloud.authGen
	initialSess := *a.cloud.session
	go func() {
		defer a.recoverBackground("cloud SSE")
		backoff := 2 * time.Second
		curSess := initialSess
		for ctx.Err() == nil {
			var snapSess cloudauth.Session
			var snapGen uint64
			done := make(chan struct{})
			a.update(func() {
				if a.cloud.session != nil {
					snapSess = *a.cloud.session
				}
				snapGen = a.cloud.authGen
				close(done)
			})
			select {
			case <-ctx.Done():
				return
			case <-done:
			}
			if snapGen != gen || snapSess.User.UID == "" {
				return
			}
			curSess = snapSess
			if refreshed, rerr := a.validCloudToken(ctx, client, curSess); rerr == nil && refreshed.AccessToken != "" {
				curSess = refreshed
				if curSess.AccessToken != snapSess.AccessToken {
					updated := curSess
					a.update(func() { a.updateCloudSessionToken(updated) })
				}
			}
			startedAt := time.Now()
			err := client.SubscribeLibraryEvents(ctx, curSess.AccessToken, func() {
				a.update(func() {
					if a.cloudSignedIn() && a.cloudAutoSyncEnabled() && !a.cloud.syncTask.busy() {
						a.syncCloudLibrary(false)
					}
				})
			})
			if ctx.Err() != nil {
				return
			}
			if time.Since(startedAt) >= 30*time.Second {
				backoff = 2 * time.Second
			}
			if err != nil {
				log.Printf("cloud SSE reconnect after error: %v", err)
			}
			select {
			case <-ctx.Done():
				return
			case <-time.After(backoff):
				if backoff < 30*time.Second {
					backoff *= 2
				}
			}
		}
	}()
}

func (a *app) validCloudToken(ctx context.Context, client *cloudauth.Client, sess cloudauth.Session) (cloudauth.Session, error) {
	if sess.ExpiresAtUnix > time.Now().Unix()+120 {
		return sess, nil
	}
	if sess.RefreshToken == "" {
		return sess, nil
	}
	refreshed, err := client.Refresh(ctx, sess)
	if err != nil {
		return sess, err
	}
	if a.cloud.store != nil {
		if b, merr := json.Marshal(refreshed); merr == nil {
			_ = a.cloud.store.Save(ctx, string(b))
		}
	}
	return refreshed, nil
}

func (a *app) syncCloudLibrary(manual bool) {
	if !a.cloudSignedIn() {
		return
	}
	client := a.cloud.client
	sess := *a.cloud.session
	initial := !a.cloud.hasInitialPull
	localDoc := a.currentCloudDocument()
	a.cloud.syncErr = ""

	type result struct {
		sess     cloudauth.Session
		doc      cloudauth.Document
		revision int64
		changed  bool
	}
	startTask(a, &a.cloud.syncTask, cloudRequestTimeout, func(ctx context.Context) (result, error) {
		activeSess, err := a.validCloudToken(ctx, client, sess)
		if err != nil {
			return result{}, err
		}
		snap, err := client.GetLibrary(ctx, activeSess.AccessToken)
		if err != nil {
			return result{}, err
		}
		if !initial && a.cloud.revision > 0 && snap.Revision == a.cloud.revision {
			return result{sess: activeSess, doc: snap.Doc, revision: snap.Revision, changed: false}, nil
		}
		merged := snap.Doc
		finalRev := snap.Revision
		if initial {
			localLikes := trackSet(localDoc.Likes)
			remoteLikes := trackSet(snap.Doc.Likes)
			localPls := playlistSet(localDoc.Playlists)
			remotePls := playlistSet(snap.Doc.Playlists)

			merged = cloudauth.Document{
				Version:     1,
				Likes:       cloudauth.MergeTracks(localDoc.Likes, snap.Doc.Likes, nil),
				Playlists:   cloudauth.MergePlaylists(localDoc.Playlists, snap.Doc.Playlists, nil),
				History:     trimHistory(cloudauth.MergeTracks(localDoc.History, snap.Doc.History, nil)),
				Preferences: snap.Doc.Preferences,
				Tombstones:  snap.Doc.Tombstones,
			}
			needsPush := !snap.HasDoc && (len(merged.Likes) > 0 || len(merged.Playlists) > 0)
			if !needsPush {
				for id := range localLikes {
					if !remoteLikes[id] {
						needsPush = true
						break
					}
				}
			}
			if !needsPush {
				for id := range localPls {
					if !remotePls[id] {
						needsPush = true
						break
					}
				}
			}
			if needsPush {
				nextRev, err := client.PutLibrary(ctx, activeSess.AccessToken, snap.Revision, merged)
				if err != nil {
					var cerr *cloudauth.ConflictError
					if errors.As(err, &cerr) {
						if latest, lerr := client.GetLibrary(ctx, activeSess.AccessToken); lerr == nil {
							merged.Likes = cloudauth.MergeTracks(localDoc.Likes, latest.Doc.Likes, nil)
							merged.Playlists = cloudauth.MergePlaylists(localDoc.Playlists, latest.Doc.Playlists, nil)
							merged.History = trimHistory(cloudauth.MergeTracks(localDoc.History, latest.Doc.History, nil))
							nextRev, err = client.PutLibrary(ctx, activeSess.AccessToken, latest.Revision, merged)
						}
					}
					if err != nil {
						return result{}, err
					}
				}
				finalRev = nextRev
			}
		}
		return result{sess: activeSess, doc: merged, revision: finalRev, changed: true}, nil
	}, func(res result, err error) {
		if err != nil {
			a.cloud.syncErr = firstLine(err.Error())
			if manual {
				a.notice = "Cloud sync failed: " + a.cloud.syncErr
			}
			return
		}
		a.updateCloudSessionToken(res.sess)
		a.cloud.hasInitialPull = true
		a.cloud.lastSyncAt = time.Now()
		a.cloud.syncErr = ""
		if res.changed {
			a.applyCloudDocument(res.doc, res.revision)
		}
		if manual {
			a.notice = "Cloud library synced"
		}
	})
}

func (a *app) pushCloudLibrary() {
	if !a.cloudSignedIn() || !a.cloudAutoSyncEnabled() {
		return
	}
	if !a.cloud.hasInitialPull {
		a.syncCloudLibrary(false)
		return
	}
	if a.cloud.syncTask.busy() {
		a.cloud.pushQueued = true
		return
	}
	a.cloud.pushQueued = false
	client := a.cloud.client
	sess := *a.cloud.session
	baseRev := a.cloud.revision
	localDoc := a.currentCloudDocument()

	curLikeIDs := trackSet(localDoc.Likes)
	curPlaylistIDs := playlistSet(localDoc.Playlists)
	removedLikes := diffSet(a.cloud.syncedLikeIDs, curLikeIDs)
	removedPlaylists := diffSet(a.cloud.syncedPlaylistIDs, curPlaylistIDs)

	type result struct {
		sess     cloudauth.Session
		doc      cloudauth.Document
		revision int64
		remerged bool
	}
	startTask(a, &a.cloud.syncTask, cloudRequestTimeout, func(ctx context.Context) (result, error) {
		activeSess, err := a.validCloudToken(ctx, client, sess)
		if err != nil {
			return result{}, err
		}
		rev, err := client.PutLibrary(ctx, activeSess.AccessToken, baseRev, localDoc)
		if err != nil {
			var cerr *cloudauth.ConflictError
			if errors.As(err, &cerr) {
				snap, gerr := client.GetLibrary(ctx, activeSess.AccessToken)
				if gerr != nil {
					return result{}, gerr
				}
				remerged := cloudauth.Document{
					Version:     1,
					Likes:       cloudauth.MergeTracks(localDoc.Likes, snap.Doc.Likes, removedLikes),
					Playlists:   cloudauth.MergePlaylists(localDoc.Playlists, snap.Doc.Playlists, removedPlaylists),
					History:     trimHistory(cloudauth.MergeTracks(localDoc.History, snap.Doc.History, nil)),
					Preferences: snap.Doc.Preferences,
					Tombstones:  snap.Doc.Tombstones,
				}
				nextRev, perr := client.PutLibrary(ctx, activeSess.AccessToken, snap.Revision, remerged)
				if perr != nil {
					return result{}, perr
				}
				return result{sess: activeSess, doc: remerged, revision: nextRev, remerged: true}, nil
			}
			return result{}, err
		}
		return result{sess: activeSess, doc: localDoc, revision: rev, remerged: false}, nil
	}, func(res result, err error) {
		if err != nil {
			a.cloud.syncErr = firstLine(err.Error())
			log.Printf("cloud push error: %v", err)
			return
		}
		a.updateCloudSessionToken(res.sess)
		a.cloud.lastSyncAt = time.Now()
		a.cloud.syncErr = ""
		if res.remerged {
			a.applyCloudDocument(res.doc, res.revision)
		} else {
			a.cloud.revision = res.revision
			a.cloud.syncedLikeIDs = trackSet(res.doc.Likes)
			a.cloud.syncedPlaylistIDs = playlistSet(res.doc.Playlists)
			a.saveCloudCache()
		}
		if a.cloud.pushQueued {
			a.cloud.pushQueued = false
			a.pushCloudLibrary()
		}
	})
}

func (a *app) updateCloudSessionToken(updated cloudauth.Session) {
	if a.cloud.session == nil || a.cloud.session.User.UID != updated.User.UID {
		return
	}
	copySess := updated
	a.cloud.session = &copySess
}

func (a *app) applyCloudDocument(doc cloudauth.Document, revision int64) {
	a.cloud.likes = slices.Clone(doc.Likes)
	a.cloud.likeSet = trackSet(doc.Likes)
	a.cloud.playlists = slices.Clone(doc.Playlists)
	a.cloud.history = slices.Clone(doc.History)
	a.cloud.preferences = doc.Preferences
	a.cloud.tombstones = doc.Tombstones
	a.cloud.revision = revision
	a.cloud.syncedLikeIDs = trackSet(doc.Likes)
	a.cloud.syncedPlaylistIDs = playlistSet(doc.Playlists)
	a.saveCloudCache()
	a.syncCloudLikesToUI()
	a.refreshCloudVisiblePages()
}

func (a *app) currentCloudDocument() cloudauth.Document {
	return cloudauth.Document{
		Version:     1,
		Likes:       nonNilTracks(a.cloud.likes),
		Playlists:   nonNilPlaylists(a.cloud.playlists),
		History:     nonNilTracks(a.cloud.history),
		Preferences: a.cloud.preferences,
		Tombstones:  a.cloud.tombstones,
	}
}

func (a *app) syncCloudLikesToUI() {
	if a.cloud.likeSet == nil {
		a.cloud.likeSet = make(map[string]bool)
	}
	a.eachItem(func(item *youtube.MusicItem) {
		if item.VideoID == "" {
			return
		}
		if a.cloud.likeSet[item.VideoID] {
			item.Like = youtube.Liked
		} else if !a.signedIn() && item.Like == youtube.Liked {
			item.Like = youtube.Indifferent
		}
	})
}

func (a *app) recordCloudLike(item youtube.MusicItem, status youtube.LikeStatus) {
	if !a.cloudSignedIn() || item.VideoID == "" {
		return
	}
	if status == youtube.Liked {
		idx := slices.IndexFunc(a.cloud.likes, func(t cloudauth.Track) bool { return t.ID == item.VideoID })
		track := musicItemToCloudTrack(item, time.Now().UTC().Format(time.RFC3339), "")
		if idx >= 0 {
			a.cloud.likes[idx] = track
		} else {
			a.cloud.likes = append([]cloudauth.Track{track}, a.cloud.likes...)
		}
	} else {
		a.cloud.likes = slices.DeleteFunc(a.cloud.likes, func(t cloudauth.Track) bool { return t.ID == item.VideoID })
	}
	a.cloud.likeSet = trackSet(a.cloud.likes)
	a.saveCloudCache()
	a.refreshCloudVisiblePages()
	a.pushCloudLibrary()
}

func (a *app) createCloudPlaylist(name string, firstSong youtube.MusicItem) string {
	var idBytes [6]byte
	_, _ = rand.Read(idBytes[:])
	id := "hx_" + hex.EncodeToString(idBytes[:])
	now := time.Now().UTC().Format(time.RFC3339)
	pl := cloudauth.Playlist{
		ID:        id,
		Name:      name,
		UpdatedAt: now,
		Tracks:    []cloudauth.Track{},
	}
	if firstSong.VideoID != "" {
		pl.Tracks = append(pl.Tracks, musicItemToCloudTrack(firstSong, "", now))
	}
	a.cloud.playlists = append([]cloudauth.Playlist{pl}, a.cloud.playlists...)
	a.saveCloudCache()
	a.refreshCloudVisiblePages()
	a.pushCloudLibrary()
	return cloudPlaylistPrefix + id
}

func (a *app) addTrackToCloudPlaylist(playlistID string, song youtube.MusicItem) bool {
	id := strings.TrimPrefix(playlistID, cloudPlaylistPrefix)
	idx := slices.IndexFunc(a.cloud.playlists, func(p cloudauth.Playlist) bool { return p.ID == id })
	if idx < 0 || song.VideoID == "" {
		return false
	}
	pl := &a.cloud.playlists[idx]
	if slices.ContainsFunc(pl.Tracks, func(t cloudauth.Track) bool { return t.ID == song.VideoID }) {
		return false
	}
	now := time.Now().UTC().Format(time.RFC3339)
	pl.Tracks = append(pl.Tracks, musicItemToCloudTrack(song, "", now))
	pl.UpdatedAt = now
	a.saveCloudCache()
	a.refreshCloudVisiblePages()
	a.pushCloudLibrary()
	return true
}

func (a *app) removeTrackFromCloudPlaylist(playlistID, videoID string) {
	id := strings.TrimPrefix(playlistID, cloudPlaylistPrefix)
	idx := slices.IndexFunc(a.cloud.playlists, func(p cloudauth.Playlist) bool { return p.ID == id })
	if idx < 0 || videoID == "" {
		return
	}
	pl := &a.cloud.playlists[idx]
	pl.Tracks = slices.DeleteFunc(pl.Tracks, func(t cloudauth.Track) bool { return t.ID == videoID })
	pl.UpdatedAt = time.Now().UTC().Format(time.RFC3339)
	a.saveCloudCache()
	a.refreshCloudVisiblePages()
	a.pushCloudLibrary()
}

func (a *app) deleteCloudPlaylist(playlistID string) {
	id := strings.TrimPrefix(playlistID, cloudPlaylistPrefix)
	a.cloud.playlists = slices.DeleteFunc(a.cloud.playlists, func(p cloudauth.Playlist) bool { return p.ID == id })
	a.saveCloudCache()
	a.refreshCloudVisiblePages()
	a.pushCloudLibrary()
}

func (a *app) cloudLibrarySections() []youtube.MusicSection {
	if !a.cloudSignedIn() && len(a.cloud.likes) == 0 && len(a.cloud.playlists) == 0 {
		return nil
	}
	var sections []youtube.MusicSection
	if a.cloudSignedIn() || len(a.cloud.likes) > 0 {
		thumb := ""
		if len(a.cloud.likes) > 0 {
			thumb = a.cloud.likes[0].ThumbnailURL
		}
		likedCard := youtube.MusicItem{
			ID:         cloudLikedListID,
			PlaylistID: cloudLikedListID,
			Title:      "Liked songs",
			Subtitle:   fmt.Sprintf("Harmonix Cloud · %d tracks", len(a.cloud.likes)),
			Thumbnail:  thumb,
			Kind:       youtube.KindPlaylist,
		}
		items := []youtube.MusicItem{likedCard}
		for _, pl := range a.cloud.playlists {
			plThumb := ""
			if len(pl.Tracks) > 0 {
				plThumb = pl.Tracks[0].ThumbnailURL
			}
			items = append(items, youtube.MusicItem{
				ID:         cloudPlaylistPrefix + pl.ID,
				PlaylistID: cloudPlaylistPrefix + pl.ID,
				Title:      pl.Name,
				Subtitle:   fmt.Sprintf("Harmonix Cloud · %d tracks", len(pl.Tracks)),
				Thumbnail:  plThumb,
				Kind:       youtube.KindPlaylist,
			})
		}
		sections = append(sections, youtube.MusicSection{
			Title: "Harmonix Cloud",
			Items: items,
		})
	}
	return sections
}

func (a *app) cloudAddToPlaylistChoices() []youtube.MusicItem {
	out := make([]youtube.MusicItem, 0, len(a.cloud.playlists))
	for _, pl := range a.cloud.playlists {
		thumb := ""
		if len(pl.Tracks) > 0 {
			thumb = pl.Tracks[0].ThumbnailURL
		}
		out = append(out, youtube.MusicItem{
			ID:         cloudPlaylistPrefix + pl.ID,
			PlaylistID: cloudPlaylistPrefix + pl.ID,
			Title:      pl.Name,
			Subtitle:   "Harmonix Cloud",
			Thumbnail:  thumb,
			Kind:       youtube.KindPlaylist,
		})
	}
	return out
}

func (a *app) cloudPlaylistBrowseResult(id string) *youtube.BrowseResult {
	if id == cloudLikedListID {
		items := make([]youtube.MusicItem, 0, len(a.cloud.likes))
		thumb := ""
		for _, tr := range a.cloud.likes {
			if thumb == "" && tr.ThumbnailURL != "" {
				thumb = tr.ThumbnailURL
			}
			it := cloudTrackToMusicItem(tr, false)
			it.Like = youtube.Liked
			items = append(items, it)
		}
		return &youtube.BrowseResult{
			Title:       "Liked songs",
			Description: "Synced across your Harmonix devices",
			Thumbnail:   thumb,
			Items:       items,
		}
	}
	rawID := strings.TrimPrefix(id, cloudPlaylistPrefix)
	for _, pl := range a.cloud.playlists {
		if pl.ID == rawID {
			items := make([]youtube.MusicItem, 0, len(pl.Tracks))
			thumb := ""
			for _, tr := range pl.Tracks {
				if thumb == "" && tr.ThumbnailURL != "" {
					thumb = tr.ThumbnailURL
				}
				it := cloudTrackToMusicItem(tr, true)
				if a.cloud.likeSet[it.VideoID] {
					it.Like = youtube.Liked
				}
				items = append(items, it)
			}
			return &youtube.BrowseResult{
				Title:       pl.Name,
				Description: "Harmonix Cloud playlist",
				Thumbnail:   thumb,
				Items:       items,
			}
		}
	}
	return nil
}

func (a *app) refreshCloudVisiblePages() {
	a.pages.Clear()
	if r, id := a.route(); r.id == routeLibrary || (r.id == routePlaylist && strings.HasPrefix(id, cloudPlaylistPrefix)) {
		a.loadPage(r, id)
	}
}

func (a *app) loadCloudCache() {
	if a.cloud.cache == "" {
		return
	}
	raw, err := os.ReadFile(a.cloud.cache)
	if err != nil {
		return
	}
	var cached struct {
		Revision int64              `json:"revision"`
		Doc      cloudauth.Document `json:"doc"`
	}
	if json.Unmarshal(raw, &cached) == nil {
		a.cloud.likes = cached.Doc.Likes
		a.cloud.likeSet = trackSet(cached.Doc.Likes)
		a.cloud.playlists = cached.Doc.Playlists
		a.cloud.history = cached.Doc.History
		if len(cached.Doc.Preferences) > 0 {
			a.cloud.preferences = cached.Doc.Preferences
		}
		if len(cached.Doc.Tombstones) > 0 {
			a.cloud.tombstones = cached.Doc.Tombstones
		}
		a.cloud.revision = cached.Revision
		a.cloud.syncedLikeIDs = trackSet(cached.Doc.Likes)
		a.cloud.syncedPlaylistIDs = playlistSet(cached.Doc.Playlists)
	}
}

func (a *app) saveCloudCache() {
	if a.cloud.cache == "" {
		return
	}
	_ = os.MkdirAll(filepath.Dir(a.cloud.cache), 0o755)
	payload := struct {
		Revision int64              `json:"revision"`
		Doc      cloudauth.Document `json:"doc"`
	}{
		Revision: a.cloud.revision,
		Doc:      a.currentCloudDocument(),
	}
	if raw, err := json.Marshal(payload); err == nil {
		_ = fsutil.WriteFileAtomic(a.cloud.cache, raw, 0o600)
	}
}

func musicItemToCloudTrack(item youtube.MusicItem, likedAt, addedAt string) cloudauth.Track {
	return cloudauth.Track{
		ID:           item.VideoID,
		Source:       "youtube",
		Title:        item.Title,
		Artist:       shownArtist(item),
		ThumbnailURL: item.Thumbnail,
		DurationSec:  parseDurationSeconds(item.Duration),
		LikedAt:      likedAt,
		AddedAt:      addedAt,
	}
}

func cloudTrackToMusicItem(tr cloudauth.Track, inCloudPlaylist bool) youtube.MusicItem {
	sub := tr.Artist
	if sub == "" {
		sub = "YouTube Music"
	}
	setID := ""
	if inCloudPlaylist {
		setID = tr.ID
	}
	return youtube.MusicItem{
		ID:            tr.ID,
		VideoID:       tr.ID,
		PlaylistSetID: setID,
		Title:         tr.Title,
		Artists:       tr.Artist,
		Artist:        tr.Artist,
		Subtitle:      sub,
		Thumbnail:     tr.ThumbnailURL,
		Duration:      formatDurationSec(tr.DurationSec),
		Kind:          youtube.KindTrack,
	}
}

func parseDurationSeconds(dur string) int {
	dur = strings.TrimSpace(dur)
	if dur == "" {
		return -1
	}
	parts := strings.Split(dur, ":")
	total := 0
	for _, p := range parts {
		n, err := strconv.Atoi(strings.TrimSpace(p))
		if err != nil {
			return -1
		}
		total = total*60 + n
	}
	return total
}

func formatDurationSec(sec int) string {
	if sec <= 0 {
		return ""
	}
	if sec >= 3600 {
		return fmt.Sprintf("%d:%02d:%02d", sec/3600, (sec%3600)/60, sec%60)
	}
	return fmt.Sprintf("%d:%02d", sec/60, sec%60)
}

func trackSet(tracks []cloudauth.Track) map[string]bool {
	m := make(map[string]bool, len(tracks))
	for _, t := range tracks {
		if t.ID != "" {
			m[t.ID] = true
		}
	}
	return m
}

func playlistSet(playlists []cloudauth.Playlist) map[string]bool {
	m := make(map[string]bool, len(playlists))
	for _, p := range playlists {
		if p.ID != "" {
			m[p.ID] = true
		}
	}
	return m
}

func diffSet(before, after map[string]bool) map[string]bool {
	out := make(map[string]bool)
	for k := range before {
		if !after[k] {
			out[k] = true
		}
	}
	return out
}

func trimHistory(tracks []cloudauth.Track) []cloudauth.Track {
	if len(tracks) > 200 {
		return tracks[:200]
	}
	return tracks
}

func nonNilTracks(tracks []cloudauth.Track) []cloudauth.Track {
	if tracks == nil {
		return []cloudauth.Track{}
	}
	return tracks
}

func nonNilPlaylists(pls []cloudauth.Playlist) []cloudauth.Playlist {
	if pls == nil {
		return []cloudauth.Playlist{}
	}
	return pls
}

func newDesktopSessionID() string {
	var b [10]byte
	_, _ = rand.Read(b[:])
	return "hx_desk_" + hex.EncodeToString(b[:])
}
