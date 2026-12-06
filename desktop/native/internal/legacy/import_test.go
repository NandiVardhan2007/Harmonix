package legacy

import (
	"github.com/syndtr/goleveldb/leveldb"
	"path/filepath"
	"testing"
)

func TestReadPreviousDesktopLibrary(t *testing.T) {
	db, err := leveldb.OpenFile(filepath.Join(t.TempDir(), "leveldb"), nil)
	if err != nil {
		t.Fatal(err)
	}
	defer db.Close()
	prefix := "_http://localhost:42800\x00\x01harmonix_"
	for key, value := range map[string]string{"liked_songs": `[{"id":"yt_song","title":"Song","source":"youtube"}]`, "settings": `{"autoplay":false,"groqKey":"ignored"}`} {
		if err = db.Put([]byte(prefix+key), append([]byte{1}, value...), nil); err != nil {
			t.Fatal(err)
		}
	}
	result, found, err := readOrigin(db, "http://localhost:42800")
	if err != nil || !found || len(result.Lists) != 1 || result.Lists[0].Tracks[0].VideoID != "song" || result.Settings.Autoplay == nil || *result.Settings.Autoplay {
		t.Fatalf("unexpected import: %+v, %v", result, err)
	}
}
