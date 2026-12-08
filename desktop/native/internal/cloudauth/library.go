package cloudauth

import (
	"bufio"
	"bytes"
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"strings"
	"time"
)

type Track struct {
	ID           string `json:"id"`
	Source       string `json:"source"`
	Title        string `json:"title"`
	Artist       string `json:"artist"`
	ThumbnailURL string `json:"thumbnailUrl"`
	DurationSec  int    `json:"durationSec"`
	LikedAt      string `json:"likedAt,omitempty"`
	AddedAt      string `json:"addedAt,omitempty"`
	PlayedAt     string `json:"playedAt,omitempty"`
}

type Playlist struct {
	ID        string  `json:"id"`
	Name      string  `json:"name"`
	UpdatedAt string  `json:"updatedAt,omitempty"`
	Tracks    []Track `json:"tracks"`
}

type Document struct {
	Version     int             `json:"version"`
	Likes       []Track         `json:"likes"`
	Playlists   []Playlist      `json:"playlists"`
	History     []Track         `json:"history"`
	Preferences json.RawMessage `json:"preferences,omitempty"`
	Tombstones  json.RawMessage `json:"tombstones,omitempty"`
}

func EmptyDocument() Document {
	return Document{
		Version:     1,
		Likes:       []Track{},
		Playlists:   []Playlist{},
		History:     []Track{},
		Preferences: json.RawMessage(`{}`),
		Tombstones:  json.RawMessage(`[]`),
	}
}

type LibrarySnapshot struct {
	UpdatedAt int64
	Revision  int64
	Doc       Document
	HasDoc    bool
}

type ConflictError struct {
	CurrentRevision int64
}

func (e *ConflictError) Error() string {
	return fmt.Sprintf("cloud library revision conflict (server rev %d)", e.CurrentRevision)
}

func (c *Client) GetLibrary(ctx context.Context, accessToken string) (LibrarySnapshot, error) {
	if accessToken == "" {
		return LibrarySnapshot{}, errors.New("sign in required")
	}
	raw, err := c.backendRequest(ctx, http.MethodGet, "/api/v1/library", accessToken, nil)
	if err != nil {
		return LibrarySnapshot{}, err
	}
	var resp struct {
		UpdatedAt int64           `json:"updatedAt"`
		Revision  int64           `json:"revision"`
		Doc       json.RawMessage `json:"doc"`
	}
	if err := json.Unmarshal(raw, &resp); err != nil {
		return LibrarySnapshot{}, err
	}
	snap := LibrarySnapshot{
		UpdatedAt: resp.UpdatedAt,
		Revision:  resp.Revision,
		Doc:       EmptyDocument(),
	}
	trimmed := strings.TrimSpace(string(resp.Doc))
	if trimmed != "" && trimmed != "null" {
		var doc Document
		if err := json.Unmarshal(resp.Doc, &doc); err != nil {
			return LibrarySnapshot{}, err
		}
		if doc.Version == 0 {
			doc.Version = 1
		}
		if doc.Likes == nil {
			doc.Likes = []Track{}
		}
		if doc.Playlists == nil {
			doc.Playlists = []Playlist{}
		}
		if doc.History == nil {
			doc.History = []Track{}
		}
		if len(bytes.TrimSpace(doc.Preferences)) == 0 || string(bytes.TrimSpace(doc.Preferences)) == "null" {
			doc.Preferences = json.RawMessage(`{}`)
		}
		if len(bytes.TrimSpace(doc.Tombstones)) == 0 || string(bytes.TrimSpace(doc.Tombstones)) == "null" {
			doc.Tombstones = json.RawMessage(`[]`)
		}
		snap.Doc = doc
		snap.HasDoc = true
	}
	return snap, nil
}

