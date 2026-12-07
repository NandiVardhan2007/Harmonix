package cookies

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"net"
	"net/http"
	"net/url"
	"strings"
	"time"
)

// ErrOAuthRequiresChromium is returned when no Chromium-based browser is found for interactive OAuth.
var ErrOAuthRequiresChromium = errors.New("Google Sign-In requires Chrome, Edge, Brave, or Chromium")

// OAuthOptions configures interactive Google OAuth capture via an isolated browser window.
type OAuthOptions struct {
	URL            string
	CallbackPrefix string
}

// SignInOAuth opens an isolated Chromium-family window for OAuth and returns the callback URL
// once the browser navigates to CallbackPrefix with id_token/code or error parameters.
func SignInOAuth(ctx context.Context, opts OAuthOptions) (string, error) {
	if opts.URL == "" || opts.CallbackPrefix == "" {
		return "", errors.New("oauth URL and callback prefix are required")
	}
	if !hostReachable(ctx) {
		return "", ErrNeedsHostAccess
	}
	b, ok := findBrowser(ctx, false)
	if !ok {
		return "", ErrOAuthRequiresChromium
	}
	profile, err := b.privateProfile()
	if err != nil {
		return "", err
	}
	defer removeAll(profile)

	ctx, cancel := context.WithTimeout(ctx, SignInTimeout)
	defer cancel()

	cmd := hostCommand(ctx, b.path, b.windowArgs(profile, opts.URL)...)
	if err := cmd.Start(); err != nil {
		return "", fmt.Errorf("start the browser: %w", err)
	}
	exited := make(chan struct{})
	go func() {
		_ = cmd.Wait()
		close(exited)
	}()
	defer func() {
		cancel()
		<-exited
	}()

	port, path, err := waitDebugPort(ctx, profile, exited)
	if err != nil {
		return "", err
	}
	ws, err := dialWS(ctx, net.JoinHostPort("127.0.0.1", port), path)
	if err != nil {
		return "", err
	}
	tools := &devtools{ws: ws}
	defer func() {
		closeCtx, stop := context.WithTimeout(context.Background(), browserQuitTimeout)
		tools.closeBrowser(closeCtx)
		stop()
		_ = ws.Close()
	}()

	httpClient := &http.Client{Timeout: 2 * time.Second}
	listURL := "http://" + net.JoinHostPort("127.0.0.1", port) + "/json/list"

	type pageTarget struct {
		ID                   string `json:"id"`
		Type                 string `json:"type"`
		URL                  string `json:"url"`
		WebSocketDebuggerURL string `json:"webSocketDebuggerUrl"`
	}

	for {
		req, _ := http.NewRequestWithContext(ctx, http.MethodGet, listURL, nil)
		resp, reqErr := httpClient.Do(req)
		if reqErr != nil {
			if ctx.Err() != nil {
				return "", windowContextError(ctx)
			}
			select {
			case <-exited:
				return "", ErrWindowClosed
			default:
				return "", ErrWindowClosed
			}
		}
		var targets []pageTarget
		_ = json.NewDecoder(resp.Body).Decode(&targets)
		_ = resp.Body.Close()

		for _, t := range targets {
			if t.Type != "page" {
				continue
			}
			if strings.HasPrefix(t.URL, opts.CallbackPrefix) {
				if hasOAuthPayload(t.URL) {
					return t.URL, nil
				}
				if t.WebSocketDebuggerURL != "" {
					if fullURL := evalPageURL(ctx, t.WebSocketDebuggerURL); strings.HasPrefix(fullURL, opts.CallbackPrefix) && hasOAuthPayload(fullURL) {
						return fullURL, nil
					}
				}
			}
		}

		select {
		case <-exited:
			return "", ErrWindowClosed
		case <-ctx.Done():
			return "", windowContextError(ctx)
		case <-time.After(200 * time.Millisecond):
		}
	}
}

func hasOAuthPayload(rawURL string) bool {
	u, err := url.Parse(rawURL)
	if err != nil {
		return false
	}
	if q := u.Query(); q.Get("id_token") != "" || q.Get("code") != "" || q.Get("error") != "" {
		return true
	}
	if frag, err := url.ParseQuery(u.Fragment); err == nil {
		if frag.Get("id_token") != "" || frag.Get("code") != "" || frag.Get("error") != "" {
			return true
		}
	}
	return false
}

func evalPageURL(ctx context.Context, wsURL string) string {
	u, err := url.Parse(wsURL)
	if err != nil || u.Host == "" {
		return ""
	}
	ws, err := dialWS(ctx, u.Host, u.RequestURI())
	if err != nil {
		return ""
	}
	defer ws.Close()
	defer ws.limit(ctx)()
	req, _ := json.Marshal(map[string]any{
		"id":     1,
		"method": "Runtime.evaluate",
		"params": map[string]any{"expression": "window.location.href", "returnByValue": true},
	})
	if err := ws.writeText(req); err != nil {
		return ""
	}
	for {
		raw, err := ws.readMessage()
		if err != nil {
			return ""
		}
		var reply struct {
			ID     int `json:"id"`
			Result struct {
				Result struct {
					Value string `json:"value"`
				} `json:"result"`
			} `json:"result"`
		}
		if json.Unmarshal(raw, &reply) == nil && reply.ID == 1 {
			return reply.Result.Result.Value
		}
	}
}
