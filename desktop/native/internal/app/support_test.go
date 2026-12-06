package app

import (
	"context"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"testing"
)

func TestSupportSubmissionPostsMessageWithoutAuth(t *testing.T) {
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost || r.URL.Path != "/api/v1/contact" {
			t.Fatalf("request = %s %s", r.Method, r.URL.Path)
		}
		if r.Header.Get("Authorization") != "" {
			t.Fatal("anonymous support submission unexpectedly used authorization")
		}
		var body map[string]string
		if err := json.NewDecoder(r.Body).Decode(&body); err != nil {
			t.Fatal(err)
		}
		if body["message"] != "Help" || body["email"] != "user@example.com" {
			t.Fatalf("body = %#v", body)
		}
		w.WriteHeader(http.StatusCreated)
	}))
	defer server.Close()
	if err := postSupport(context.Background(), server.URL, "contact", map[string]string{"email": "user@example.com", "message": "Help"}); err != nil {
		t.Fatal(err)
	}
}

func TestSupportSubmissionReportsUnavailableAPI(t *testing.T) {
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) { w.WriteHeader(http.StatusServiceUnavailable) }))
	defer server.Close()
	if err := postSupport(context.Background(), server.URL, "feedback", map[string]string{"message": "Idea"}); err == nil {
		t.Fatal("expected non-2xx API response to fail")
	}
}