func (c *Client) PutLibrary(ctx context.Context, accessToken string, baseRevision int64, doc Document) (int64, error) {
	if accessToken == "" {
		return 0, errors.New("sign in required")
	}
	if doc.Version == 0 {
		doc.Version = 1
	}
	if doc.Likes == nil {
		doc.Likes = []Track{}
	}
	if doc.Playlists == nil {
		doc.Playlists = []Playlist{}
	}
	if doc.History == nil {
		doc.History = []Track{}
	}
	if len(bytes.TrimSpace(doc.Preferences)) == 0 {
		doc.Preferences = json.RawMessage(`{}`)
	}
	if len(bytes.TrimSpace(doc.Tombstones)) == 0 {
		doc.Tombstones = json.RawMessage(`[]`)
	}
	body, err := json.Marshal(map[string]any{
		"baseRevision": baseRevision,
		"doc":          doc,
	})
	if err != nil {
		return 0, err
	}
	req, err := http.NewRequestWithContext(ctx, http.MethodPut, c.BackendURL+"/api/v1/library", bytes.NewReader(body))
	if err != nil {
		return 0, err
	}
	req.Header.Set("Authorization", "Bearer "+accessToken)
	req.Header.Set("Content-Type", "application/json")
	req.Header.Set("Accept", "application/json")
	resp, err := c.httpClient().Do(req)
	if err != nil {
		return 0, err
	}
	defer resp.Body.Close()
	raw, err := io.ReadAll(io.LimitReader(resp.Body, 1<<20))
	if err != nil {
		return 0, err
	}
	if resp.StatusCode == http.StatusConflict {
		var conflict struct {
			Revision int64 `json:"revision"`
		}
		_ = json.Unmarshal(raw, &conflict)
		return 0, &ConflictError{CurrentRevision: conflict.Revision}
	}
	if resp.StatusCode < 200 || resp.StatusCode >= 300 {
		return 0, fmt.Errorf("cloud sync failed (%d)", resp.StatusCode)
	}
	var out struct {
		Revision int64 `json:"revision"`
	}
	if err := json.Unmarshal(raw, &out); err != nil || out.Revision <= 0 {
		return 0, errors.New("cloud sync response missing valid revision")
	}
	return out.Revision, nil
}

// MergeTracks unions local and remote tracks by ID while excluding IDs in excluded.
func MergeTracks(local, remote []Track, excluded map[string]bool) []Track {
	out := make([]Track, 0, len(local)+len(remote))
	seen := make(map[string]bool, len(local)+len(remote))
	for _, t := range local {
		if t.ID == "" || excluded[t.ID] || seen[t.ID] {
			continue
		}
		seen[t.ID] = true
		out = append(out, t)
	}
	for _, t := range remote {
		if t.ID == "" || excluded[t.ID] || seen[t.ID] {
			continue
		}
		seen[t.ID] = true
		out = append(out, t)
	}
	return out
}

// MergePlaylists unions local and remote playlists by ID while excluding IDs in excluded.
func MergePlaylists(local, remote []Playlist, excluded map[string]bool) []Playlist {
	out := make([]Playlist, 0, len(local)+len(remote))
	seen := make(map[string]bool, len(local)+len(remote))
	for _, pl := range local {
		if pl.ID == "" || excluded[pl.ID] || seen[pl.ID] {
			continue
		}
		seen[pl.ID] = true
		out = append(out, pl)
	}
	for _, pl := range remote {
		if pl.ID == "" || excluded[pl.ID] || seen[pl.ID] {
			continue
		}
		seen[pl.ID] = true
		out = append(out, pl)
	}
	return out
}

var sharedSSEClient = &http.Client{
	Transport: &http.Transport{
		ResponseHeaderTimeout: 15 * time.Second,
	},
}

// SubscribeLibraryEvents opens the SSE stream and calls onLibraryUpdated whenever another device pushes library updates.
func (c *Client) SubscribeLibraryEvents(ctx context.Context, accessToken string, onLibraryUpdated func()) error {
	if accessToken == "" {
		return errors.New("sign in required")
	}
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, c.BackendURL+"/api/v1/library/events", nil)
	if err != nil {
		return err
	}
	req.Header.Set("Authorization", "Bearer "+accessToken)
	req.Header.Set("Accept", "text/event-stream")
	httpClient := c.HTTP
	if httpClient == nil {
		httpClient = sharedSSEClient
	}
	resp, err := httpClient.Do(req)
	if err != nil {
		return err
	}
	defer resp.Body.Close()
	if resp.StatusCode < 200 || resp.StatusCode >= 300 {
		return fmt.Errorf("SSE failed (%d)", resp.StatusCode)
	}
	scanner := bufio.NewScanner(resp.Body)
	var eventName string
	for scanner.Scan() {
		line := scanner.Text()
		if line == "" {
			if eventName == "library_updated" && onLibraryUpdated != nil {
				onLibraryUpdated()
			}
			eventName = ""
			continue
		}
		if strings.HasPrefix(line, "event:") {
			eventName = strings.TrimSpace(strings.TrimPrefix(line, "event:"))
		}
	}
	return scanner.Err()
}
