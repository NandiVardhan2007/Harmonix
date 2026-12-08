package cloudauth

import (
	"bytes"
	"context"
	"crypto/rand"
	"crypto/subtle"
	"encoding/base64"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"os"
	"strconv"
	"strings"
	"time"
)

const (
	DefaultFirebaseAPIKey  = "AIzaSyAxFORyi1IyCOVuC9RmoHzsblUqnHidM2I"
	DefaultGoogleClientID  = "403546435234-bocjvin71ovbr800ue0ka8s4jk6qsdf4.apps.googleusercontent.com"
	DefaultBackendURL      = "https://harmonix-api-mqsh.onrender.com"
	DefaultFirebaseBase    = "https://identitytoolkit.googleapis.com"
	DefaultSecureTokenBase = "https://securetoken.googleapis.com"
	FirebaseAuthHandlerURI = "https://harmonix-e51fd.firebaseapp.com/__/auth/handler"
)

type User struct {
	UID         string `json:"uid"`
	Email       string `json:"email"`
	DisplayName string `json:"displayName,omitempty"`
	PhotoURL    string `json:"photoUrl,omitempty"`
}

type Session struct {
	AccessToken   string `json:"accessToken"`
	RefreshToken  string `json:"refreshToken"`
	User          User   `json:"user"`
	ExpiresAtUnix int64  `json:"expiresAt"`
}

type Client struct {
	FirebaseAPIKey  string
	GoogleClientID  string
	BackendURL      string
	FirebaseBase    string
	SecureTokenBase string
	HTTP            *http.Client
}

func NewClient() *Client {
	apiKey := strings.TrimSpace(os.Getenv("HARMONIX_FIREBASE_API_KEY"))
	if apiKey == "" {
		apiKey = DefaultFirebaseAPIKey
	}
	googleID := strings.TrimSpace(os.Getenv("HARMONIX_GOOGLE_WEB_CLIENT_ID"))
	if googleID == "" {
		googleID = DefaultGoogleClientID
	}
	backendURL := strings.TrimRight(strings.TrimSpace(os.Getenv("HARMONIX_API_URL")), "/")
	if backendURL == "" {
		backendURL = DefaultBackendURL
	}
	return &Client{
		FirebaseAPIKey:  apiKey,
		GoogleClientID:  googleID,
		BackendURL:      backendURL,
		FirebaseBase:    DefaultFirebaseBase,
		SecureTokenBase: DefaultSecureTokenBase,
		HTTP:            &http.Client{Timeout: 25 * time.Second},
	}
}

func (c *Client) httpClient() *http.Client {
	if c.HTTP != nil {
		return c.HTTP
	}
	return http.DefaultClient
}

// MaskResetEmail reveals only the last 4 characters before '@' and domain for password recovery,
// matching the Android & Web OTP screens (e.g. "****john@gmail.com").
func MaskResetEmail(raw string) string {
	trimmed := strings.TrimSpace(raw)
	if trimmed == "" {
		return "your email"
	}
	at := strings.IndexByte(trimmed, '@')
	if at <= 0 {
		return trimmed
	}
	local := trimmed[:at]
	domain := trimmed[at:]
	if len(local) > 4 {
		return "****" + local[len(local)-4:] + domain
	}
	return local + domain
}

// GoogleOAuthURL builds the Google OAuth implicit-ID-token URL authorized for Harmonix's Firebase web client.
func (c *Client) GoogleOAuthURL() string {
	u, _ := c.GoogleOAuthURLWithNonce()
	return u
}

// GoogleOAuthURLWithNonce builds the Google OAuth URL along with the generated nonce for ID token verification.
func (c *Client) GoogleOAuthURLWithNonce() (string, string) {
	var b [16]byte
	_, _ = rand.Read(b[:])
	nonce := hex.EncodeToString(b[:])
	v := url.Values{}
	v.Set("client_id", c.GoogleClientID)
	v.Set("redirect_uri", FirebaseAuthHandlerURI)
	v.Set("response_type", "id_token")
	v.Set("scope", "openid email profile")
	v.Set("prompt", "select_account")
	v.Set("nonce", nonce)
	return "https://accounts.google.com/o/oauth2/v2/auth?" + v.Encode(), nonce
}

