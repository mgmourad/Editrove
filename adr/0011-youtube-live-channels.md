# 11. YouTube's live channels play in the page, in YouTube's player

## Status

Accepted — 0.9.13.

## Context

Fourteen of the newsrooms in the live catalogue publish no open HLS stream but run a
24-hour channel on YouTube. Editrove linked to those channels' official live pages, which
handed the whole screen to the YouTube app: the reader left Editrove and had to find their way
back. The Video Moments shelf, meanwhile, had been playing YouTube clips inside the app since
it was built, through YouTube's privacy-enhanced embed.

## Decision

**The same mechanism, for a live channel.** A WebView serving Editrove's own page, with a
`youtube-nocookie.com` iframe in it. Nothing else changes about the Live page: the channel
opens where the broadcaster's own picture would open — above the grid unfolded, in the
channel's own tile folded — under the same on-air light and the same close button.

**The catalogue carries the channel's id, not a video's.** `embed/live_stream?channel=UC…` is
YouTube's own address for "whatever this channel is broadcasting now", so an entry cannot go
stale between one bulletin and the next. The fourteen ids were resolved once and checked
against each channel's own feed title; they are constants, not something fetched at runtime.

**It is not Editrove's player, and the app does not pretend otherwise.** A frame has no media
session, so a channel playing in one cannot hold the lock screen, cannot appear in the
notification, cannot be measured for the spectrum, and must not go on playing out of sight.
The frame is therefore torn down the moment the Live page stops being the page in front — a
news channel playing somewhere in the back of the app with no way to reach it is worse than
silence. The page says all of this in a line under the grid rather than leaving the reader to
discover it.

**YouTube's own controls are left on.** A live channel wants a quality picker and a volume
slider; Video Moments hides them because a Short is a ten-second loop with Editrove's controls
over it, and a 24-hour news channel is not. Editrove's band sits under the picture instead.

**The stream is never taken out of YouTube.** Reading the HLS manifest out of a watch page to
feed Editrove's own player would give the lock screen and the background sound — and it is
neither sanctioned nor stable, and it breaks whenever YouTube changes. The embed is the
supported way to carry someone else's video, and it is the one used.

## Consequences

- A broadcaster that disallows embedding, or that is simply between bulletins, yields nothing.
  Both are reported in Editrove's own words, with the way out to YouTube beside them. The
  frame reports it: YouTube's `onError` through the iframe API, or no player at all after a
  fair wait.
- `webUrl` stays on every one of those channels. It is the way out when the frame has nothing,
  and the way out a reader can always take.
- The tiles' "YouTube" badge keeps its name and loses its arrow, which meant "this leaves
  Editrove" and no longer does.
- Starting a YouTube channel stops Editrove's own player first, and starting one of Editrove's
  own stops the frame. Two channels at once is nobody's intention.
