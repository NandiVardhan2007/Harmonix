package app

import (
	"testing"

	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/youtube"
)

func signedInApp(t testing.TB) *app {
	t.Helper()
	a := newTestApp(t)
	auth, err := youtube.NewCookieAuth("SAPISID=test", youtube.CookieOptions{})
	if err != nil {
		t.Fatal(err)
	}
	a.account.session = &session{client: newFakeClient(auth), cookie: "SAPISID=test"}
	return a
}