// VerifyIDTokenNonce checks that an OAuth JWT's payload nonce claim matches expectedNonce.
func VerifyIDTokenNonce(idToken, expectedNonce string) error {
	if expectedNonce == "" {
		return nil
	}
	parts := strings.Split(idToken, ".")
	if len(parts) < 2 {
		return errors.New("Google sign-in returned a malformed ID token")
	}
	payloadBytes, err := base64.RawURLEncoding.DecodeString(parts[1])
	if err != nil {
		return errors.New("Google sign-in returned an unreadable ID token")
	}
	var claims struct {
		Nonce string `json:"nonce"`
	}
	if err := json.Unmarshal(payloadBytes, &claims); err != nil {
		return errors.New("Google sign-in returned invalid ID token claims")
	}
	if subtle.ConstantTimeCompare([]byte(claims.Nonce), []byte(expectedNonce)) != 1 {
		return errors.New("Google sign-in nonce mismatch")
	}
	return nil
}

// ExtractIDToken parses Google OAuth's callback URL and returns the id_token or error.
func ExtractIDToken(callbackURL string) (string, error) {
	u, err := url.Parse(callbackURL)
	if err != nil {
		return "", err
	}
	vals := u.Query()
	if frag, ferr := url.ParseQuery(u.Fragment); ferr == nil {
		for k, v := range frag {
			if vals.Get(k) == "" && len(v) > 0 {
				vals.Set(k, v[0])
			}
		}
	}
	if errMsg := vals.Get("error_description"); errMsg != "" {
		return "", errors.New(errMsg)
	}
	if errCode := vals.Get("error"); errCode != "" {
		return "", fmt.Errorf("Google sign-in failed: %s", errCode)
	}
	token := strings.TrimSpace(vals.Get("id_token"))
	if token == "" {
		return "", errors.New("Google sign-in did not return an ID token")
	}
	return token, nil
}

func (c *Client) SignInWithPassword(ctx context.Context, email, password string) (Session, error) {
	email = strings.TrimSpace(email)
	raw, err := c.firebasePost(ctx, "/v1/accounts:signInWithPassword", map[string]any{
		"email":             email,
		"password":          password,
		"returnSecureToken": true,
	})
	if err != nil {
		return Session{}, err
	}
	return parseFirebaseAuthResponse(raw, email)
}

func (c *Client) SignUp(ctx context.Context, displayName, email, password string) (Session, error) {
	email = strings.TrimSpace(email)
	raw, err := c.firebasePost(ctx, "/v1/accounts:signUp", map[string]any{
		"email":             email,
		"password":          password,
		"returnSecureToken": true,
	})
	if err != nil {
		return Session{}, err
	}
	sess, err := parseFirebaseAuthResponse(raw, email)
	if err != nil {
		return Session{}, err
	}
	cleanName := strings.TrimSpace(displayName)
	if cleanName != "" {
		sess.User.DisplayName = cleanName
		_, _ = c.firebasePost(ctx, "/v1/accounts:update", map[string]any{
			"idToken":     sess.AccessToken,
			"displayName": cleanName,
		})
	}
	if _, err := c.backendRequest(ctx, http.MethodPost, "/api/v1/auth/otp/send", "", map[string]any{
		"email":   email,
		"purpose": "signup",
	}); err != nil {
		return Session{}, err
	}
	return sess, nil
}

func (c *Client) ResendSignupOTP(ctx context.Context, email string) error {
	_, err := c.backendRequest(ctx, http.MethodPost, "/api/v1/auth/otp/send", "", map[string]any{
		"email":   strings.TrimSpace(email),
		"purpose": "signup",
	})
	return err
}

func (c *Client) VerifySignupOTP(ctx context.Context, email, code string) error {
	_, err := c.backendRequest(ctx, http.MethodPost, "/api/v1/auth/otp/verify", "", map[string]any{
		"email":   strings.TrimSpace(email),
		"code":    strings.TrimSpace(code),
		"purpose": "signup",
	})
	return err
}

func (c *Client) RequestPasswordReset(ctx context.Context, email string) error {
	_, err := c.backendRequest(ctx, http.MethodPost, "/api/v1/auth/password-reset/send", "", map[string]any{
		"email": strings.TrimSpace(email),
	})
	return err
}

