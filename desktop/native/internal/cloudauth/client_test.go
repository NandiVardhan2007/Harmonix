package cloudauth

import (
	"context"
	"encoding/json"
	"errors"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
)

func TestMaskResetEmail(t *testing.T) {
	cases := []struct {
		in   string
		want string
	}{
		{"nandivardhan.dev@gmail.com", "****.dev@gmail.com"},
		{"alex@gmail.com", "alex@gmail.com"},
		{"john.doe@example.com", "****.doe@example.com"},
		{"", "your email"},
	}
	for _, tc := range cases {
		if got := MaskResetEmail(tc.in); got != tc.want {
			t.Errorf("MaskResetEmail(%q) = %q, want %q", tc.in, got, tc.want)
		}
	}
}

func TestExtractIDToken(t *testing.T) {
	tok, err := ExtractIDToken("https://harmonix-e51fd.firebaseapp.com/__/auth/handler#id_token=jwt.123.abc&token_type=Bearer")
	if err != nil || tok != "jwt.123.abc" {
		t.Fatalf("ExtractIDToken = %q, %v", tok, err)
	}
	if _, err := ExtractIDToken("https://harmonix-e51fd.firebaseapp.com/__/auth/handler#error=access_denied"); err == nil {
		t.Fatal("expected error for access_denied")
	}
}

func TestAuthAndLibraryRoundTrip(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		switch {
		case strings.HasPrefix(r.URL.Path, "/v1/accounts:signUp"):
			_, _ = w.Write([]byte(`{"idToken":"tok-1","refreshToken":"ref-1","localId":"uid-1","email":"u@gmail.com","expiresIn":"3600"}`))
		case strings.HasPrefix(r.URL.Path, "/v1/accounts:signInWithIdp"):
			_, _ = w.Write([]byte(`{"idToken":"tok-g","refreshToken":"ref-g","localId":"uid-g","email":"g@gmail.com","fullName":"Google User","expiresIn":"3600"}`))
		case r.URL.Path == "/api/v1/auth/otp/send":
			_, _ = w.Write([]byte(`{"ok":true,"sent":true}`))
		case r.URL.Path == "/api/v1/auth/otp/verify":
			_, _ = w.Write([]byte(`{"ok":true,"verified":true}`))
		case r.URL.Path == "/api/v1/auth/password-reset/send":
			_, _ = w.Write([]byte(`{"ok":true,"sent":true}`))
		case r.URL.Path == "/api/v1/auth/password-reset/confirm":
			_, _ = w.Write([]byte(`{"ok":true,"updated":true}`))
		case r.URL.Path == "/api/v1/library" && r.Method == http.MethodGet:
			_, _ = w.Write([]byte(`{"updatedAt":0,"revision":0,"doc":null}`))
		case r.URL.Path == "/api/v1/library" && r.Method == http.MethodPut:
			var body struct {
				BaseRevision int64    `json:"baseRevision"`
				Doc          Document `json:"doc"`
			}
			_ = json.NewDecoder(r.Body).Decode(&body)
			if body.BaseRevision == 99 {
				w.WriteHeader(http.StatusConflict)
				_, _ = w.Write([]byte(`{"error":"revision_conflict","revision":100}`))
				return
			}
			_, _ = w.Write([]byte(`{"updatedAt":123,"revision":456}`))
		default:
			w.WriteHeader(http.StatusNotFound)
		}
	}))
	defer srv.Close()

	c := &Client{
		FirebaseAPIKey:  "test-key",
		GoogleClientID:  "client-id",
		BackendURL:      srv.URL,
		FirebaseBase:    srv.URL,
		SecureTokenBase: srv.URL,
		HTTP:            srv.Client(),
	}
	ctx := context.Background()

	sess, err := c.SignUp(ctx, "Tester", "u@gmail.com", "secret123")
	if err != nil || sess.User.UID != "uid-1" || sess.User.DisplayName != "Tester" {
		t.Fatalf("SignUp = %+v, %v", sess, err)
	}
	if err := c.VerifySignupOTP(ctx, "u@gmail.com", "123456"); err != nil {
		t.Fatalf("VerifySignupOTP: %v", err)
	}
	if err := c.RequestPasswordReset(ctx, "u@gmail.com"); err != nil {
		t.Fatalf("RequestPasswordReset: %v", err)
	}
	if err := c.ConfirmPasswordReset(ctx, "u@gmail.com", "654321", "newsecret123"); err != nil {
		t.Fatalf("ConfirmPasswordReset: %v", err)
	}
	gsess, err := c.SignInWithGoogleIDToken(ctx, "google-id-token")
	if err != nil || gsess.User.UID != "uid-g" {
		t.Fatalf("SignInWithGoogleIDToken = %+v, %v", gsess, err)
	}

	snap, err := c.GetLibrary(ctx, sess.AccessToken)
	if err != nil || snap.HasDoc || snap.Revision != 0 {
		t.Fatalf("GetLibrary null doc = %+v, %v", snap, err)
	}
	rev, err := c.PutLibrary(ctx, sess.AccessToken, 0, EmptyDocument())
	if err != nil || rev != 456 {
		t.Fatalf("PutLibrary = %d, %v", rev, err)
	}
	_, err = c.PutLibrary(ctx, sess.AccessToken, 99, EmptyDocument())
	var cerr *ConflictError
	if !errors.As(err, &cerr) || cerr.CurrentRevision != 100 {
		t.Fatalf("expected ConflictError(100), got %v", err)
	}
}
