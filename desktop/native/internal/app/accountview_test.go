package app

import (
	"testing"

	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/youtube"
)

func TestAccountChannelSelection(t *testing.T) {
	tests := []struct {
		name               string
		channels           []youtube.AccountChannel
		hasSelectedChannel bool
		current            string
		want               []bool
	}{
		{
			name: "YouTube marks the selected channel when channel IDs are missing",
			channels: []youtube.AccountChannel{
				{Name: "Personal", Selected: true},
				{Name: "Brand"},
				{Name: "Music"},
			},
			hasSelectedChannel: true,
			want:               []bool{true, false, false},
		},
		{
			name: "unknown empty channel IDs do not select every channel",
			channels: []youtube.AccountChannel{
				{Name: "Personal"},
				{Name: "Brand"},
			},
			want: []bool{false, false},
		},
		{
			name: "a known channel ID is the fallback when YouTube omits its selection",
			channels: []youtube.AccountChannel{
				{Name: "Personal", ChannelID: "UC-personal"},
				{Name: "Brand", ChannelID: "UC-brand"},
			},
			current: "UC-brand",
			want:    []bool{false, true},
		},
	}

	for _, test := range tests {
		t.Run(test.name, func(t *testing.T) {
			for i, channel := range test.channels {
				if got := accountChannelSelected(channel, test.hasSelectedChannel, test.current); got != test.want[i] {
					t.Errorf("channel %q selected = %t, want %t", channel.Name, got, test.want[i])
				}
			}
		})
	}
}