func (c *Client) ConfirmPasswordReset(ctx context.Context, email, code, newPassword string) error {
	_, err := c.backendRequest(ctx, http.MethodPost, "/api/v1/auth/password-reset/confirm", "", map[string]any{
		"email":       strings.TrimSpace(email),
		"code":        strings.TrimSpace(code),
		"newPassword": newPassword,
	})
	return err
}

func (c *Client) SignInWithGoogleIDToken(ctx context.Context, idToken string) (Session, error) {
	raw, err := c.firebasePost(ctx, "/v1/accounts:signInWithIdp", map[string]any{
		"postBody":            "id_token=" + url.QueryEscape(idToken) + "&providerId=google.com",
		"requestUri":          "http://localhost",
		"returnIdpCredential": true,
		"returnSecureToken":   true,
	})
	if err != nil {
		return Session{}, err
	}
	return parseFirebaseAuthResponse(raw, "")
}

func (c *Client) Refresh(ctx context.Context, sess Session) (Session, error) {
	if strings.TrimSpace(sess.RefreshToken) == "" {
		return Session{}, errors.New("missing refresh token")
	}
	form := url.Values{}
	form.Set("grant_type", "refresh_token")
	form.Set("refresh_token", sess.RefreshToken)
	endpoint := strings.TrimRight(c.SecureTokenBase, "/") + "/v1/token?key=" + url.QueryEscape(c.FirebaseAPIKey)
	req, err := http.NewRequestWithContext(ctx, http.MethodPost, endpoint, strings.NewReader(form.Encode()))
	if err != nil {
		return Session{}, err
	}
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	req.Header.Set("Accept", "application/json")
	resp, err := c.httpClient().Do(req)
	if err != nil {
		return Session{}, err
	}
	defer resp.Body.Close()
	body, err := io.ReadAll(io.LimitReader(resp.Body, 1<<20))
	if err != nil {
		return Session{}, err
	}
	if resp.StatusCode < 200 || resp.StatusCode >= 300 {
		return Session{}, errors.New(formatFirebaseError(body, resp.StatusCode))
	}
	var out struct {
		IDToken      string `json:"id_token"`
		RefreshToken string `json:"refresh_token"`
		UserID       string `json:"user_id"`
		ExpiresIn    string `json:"expires_in"`
	}
	if err := json.Unmarshal(body, &out); err != nil {
		return Session{}, err
	}
	if out.IDToken == "" {
		return Session{}, errors.New("token refresh did not return an ID token")
	}
	expSec, _ := strconv.ParseInt(out.ExpiresIn, 10, 64)
	if expSec <= 0 {
		expSec = 3600
	}
	if out.RefreshToken != "" {
		sess.RefreshToken = out.RefreshToken
	}
	if out.UserID != "" {
		sess.User.UID = out.UserID
	}
	sess.AccessToken = out.IDToken
	sess.ExpiresAtUnix = time.Now().Unix() + expSec
	return sess, nil
}

func (c *Client) RegisterSession(ctx context.Context, accessToken, sessionID, deviceName, platform string) error {
	if accessToken == "" || sessionID == "" {
		return nil
	}
	_, err := c.backendRequest(ctx, http.MethodPost, "/api/v1/me/sessions/register", accessToken, map[string]any{
		"sessionId":  sessionID,
		"deviceName": deviceName,
		"platform":   platform,
	})
	return err
}

func (c *Client) firebasePost(ctx context.Context, path string, payload any) ([]byte, error) {
	if c.FirebaseAPIKey == "" {
		return nil, errors.New("Firebase API key is not configured")
	}
	raw, err := json.Marshal(payload)
	if err != nil {
		return nil, err
	}
	endpoint := strings.TrimRight(c.FirebaseBase, "/") + path + "?key=" + url.QueryEscape(c.FirebaseAPIKey)
	req, err := http.NewRequestWithContext(ctx, http.MethodPost, endpoint, bytes.NewReader(raw))
	if err != nil {
		return nil, err
	}
	req.Header.Set("Content-Type", "application/json")
	req.Header.Set("Accept", "application/json")
	resp, err := c.httpClient().Do(req)
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()
	body, err := io.ReadAll(io.LimitReader(resp.Body, 1<<20))
	if err != nil {
		return nil, err
	}
	if resp.StatusCode < 200 || resp.StatusCode >= 300 {
		return nil, errors.New(formatFirebaseError(body, resp.StatusCode))
	}
	return body, nil
}

