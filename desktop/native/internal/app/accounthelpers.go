package app

import (
	"github.com/egoist/mygo/ui"

	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/m3"
	"github.com/NandiVardhan2007/Harmonix/desktop/native/internal/youtube"
)

func channelName(channel youtube.AccountChannel) string {
	if channel.Name != "" {
		return channel.Name
	}
	if channel.Handle != "" {
		return channel.Handle
	}
	return "that channel"
}

func accountChannelSelected(channel youtube.AccountChannel, hasSelectedChannel bool, current string) bool {
	if hasSelectedChannel {
		return channel.Selected
	}
	return current != "" && channel.ChannelID == current
}

func advancedIcon(open bool) *ui.SVG {
	if open {
		return m3.IconExpandLess
	}
	return m3.IconExpandMore
}