func (c *Client) backendRequest(ctx context.Context, method, path, accessToken string, payload any) ([]byte, error) {
	if c.BackendURL == "" {
		return nil, errors.New("Harmonix backend URL is not configured")
	}
	var bodyReader io.Reader
	if payload != nil {
		raw, err := json.Marshal(payload)
		if err != nil {
			return nil, err
		}
		bodyReader = bytes.NewReader(raw)
	}
	req, err := http.NewRequestWithContext(ctx, method, c.BackendURL+path, bodyReader)
	if err != nil {
		return nil, err
	}
	if payload != nil {
		req.Header.Set("Content-Type", "application/json")
	}
	req.Header.Set("Accept", "application/json")
	if accessToken != "" {
		req.Header.Set("Authorization", "Bearer "+accessToken)
	}
	resp, err := c.httpClient().Do(req)
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()
	body, err := io.ReadAll(io.LimitReader(resp.Body, 4<<20))
	if err != nil {
		return nil, err
	}
	if resp.StatusCode < 200 || resp.StatusCode >= 300 {
		var errDoc struct {
			Message string `json:"message"`
			Error   string `json:"error"`
		}
		if json.Unmarshal(body, &errDoc) == nil {
			if errDoc.Message != "" {
				return nil, errors.New(errDoc.Message)
			}
			if errDoc.Error != "" {
				return nil, errors.New(errDoc.Error)
			}
		}
		return nil, fmt.Errorf("Harmonix API error (%d)", resp.StatusCode)
	}
	return body, nil
}

func parseFirebaseAuthResponse(raw []byte, fallbackEmail string) (Session, error) {
	var out struct {
		IDToken      string `json:"idToken"`
		RefreshToken string `json:"refreshToken"`
		LocalID      string `json:"localId"`
		Email        string `json:"email"`
		DisplayName  string `json:"displayName"`
		FullName     string `json:"fullName"`
		PhotoURL     string `json:"photoUrl"`
		ExpiresIn    string `json:"expiresIn"`
	}
	if err := json.Unmarshal(raw, &out); err != nil {
		return Session{}, err
	}
	if out.IDToken == "" {
		return Session{}, errors.New("Firebase response did not include an idToken")
	}
	email := out.Email
	if email == "" {
		email = fallbackEmail
	}
	name := out.DisplayName
	if name == "" {
		name = out.FullName
	}
	if name == "" && strings.Contains(email, "@") {
		name = strings.SplitN(email, "@", 2)[0]
	}
	expSec, _ := strconv.ParseInt(out.ExpiresIn, 10, 64)
	if expSec <= 0 {
		expSec = 3600
	}
	return Session{
		AccessToken:  out.IDToken,
		RefreshToken: out.RefreshToken,
		User: User{
			UID:         out.LocalID,
			Email:       email,
			DisplayName: name,
			PhotoURL:    out.PhotoURL,
		},
		ExpiresAtUnix: time.Now().Unix() + expSec,
	}, nil
}

func formatFirebaseError(raw []byte, code int) string {
	var errBody struct {
		Error struct {
			Message string `json:"message"`
		} `json:"error"`
	}
	_ = json.Unmarshal(raw, &errBody)
	msg := errBody.Error.Message
	switch msg {
	case "EMAIL_EXISTS":
		return "An account with this email already exists. Please sign in."
	case "EMAIL_NOT_FOUND", "INVALID_PASSWORD", "INVALID_LOGIN_CREDENTIALS":
		return "Invalid email or password."
	case "USER_DISABLED":
		return "This account has been disabled."
	case "TOO_MANY_ATTEMPTS_TRY_LATER":
		return "Too many attempts. Please try again later."
	case "WEAK_PASSWORD":
		return "Password must be at least 6 characters."
	case "INVALID_EMAIL":
		return "Please enter a valid email address."
	case "TOKEN_EXPIRED", "INVALID_REFRESH_TOKEN", "USER_NOT_FOUND":
		return "Your session expired. Please sign in again."
	case "":
		return fmt.Sprintf("Firebase request failed (%d)", code)
	default:
		return msg
	}
}
