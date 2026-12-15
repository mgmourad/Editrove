# Changelog

All notable changes to Editrove for Android are documented here.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### 0.9.13.2

**Four more faces for a headline, Anton as the paper's own, and an Arabic page that opens on its right.**

- **An Arabic story opens at its right edge.** The broadsheet already set its columns right to left; the page around them still began at the left, so an Arabic story opened at its last column and was read backwards. The page now turns with the story — which only the story's own words can say, so it begins the way the app reads and turns when the text arrives.
- **The live bar stops pausing every time you come back to it.** It is an item in a scrolling feed: scrolled off and back it is built again, and the long settling pause meant for a finger leaving the strip was being served to a reader who had merely looked away. A pause belongs at the start and after a push, and nowhere else.
- **Four more headline faces: Anton, Bebas Neue, Zilla Slab and Libre Franklin.** Each is cut to the app's own optical size, so the same size setting looks the same size in any of them — the two display faces are condensed and keep a larger body, as Instrument Serif already does.
- **Anton is Editrove's own headline face now**, for anyone who has not chosen another. Newsreader keeps its place in the list, and keeps the wordmark: the paper's name is drawn from it by name and never follows this choice.
- **Arabic starts in Alexandria and Rubik** — headlines and article text — rather than in whatever the phone happens to have. The phone's own Arabic font is still there, one chip along.

### 0.9.13.1

**The nameplate fills its band, a line too long to fit reads itself out, and the light theme has something to look at.**

- **The nameplate fills the band it stands in.** 0.9.13 halved it, which was right about the room it takes and wrong about the size it is: a title set small between two heavy rules reads as a caption that has lost its picture. The band stays where it is; Editrove, Discover and Audio News are now measured to the width of it, which is what a nameplate is.
- **The page begins where the glass fade ends.** It used to start a finger's width below it, which read as a margin nobody had asked for.
- **One rule for a line that will not fit.** Given several lines and cut, text crawls upwards; given one line and cut, it now crawls sideways — the status line ("Updated just now · 2 sources offline"), the dateline, the edition in the paper's ear. An ellipsis is a promise that something was there and a refusal to say what: fair enough on a headline you can open, useless on a line that is all there is.
- **The briefing says which story it is reading, all of it.** The headline on the Audio Briefing card was cut at three lines; it crawls now, like the headline on a card.
- **The live bar turns with the headline on it.** A bar of Arabic drifts to the right, because that is the way the line is read. It used to need the whole tab to be Arabic; an Arabic story among English ones now turns the bar as it comes round, and the next English one turns it back.
- **A photograph takes two columns more readily**, and the ones after the first are set *into* a column rather than on top of it — the type runs above the picture and on below it, which is where a paper puts them. Only the lead photograph belongs at the head of the page.
- **The button in the corner goes back to the feed; the system's back goes back one story.** Following a headline from the foot of a story and then pressing the button that says "Today" gave you another article instead. The two now say different things because they mean different things.
- **The breaking sting and the Headlines Brief are a fifth quieter.** Both were mastered to within a whisker of full scale — one peaked at 0 dB — and a notification played at the top of a phone's range is where a clean recording starts to rasp. Nothing else about them changes.
- **Editorial Paper has something to look at.** It was white cards on a white page with a hairline you had to look for: nothing stood in front of anything else. The ground goes down to a warm newsprint and the cards stay white, which gives every card an edge without drawing one; the rule, the shadow and the chips come up to where they can be seen; and the three soft washes behind it all are given enough strength to tint the corners of the page.

### 0.9.13

**What else there is to read at the end of a story, the broadsheet's tools in the masthead, and the Live page joins the paper.**

- **Turning a page no longer shows two pages at once.** The sheets of a pile are held still and slid over one another, but a page of this app paints no background of its own — the leaf of newsprint is laid once, under the whole app — so for the length of every turn you could see straight through the sheet coming across to the one underneath: both nameplates at once, both sets of headlines. Each sheet now carries the paper's own colour.
- **The broadsheet's tools sit in the masthead bar.** Unfolded, the section, text size, love, share and save ran across the head of the first column, under the way back; they are across from it now, at the right of the bar, and the headline starts at the top of the page where it belongs.
- **A photograph takes a second column only if it has the pixels for it.** A newspaper gives its lead two columns because the picture is worth the room; one that has not got the resolution for it goes soft when it is blown up, and a soft photograph twice the size is worse than a sharp one half of it. The picture is measured — the file's own width, not the page's wish — and given the second column only when it can fill it.
- **Beside the feed, a story is read down rather than across.** A pane is half a screen wide, so a story set in columns came out two or three at a time and the page had to be dragged sideways every few paragraphs. The broadsheet is for the whole screen, where a page's worth is actually on it; in a split the story is set as a paper sets one but scrolls, exactly as it does folded.
- **The Newspaper nameplate is half the size.** A title across two thirds of an unfolded page is a front page's; on a page you also scroll it is a billboard, and the first story began below the fold. Discover and Audio News come down with it, and the opening animation lands on the smaller nameplate without being told — it flies to wherever the page says its nameplate is.
- **New: the fourteen YouTube channels play inside Editrove.** France 24 in four languages, Sky News, NBC News NOW, ABC News Live, euronews, NHK World-Japan, Asharq, BBC News Arabic, Al Qahera, RTVE 24 Horas: broadcasters who publish no open stream of their own but run a 24-hour channel on YouTube. Tapping one used to hand the whole screen to the YouTube app. They now play where the channel's own picture plays, through YouTube's privacy-enhanced embed — the same player the Video Moments shelf has always used, and the only sanctioned way to carry their video. The catalogue holds each channel's id rather than a video's, so the entry never goes stale between one bulletin and the next, and the panel carries the on-air light, the channel's name, full screen, a way out to YouTube and a way to close it.
  **Nothing over the picture that Editrove can take off.** Subtitles are asked for in a language that has none and the caption module is unloaded outright — repeatedly, because a live bulletin can switch its own on halfway through — along with annotations, the related videos at the end and YouTube's branding. What cannot come off is YouTube's own: the info cards a broadcaster attaches to its stream, and the notice YouTube puts under a publicly funded newsroom. Those belong to the player.
  **There is one frame, and it moves.** Full screen, back out of it, the Picture-in-Picture tile, the pill in the corner: the picture is handed from one to the next rather than built again each time, so it no longer reloads — seconds of black and buffering — every time the reader moves it. **Leaving the Live page moves it into the pill**, small but on screen and still playing, which is also the only way an embedded player may keep going: it may be shown, it may not be used to play YouTube's sound with nothing to look at. When there is nowhere on screen for it at all, it holds. **The tile carries play and pause**, which reach the player through the same bridge the page uses, and coming back out of the tile lands on what was in it rather than on whatever page the app was left on.
  It is a frame, not Editrove's own player, and the page says so: there is no media session behind it, so no lock screen, no notification and no sound once you leave the page — the frame is torn down with it, deliberately. A newsroom between bulletins, or one that does not allow its channel to be played anywhere but YouTube, is told in Editrove's own words with the door to YouTube beside it.
- **The Live page is in the Newspaper theme too.** It was a broadcast control room in every theme: studio black, a cyan signal and rounded tiles, on a reader who had set every other page in newsprint. It now takes the theme's own colours, rules and corners. The control room is unchanged in Editrove's own themes.
- **Unfolded, two channels to a row.** Four tiles across made each logo a thumbnail; a channel grid is for recognising a station at a glance.
- **Starting a channel takes you to the picture.** Unfolded the picture opens above the grid, and a channel started from halfway down left you looking at the tile you had just tapped.
- **The now-playing pill is in the corner, and it knows its job.** It sat halfway up the right-hand edge unfolded, because it was clearing a navigation pill that is only there when the phone is folded. Tapping the pill now goes back to what is playing — the Live page, at the top, on the right band — and the pill then goes, because the thing it pointed at is on the screen. The ✕ at its end still closes the stream from wherever you are.
- **A gold rule round the floating players.** The live pill, the briefing player and the story player are frosted, and a frosted pill takes its colour from whatever is behind it — over a photograph it all but disappeared. The rule reads on newsprint, on obsidian and on a picture alike, and it says the three belong together.
- **Play and pause on the Picture-in-Picture tile.** Beside the headphones button, so a stream can be held without going to the notification shade. Some phones — Samsung's among them — draw their own media controls over the tile instead of an app's, and there the system's own pause is what you get.
- **New sounds for the alerts, the breaking news and the Headlines Brief.** A channel keeps whatever sound it was made with for as long as it exists, so each is a new channel and the old one is deleted — which also clears any ringtone you had set on the old one by hand.
- **The Headlines Brief is in the Notification Hub.** Each of its deliveries, by the clock, alongside the topics, the breaking alerts and the audio briefings. It was the one thing in the app that could reach you and did not appear on the page that lists everything that can.
- **New: what else there is to read, at the end of every story.** Under "Read on …", three departments, set the way a paper sets the foot of a page — a rule, a standing head in small capitals, and the items ruled off from one another.
  - **Story Updates** — how the story has moved *since the report you are reading*: everything filed about it later, in the order it was filed, down a line of time with the clock in the margin and the newest marked. With more than one, a rule down the left ties them together — it leaves the first mark, runs behind the ones between and stops at the last — because that rule is the whole of what says these are one story moving rather than three headlines that happen to be near each other. The newsroom you are reading is included, since a follow-up of its own is still an update, and nothing filed since means no section rather than the first section again under another heading.
  - **Other Story Outlets** — the same story as other newsrooms filed it, with each one's mark and how long ago. One line per report as well as per newsroom: a wire story runs at a dozen papers under the agency's own headline, word for word, and the desk's prefix ("Analysis-", "UPDATE 2-") comes off.
  - **Related Stories** — what sits near it. Drawn first from the feeds you already have, so those carry their pictures and open in Editrove's own reader; a headline that reads as the same report rather than a neighbouring one is left to the section above.
  **A headline tapped there opens as a page of its own**, from the top, arriving over the one you were reading — not as new words under the scroll you had left behind — and it opens under the newsroom's own name and headline, which the line already knew, rather than as "Google News" while the link is unwrapped. **Back goes to the story you came from**, and only out of the reader once there is none left.
  **Pictures are fetched while you read.** A search hands over a headline, an outlet and a time, and no picture, so the first few rows ask the publisher for its own and fade it in when it arrives — three at a time, kept for as long as the app runs, and the rows are designed to read without one.
  They stand in that order because that is the order the questions come in. All three come from one search, made after the article itself is in hand so the page you asked for never waits behind it; the answer is kept, so going back to a story costs nothing. A result that shares one word of the headline is a coincidence rather than a related story, and posts on social platforms are left out — a post about a story is not a report of it.
- **"Read from Other Outlets" works on the broadsheet.** It had nothing to do there: a page set in columns has no body section to replace, because its type is measured into the page from the content it is given, so the pill changed to "Back to …" and the page did not move. The page is now re-set from the other newsroom's report — its headline, its deck, its photograph, its text in the columns — with a strip above the text naming the newsroom and offering the others.
- **The nameplate stands clear of the rule beneath it.** Editrove, Discover and Audio News sat on their own rule, which read as underlining rather than as a nameplate above a dateline; at the smaller size there was nothing between them at all.
- **One Editrove on the phone again.** 0.9.12 gave the debug build an id of its own so it could sit beside the release; two icons on a launcher is worse than the problem it solved, so a debug build replaces the real one as it did before.

### 0.9.12

**An opening of its own, the paper as a sheet you can see the edge of, and stories set like a broadsheet.**

- **New: Editrove opens with its own animation.** On the first start of each day the paper is printed — the monogram gives way to a bloom of the icon's own gradient, a rose rule shoots out from the centre, a bar of light sweeps across and leaves the wordmark behind it, and the edition and dateline arrive underneath. Every start after that gets the short version, which opens out of the fold and says how much has come in since you last looked. Then the wordmark flies up and becomes the front page's own nameplate. It plays only on a cold start from the launcher: opened from a notification, a widget or a link, the app goes straight there; a tap skips to the landing; with animations switched off there is none; and it never, at any point, waits for the network or holds the page back.
- **The opening's dateline names your edition.** The line under the rule is the day and the paper's own city — MONDAY • DEC 7 · WASHINGTON — taken from the edition the masthead already names, and with the day and month in your own language.
- **A debug build no longer has to replace the real one.** It carries its own application id, so it installs beside the release app instead of being refused for a signature mismatch — which means a change can be tried on a phone that holds real settings without first wiping them.
- **Each dune of the waveform carries a lit crest.** The bodies are soft washes and where they crossed the eye lost which shape was which. The line gives every one an edge to be read by — white in the dark theme, ink on paper.
- **Folded, a television channel opens in its own place.** It used to open in a panel above the grid, which on a two-column folded phone pushed every channel off the screen and lost your place in the list. Unfolded there is room, so that is unchanged.
- **A story opens as a page of a newspaper.** In the Newspaper theme, and on Analysis & Opinion whatever the theme, the headline leads and the photograph follows it square-cut, the way a page is made up. Unfolded the page runs sideways rather than down: the first column carries the kicker, headline, standfirst, byline and summary, and the story then runs down one column and on into the next, with the lead photograph across the head of the first two and later pictures one column wide — never wider than two, because past that a picture stops being part of the page and becomes a poster with words around it. What each column holds is measured, not guessed: the text is laid against the column's own width and the room left in it, the last line that fits is found, and the rest is carried over, which is what a compositor did by hand.
- **The Newspaper theme is a leaf of newsprint lying on a darker surface.** Every page, not only an open story: the ground shows down both long edges, the cut edge catches the light, and the page curves away as it reaches them. Only the sides — a newspaper's top and bottom are not edges you see. In daylight the curve reads as a shadow; in the dark it reads as a lamp running along it, because a grey edge on a near-black ground says nothing while a line of light on a curved sheet is read at once.
- **Pages turn like sheets in a pile.** The page you are on stays exactly where it is and the next one comes across it, laying a line of shadow along its leading edge, instead of both sliding together as one long strip. A newspaper is a stack, not a scroll.
- **A wash under the words, wherever a waveform carries them.** The figure is brightest where it is busiest, and words over it had no settled ground — the contrast under a line changed as the sound did. There is now a wash over the waveform and under the text, deepest along the foot and gone by the top, so the crests stay in the clear. On paper it is the page's own colour rather than black, and how far up it reaches depends on how tall its box is: in a bar of fifty points the crests come up through the words, so there the whole box is the bottom.
- **On paper, the words over a waveform lose their drop shadow.** It was there to hold a bright moving figure off bright type in the dark. Under dark type on a pale page it lifted nothing and only thickened the letters.
- **The clock and the system icons follow the app's theme, not the phone's.** With the phone in dark mode and Editrove set to a light one, the clock came out white on a cream page.
- **The opening never shows the black wordmark on black.** Its ground is the obsidian the system splash hands over on, the same in every theme, but it was choosing its artwork — and its rule and kicker — from the reader's theme.
- **The opening can land in the Newspaper theme.** Its nameplate never said where it sat, so the wordmark had nowhere to fly and faded in the middle of the screen.
- **The back-to-top button no longer sits on the last lines of a story.** It used to step up over the "Continue on …" card, which only moved the problem. The page keeps that corner clear instead.
- **The bottom bar's glyphs move like the rail's.** A page turning, the magnifier sweeping, the speaker beating: the side rail had them and the bar a folded phone uses did not.
- **A newsroom that turns the reader away is left alone for ten minutes, not for ever.** It used to be remembered for the life of the app, so one busy minute could make a site unreadable all day with no way back but force-stopping.
- **An Arabic topic's slideshow turns the right way.** The app's layout direction follows its own language, not the story's, so an Arabic topic inside an English app turned the wrong way and put its dots exactly where an Arabic headline begins. Handing the pager a right-to-left direction was not enough — that reverses the swipe but not the order the pages are laid in — so the stories are laid in backwards and stepped through backwards, and the next one arrives from the left. The topic's own name decides it, because an Arabic topic can carry a run of stories whose titles arrive in English. The dots sit in the corner the headline does not begin in, low enough to stand beside no line of it.

### 0.9.11

**A waveform you can see in daylight, and pills that sit where they should.**

- **The waveform shows in the light theme.** It was all but invisible there, and for a reason: the dunes are added to what is behind them, and adding a pale wash to a pale page changes almost nothing. On paper they are laid down as ink instead — deeper colours, over rather than added — so the figure reads against the page as it does against the dark.
- **A wave of the app's own, over the measured one.** The bands say how tall each dune stands; a standing wave of three components now says what its surface is doing, and that is the part the eye reads as motion. It stands rather than travels, so the figure still never slides along its own length. Measured sound alone gave a range that changed shape but looked carved.
- **It fills half of whatever it is in.** The range rests at about half the height of its card, pill or panel whatever the sound is doing, and the loud passages carry it above that. Every layer is also laid down more opaque, and the whole figure moves at about a third of the speed it was first set to.
- **The floating pills are frosted everywhere.** Unfolded, the briefing mini-player, the story mini-player and the live pill were drawn on a flat fill while the folded ones were frosted over the page behind. They all take the page's blur now.
- **The live pill no longer sits on the reader's back-to-top button.** With a story open it steps well above it, including when that button has itself lifted over the "Continue on …" card.

### 0.9.10

**The Headlines Brief, a waveform that is the sound, and the crash while a story was being read.**

- **Fixed: the app crashed when a story was being read aloud and the feed was scrolled.** While a story plays, its card leaves room at the top for the speaker disc, and the width of that room is measured from the card's own buttons. It was measured off their *visible* bounds, which shrink towards nothing as the card scrolls past the edge of the screen — and once they fell below the two points that measurement subtracts, the layout was handed a negative padding and threw. Scrolling the playing card off the top did it every time, which is also the moment the mini player appears, so the mini player looked like the culprit. The buttons' own, unclipped rectangle is now what is kept, and the room left can no longer go below zero. The gap in the card's tint is steadier for it too: it used to shrink with the card as it left the screen.
- **Photos from the lead slideshow no longer appear over other pages.** The page you are on is not the only one alive: the pager keeps its neighbours composed, so their lead slideshows went on turning, and a turning slideshow hands its photo to the shared-element layer — which draws above everything, including whatever page is actually in front. Off the settled page a feed is now held still and registers no shared photo at all. This covers the Settings case from 0.9.9.2 as well, and at its root rather than by special case.
- **New: the Headlines Brief.** A digest of the day's headlines, delivered at times you set rather than when a story happens to break. Four, eight or twelve headlines, up to four deliveries a day, each with its own clock. The card is Editrove's own: the masthead, a rule, and the headlines numbered down the page in the headline font you chose in Appearance, with the newsroom under each. It has a sound of its own, so it never sounds like a story breaking. Every headline is given as many lines as it needs and none is cut short — Android caps how tall one notification may be, so a brief of eight or twelve arrives as several cards grouped together rather than as one card with the tail missing. It is off until you turn it on, under Settings › Notifications & Refresh, and it is still local: no server, nothing sent anywhere.
- **The waveform is redrawn, and it is now a spectrum.** It was a bundle of stroked strands fanned about a centre line with a colour ramp running along them, which read as wiring. It is now a range of six dunes, each a hill of its own standing at its own place along the width, filled and never stroked, each fading from its colour at the crest to nothing at the foot. They are added rather than laid over, so where two cross the light gathers and brightens and neither hides the other — which is also why none of them needs an edge drawn round it. A bright sky blue and a bright orange join the app's pinks and indigos, because six near neighbours read as one flat wash. The range rises from a seam near the foot, tapers away at both ends and keeps to the lower half, and everything laid over it carries a drop shadow, since a bright figure that moves gives the words above it no fixed contrast to rely on.
- **And it is measured, band by band.** A live stream's samples are read on their way to the speaker, put through a Fourier transform and gathered into six logarithmic bands — bass at the left of the figure, the top end at the right — about eighty times a second. It needs no permission, records nothing and passes every sample on untouched. A story or briefing read aloud cannot be measured: Android gives an app no access to what its own text-to-speech voice puts out, and the only way to the output mix is the microphone permission, which Editrove does not take. A reading's figure is therefore modelled from the word on the air, and that is the one place in the app where the waveform is an estimate of the sound rather than the sound itself.
- **The briefing card's controls are bigger.** A larger play button, much larger skips, and the story being read set between them in a larger face that wraps, with the next-story button hard against the right edge. Folded, or in a narrow split, the skips and the headline take a line of their own beneath the button.
- **The waveform costs a quarter of what it did.** It was rebuilding its colour and a dozen paths for every strand on every frame, for each of the two or three of them that can be on screen at once — at 120 Hz that is felt in the battery and in the smoothness of a scroll. It is now drawn about thirty times a second, with its brush and paths kept and reused. It looks the same.
- **Settings › About shows the last crash report** when Android has one. Android keeps the stack trace from a crash or an ANR for a while; this reads its own, shows when it happened and offers to copy it. It needs no permission, adds no crash handler and sends nothing anywhere — it is there so a fault hit in the world can be read and fixed instead of guessed at. It is what found the crash above.
- **Unfolded:** the Audio Briefing label no longer breaks across lines in the narrowest split. The label and the card's controls share a line while there is room for both; where there is not, the controls take a line of their own and the label stays whole.

### 0.9.9.2

**The crash in a built-in topic's sources, headlines that no longer end in an ellipsis, and a stream you can keep track of.**

- **Fixed: editing a built-in topic's sources crashed the app.** The sheet's heading was given the topic's name where the wording asked for a count, and formatting it threw the moment the sheet composed. Every other place that formats a translated string has been checked for the same mistake; there were none.
- **Headlines that don't fit scroll in place.** A headline too long for its card used to be cut with an ellipsis. It now holds still long enough to read the opening, crawls up to its last line at reading pace, pauses, and glides back — in a box exactly as tall as those lines, so cards stay level. Hero, lead, headline-row, compact and Opinion cards all do it. The whole headline is still there for screen readers, and with the system animation scale off it stays cut, as before.
- **Instrument Serif and Aref Ruqaa are set a quarter larger.** Matching x-heights (0.9.9.1) is the right rule for most faces, but both of these are condensed and still read small next to the others. They are normalized to 0.539 and 0.525 rather than the shared 0.431 and 0.420, a quarter larger.
- **Audio:** the buttons on a playing story sit on a real pill — the gap left for them in the card's tint followed their bounding box, so a rectangle showed around the pill's corners. Stop now appears only while that story is being read, instead of sitting there greyed out.
- **Video Moments:** the frosted panel behind a title fades in across a soft band. The darkening already did; the blurred copy was clipped on a straight line, which is what showed.
- **Live:** a playing stream keeps a small pill in the bottom corner wherever you are in the app — the band's glyph, the station's name over a spectrum of its own, and an ✕ — clear of the navigation pill and of the reader's back-to-top button. Leaving the app with a stream on the air shrinks the window into Picture-in-Picture: the picture for TV, a card with the station's name for radio.
- **Settings:** photos from the feed's lead slideshow could appear over the Settings page, which carried on turning behind it. The slideshow is held while Settings covers the feed, and the feed's shared photos are no longer handed to the transition layer that draws above it.
- **Live, after a first pass on the phone:** leaving the Live page no longer stops a TV stream — the corner pill exists so a stream can be left running. A station's own button pauses and resumes it instead of starting it over. The pill's backing is a real spectrum: bands from low to high, each moving at its own rate, rolling off toward the top end. The Picture-in-Picture tile carries a headphones button that puts the window away and leaves the sound playing.
- **One thing holds the air at a time:** reading a story aloud closes a live stream, and starting a stream stops a story being read. The two pills can no longer appear together.
- **One waveform, and it is the sound.** Every meter in the app — the briefing card, the floating player, the story mini-player, the reader's Listen card, the Live page's on-air panel and the corner pill — is now one drawing: a bundle of strands tracing a travelling wave, fanning apart at the crests and pinching together where it crosses the line, cool at one end and warm at the other. It fills whatever it belongs to, behind the words, instead of sitting beside them as a strip of bars. Its swell is measured, not invented: a live stream is read off the samples on their way to the speaker (no microphone permission, nothing recorded or kept), and a reading follows the energy of the word being spoken, which is as close as Android lets an app get to its own text-to-speech output.
- **Audio:** the speaker disc on a playing card sits on the same line as that card's buttons and is as tall as their pill — a true circle in Editrove, squared off in Newspaper.
- **Folded:** back-to-top no longer sits on top of "Continue on …" at the foot of an article; it steps above the card and settles back once the card scrolls away.

### 0.9.9.1

**Audio that sounds like a bulletin, fonts that read alike, and Arabic done properly.**

- **Audio v2:** the briefing reads the same way every time (no phrase changes with the clock; a replay within three hours reuses the same script), with transitions that follow how stories connect (breaking, related, a new section, local or international, the last story) and often just a pause. The four presenters now differ in their openings, credits, sign-offs and pace. Arabic is written as Arabic, not translated, with counts spoken in words and correct grammar («اثنا عشر عنواناً»). A new Briefing language setting (Automatic keeps the old behaviour); each story is read in its own language's voice, with separate English and Arabic voices. The speaker button and the reader's card ("Listen to this article", with pause, resume and background play) share one narrator, and say "As reported by …" when the text came from another outlet.
- **Custom topics read their sources fairly:** Google News matches a search against outlets' names, so a topic called «الشرق الأوسط» came back 91 of 100 stories from the newspaper of that name. A search no longer counts an outlet just for its name, no outlet fills more than a fifth of it, and the topic's own sources get more room, alternating one for one with the search. An Arabic topic keeps to Arabic headlines from the search too.
- **Newspaper photos:** stories without a photo in their feed (every Google News result) now get their page's own photo, as in the Editrove theme; when a site turns every reader app away, the outlet's logo is set on newsprint instead of leaving a gap.
- **Articles read from the right story:** on pages that carry several whole stories one after another (Asharq Al-Awsat), the reader takes the text under the page's own headline, not the longest story on the page. Features whose opening doesn't repeat the headline are no longer turned away as "off-topic".
- **Video Moments:** Arabic titles sit on the right with the channel under them, and a source like CNN بالعربية no longer brings in English CNN's videos (an Arabic tab keeps to Arabic channels).
- **Video Moments titles stay readable:** a frosted panel (the thumbnail blurred and darkened) sits behind each title and channel, so subtitles burned into the video no longer tangle with them.
- **Live bar:** an all-Arabic tab gets its own Arabic live bar, drifting to the right; a tab that mixes Arabic and English keeps the English bar, drifting left.
- **Fonts read at the same size:** a font's size number says little about how big it looks (one font's 12 can look like another's 20). Every font in the app is now set to the same optical size, as the usual type rule (matching x-heights) asks: headline fonts to Newsreader's, text fonts to Inter's, Arabic fonts to one body height. Playfair Display and Instrument Serif read smaller than before, EB Garamond, Lato, Literata and Aleo larger; Editrove's own fonts are unchanged.
- **Arabic/RTL Fonts** (Settings › Appearance; the font section above is now English/LTR Fonts): headlines in Alexandria, Cairo, Amiri, Readex Pro, Lalezar or Aref Ruqaa; article text in IBM Plex Sans Arabic, Lateef, Markazi Text, Rubik or Noto Naskh Arabic. Arabic letters take the Arabic font and Latin letters the English one, glyph by glyph, even inside one headline. The phone's own Arabic font stays the default (Android 10 or later needed for the others).
- **Side rail:** the split/Full view button is always lit, and every glyph has its own motion when chosen or toggled: a page turning (Today), a searching sweep (Discover), beats (Audio), a TV switching on (Live), a dropping quote mark (Opinion), a falling ribbon (Saved), the layout turning, the gear turning, the theme spinning in.

### 0.9.9

**The movable split.** Unfolded, the divider between the news and the story can be dragged to give either more room (the most-asked-for change after launch).

- **Drag the divider**, a floating glass pill: it settles at ⅓, ½ or ⅔, or on the hinge where the phone reports one. Each mark has its own feel: a light tick at a third, a firmer click at half, a soft thud on the hinge. The pill stretches with the speed of your drag, resists as you pull it toward an edge, and lands with a little bounce. While it moves, both sides go to haze with the masthead on one and the story's headline on the other, and rows of softly pulsing detents pop in above and below the middle where it can settle (the one it would land on swells and names itself).
- **Drag it to an edge for Full view** (a double knock tells you letting go will switch). In Full view, a thin grip at the screen's edge taps or drags back to the split, where you left it.
- **Tap the pill** for a tray of glyphs that stretches out of it: swap the news and the story, turn the split (side by side or stacked), half and half, or Full view. TalkBack can do all of it from the divider's actions.
- **Split direction** (Settings › Appearance): Automatic, Side by side, or Stacked (news above, story below). Automatic stacks only on a clearly tall screen. The position is remembered for each direction, and kept in Backup & Restore.
- **The news follows its width:** headline rows with a small photo when narrow, two columns as before, three or four when wide.
- **What's new, shown:** unfolded, the update opens with a short slideshow of the movable split, with screenshots; if the phone was folded, it shows the first time you switch between split and Full view.
- **Split ↔ Full view, animated:** going to Full view, the news widens over the story and the wide canvas settles in; coming back, the divider springs out from the edge to where you left it.
- **Smooth at 120 Hz:** the frosted-glass blurs (status bar, bottom fade, floating glass) are now worked out at a third of the screen's resolution. On the Fold's inner screen they had cost the GPU 10–16 ms a frame, more than a 120 Hz frame allows, so scrolling dropped frames; it now takes about 5–6 ms and keeps up.
- **Alerts in your languages only:** real-time breaking alerts no longer watch newsrooms writing in languages you don't read (EL PAÍS, Le Monde, DER SPIEGEL… for an English reader), and breaking and topic alerts skip headlines clearly in another language. Your languages are English, Editrove's, your edition's and your topics'.
- **Swing icon:** a bolder, brighter ET with a soft glow, and EDITROVE sized to sit inside the icon's border on Samsung phones.

### 0.9.8.1

**Topics own their sources.** A source now records the topics it feeds, and every screen reads that one link: a topic's page lists its sources, the Sources page groups sources by topic, and a source's card shows its topics. Topics' old source lists move over automatically.

- **New topic page:** name; how it finds news (Keywords, My Sources, or Both); keywords as chips (Enter, comma or the Arabic comma ،); the topic's own sources, added by search, from suggestions, or with Browse by Country; a live preview of headlines; one Save. Editing a topic shows every source that feeds it.
- **Arabic topics** search an Arabic Google News edition, so suggestions and stories come in Arabic; topic ids work in any script.
- **Browse by Country:** one row per outlet (no repeats), labelled Newspaper, News site, TV channel or News agency, with the sections it covers; bundled lists of the main media of Egypt, Saudi Arabia, Lebanon, the UAE and the Arab world, merged with a week of Google News. An Arabic topic opens it on the Arab world.
- **Sources page:** By Topic (each topic a section, with Also in…) or All Sources; tap a source to set its topics. Add a Source picks topics first, and outlets picked by country go in with them.
- **Video Moments follow each tab:** its own sources' YouTube channels, in its language; a custom topic's other videos are kept to its name and keywords. Fifteen Arabic news channels added (Al Jazeera, Al Arabiya, Al Hadath, Sky News Arabia, BBC Arabic, CNN Arabic and more).
- **App icons:** the lettering fills the icon and stands out more; Rose is renamed Swing, its background running from magenta through purple to indigo (both sides of the aisle, and the purple middle).

### 0.9.7

- Audio News: a story you tap keeps reading with the screen off or while you use another app. A media notification puts the headline, play/pause and stop on the lock screen and in the notification shade, and unplugging headphones pauses it.
- Bolder Text: Instrument Serif, which comes in a single weight, now has three real levels. Its outlines are thickened at three strengths by `tools/fonts/embolden.py` (FreeType-style emboldening) and bundled as renamed fonts, as the SIL Open Font License asks of modified versions.
- The Daily Brief home-screen widget draws its headline and text in the fonts chosen in Settings › Appearance, with Bolder Text, and redraws when they change. (Top Stories and Topic of Choice are drawn by the launcher, which can only use the phone's own serif and sans.)
- Newspaper theme: Video Moments and For You are ruled boxes like the rest of the page (heavy rule on top, hairlines round, no tint).
- Audio News: while a story plays, its section label (or category pill) moves aside so the speaker sign never covers it. The story mini player is frosted like the briefing's, and its stop square is now an ✕ that closes it.
- New Editrove logo (the owner's lettering, page leaves for the E's arm and the T's bar) replaces the typeset wordmark on the front page in both themes: cream on the dark schemes, the same drawing in ink on the light ones; a fixed size, never affected by font or text-size choices. Unfolded Newspaper sets it as the nameplate.
- New app icons: Rose (the default), Black and Cream, rebuilt as adaptive icons (the tile as the background, the lettering centred in the safe zone, themed monochrome for Android 13+). Settings › Appearance › App Icon picks one, or Auto: Black while the phone is in dark mode, Cream in light. The icon switches when Editrove goes to the background.

### 0.9.6.1

- Reader (folded): the paper behind the top controls now runs all the way down behind them, so the article text no longer shows through.
- Reader: once you scroll past the summary, a back-to-top button appears at the bottom right; a tap glides the article back to the top (folded, split view and Full view).
- Full view (unfolded): the meta bar's text size, love, share and save buttons scroll up with the page and then stay pinned in the top bar, on the same line as Back, over solid paper.
- Audio News: the play / pause flash and the loading spinner sit on square plates. While a story plays, its love, save, stop and open buttons sit on a dark, semi-transparent pill in front of the overlay, like the speaker label, so they're clearly still usable.

### 0.9.6

**The Newspaper theme.** Settings › Appearance › Theme now offers two looks: **Editrove** (Black Glass / Editorial Paper) and **Newspaper** (Newspaper Dark / Newspaper Light). Newspaper sets every page the way Analysis & Opinion is set: a front-page nameplate between heavy rules (spanning the page when unfolded), a dateline strip, a section index for topics, and the stories made up in ruled square boxes: a lead with a drop cap, pairs, threes, photo features and pull-quotes. Corners are square throughout, the bottom bar (folded) and the side rail (unfolded) are the paper itself, and nothing glows.

<img src="https://raw.githubusercontent.com/mgmourad/Editrove/master/docs/changelog/0.9.6/newspaper-unfolded.webp" width="420" alt="Newspaper Dark, unfolded"> <img src="https://raw.githubusercontent.com/mgmourad/Editrove/master/docs/changelog/0.9.6/newspaper-folded.webp" width="180" alt="Newspaper Dark, folded"> <img src="https://raw.githubusercontent.com/mgmourad/Editrove/master/docs/changelog/0.9.6/newspaper-light.webp" width="420" alt="Newspaper Light, unfolded">

**Fonts.** Settings › Appearance › Fonts: a **Primary Font** for headlines (Newsreader, Instrument Serif, Fraunces, Playfair Display, EB Garamond) and a **Secondary Font** for article text and the rest of the app (Inter, Literata, Domine, Merriweather, Lato, Aleo, Geist). Each choice is shown in its own type with a live sample; the JetBrains Mono labels never change. All fonts are bundled (SIL Open Font License, see `licenses/fonts/`); nothing is downloaded.

**Bolder Text** (under Fonts): one switch sets both fonts heavier, at three levels (Bold, Bolder, Boldest), for easier reading. The mono labels stay as they are.

<img src="https://raw.githubusercontent.com/mgmourad/Editrove/master/docs/changelog/0.9.6/appearance.webp" width="420" alt="Appearance: theme cards and font pickers">

**Audio News: hear any story.** The Audio page is now a page to listen to, not just the briefing:

1. **Tap a story to hear it.** A play sign flashes on the card and the story is read in your briefing voice and speed.
2. **While it loads** a spinner turns in the middle of the card. Behind a paywall, the same story is read from another outlet, and the narrator says whose reporting it is.
3. **Follow along.** The card lights up in the theme's colour and fills a shade deeper as it's read; a smooth waveform moves with the voice, word by word (timed from the speech engine, no microphone); a speaker sits in its corner.
4. **Tap again to pause** (a pause sign flashes), and again to carry on from the same sentence. Beside save and love: **Stop** ends it, **Open** shows the full article.
5. **Scroll on** and a mini player follows you: play/pause, progress, stop.

These steps show as a short guide with screenshots the first time you open the Audio page.

<img src="https://raw.githubusercontent.com/mgmourad/Editrove/master/docs/changelog/0.9.6/audio-tap.webp" width="180" alt="Tap: a play sign flashes"> <img src="https://raw.githubusercontent.com/mgmourad/Editrove/master/docs/changelog/0.9.6/audio-loading.webp" width="180" alt="Loading spinner"> <img src="https://raw.githubusercontent.com/mgmourad/Editrove/master/docs/changelog/0.9.6/audio-playing.webp" width="180" alt="Playing: tint, progress and waveform"> <img src="https://raw.githubusercontent.com/mgmourad/Editrove/master/docs/changelog/0.9.6/audio-pause.webp" width="180" alt="Pause sign"> <img src="https://raw.githubusercontent.com/mgmourad/Editrove/master/docs/changelog/0.9.6/audio-mini.webp" width="180" alt="Mini player">

**Page names.** Discover, Audio News and Saved Stories carry their own name in the masthead and a line about what each holds, instead of the edition's city.

<img src="https://raw.githubusercontent.com/mgmourad/Editrove/master/docs/changelog/0.9.6/saved-title.webp" width="180" alt="Saved Stories masthead">

**Videos.** Folded, the picture sits right under the back arrow; unfolded, it starts higher and fills the height. The empty space around it shows a soft, dimmed haze of the video itself instead of black bars.

<img src="https://raw.githubusercontent.com/mgmourad/Editrove/master/docs/changelog/0.9.6/video-haze.webp" width="420" alt="Video player with haze, unfolded">

### 0.9.5.1

- Analysis & Opinion › Following: posts from followed accounts are laid out in ruled newspaper boxes (two or three across, column rules, newsprint photos, squared link boxes) instead of rounded app cards, so the whole page reads as one newspaper.

### 0.9.5

- Analysis & Opinion is laid out like a newspaper: a masthead with dateline, a section strip, and ruled square boxes (a lead column with a drop cap beside a side column, three columns across, a photo feature, pull-quote boxes), newsprint-toned photos, sharp (the publisher's full-size photo when the feed only has a thumbnail).
- Audio briefing: a refresh button stops a playing or paused briefing, fetches the latest stories and says what changed; it never starts playing by itself.
- Unfolded: a card beside a wide card is as tall as it, so rows end level.
- Topics: dragging to reorder glides; neighbours slide out of the way and the row settles into place. "Edit Sources" no longer cut off.
- Opinion page: always opens with the lead column; two-across briefs; short columns run on with the article's own text so no box is left half-empty. Page photos skip publisher-branded share cards (The Guardian's banner) for the clean photo.
- Every reset (topics, sources, paywall rules, everything) asks first in a warning popup.
- Topics: drag to reorder fixed — the order changes on screen as you drag (one row at a time, neighbours slide aside) and is saved once on release, instead of a save per step that made rows jump, overlap and flicker.
- Opinion columns never leave a box half-empty: a short column runs on with several paragraphs of the article (read through archives when the site has a paywall), or, until that arrives or when the site can't be read, a "More from …" index of other headlines that fits the space exactly.
- Settings buttons: the "(!)" text links are proper outlined buttons; Pause Alerts' "Paused until" line lays out on one row; Reset Everything is a red Danger Zone button with a warning popup.

### 0.9.4.1

- What's new shows the running version's own notes (0.9.4 showed 0.9.2's).
- Headlines on Bento cards fit their box: set as large as fits (14.5–21sp regular, up to 30sp wide), so short headlines fill the space and long ones show in full. The badge on the lead and split-view cards sits flush right; the lead card's buttons sit lower, leaving room for long outlet names.

### 0.9.4 beta 112626

- Alerts: one memory for every alert (the same story never alerts twice in 48 hours, from any
  outlet), alerts arrive one at a time, in-app sound switches, quiet hours and pause, and a
  Notification Hub to set every alert On, Silent or Off.
- Today: the lead is a slideshow of the top four stories; Video Moments (news Shorts, a week
  back, from 52 outlets including your own sources) with a full-screen player; For You,
  picked on the phone from the stories you love.
- A feature tour with screenshots, after setup and once after updating; replay it from the User Guide.
- Sources: add a feed to any section by address or by searching online, remove feeds in edit
  mode, and edit the sources of built-in topics.
- Feeds heal themselves: a feed that moves is found again on its site and remembered.
- Fixes: the refresh band no longer sticks after automatic updates; CBC feeds load again;
  badges no longer truncate on lead cards; captions off in videos.

### Changed (0.9.3 beta 112426)

- Every story's photo develops in, cached or not, and so does the publisher's logo when a
  story has no photo.
- Stories from sites that turn the reader away (Reuters and others) open anyway: the reader
  finds the same story at other newsrooms and says whose report it is.
- Closing a story lets the page free-fall back into the feed; its card takes the landing.
- Article text settles in as you scroll down to it, with a soft ink wipe.
- Live: channel thumbnails show the broadcaster's own large brand art under a half-dark
  veil, with a LIVE STREAM sticker and the play mark in a dark rounded box.

### Fixed (0.9.2.1)

- Article photos are sharp: the full-page reader no longer stretches the feed's small
  thumbnail; it uses the publisher's large photo or the page's own (BBC at 1536 px).
- Every article leads with its main photo at the top, including stories that had no
  photo in the feed.
- The headline sets smoothly and the article cascades in, section by section.
- "New since" stories show as a compact 2 × 2 grid of headlines with a "Show more" cue.

### Added

- Loading motion, the Editrove way (ADR-0007):
  - Pull to refresh opens a band above the masthead. A hairline rule grows
    from the centre and the wordmark inks slightly heavier as you pull. At the
    ready line the rule turns solid rose and the phone ticks.
  - While refreshing, a glint runs along the rule and a one-line wire lists
    each source as it actually answers (with its response time), plus a live
    count. Sources that didn't respond show in amber.
  - When it lands, "18 min ago" rolls to "just now". Stories that are really
    new appear under an "N new since …" divider.
  - Opening a story:
    - The photo grows into the page while the feed sinks behind it.
    - The photo develops from its thumbnail.
    - The headline sets word by word on Newsreader's weight and optical-size
      axes.
    - Key points are written letter by letter in rose, with the real time the
      summary took on the phone.
    - Paragraphs reveal from the top down.
    - A comet runs along the top while loading, then becomes the
      reading-progress line.
  - Respects the system animation scale, TalkBack and right-to-left.

- First-run setup: pick your edition (your location or a typed city), topics
  (including up to three of your own), the sources you trust, and who reads your
  audio briefing and when. Each choice is drawn live as a network graph. It saves
  everything in one go, Skip keeps today's defaults, and it can be run again from
  Settings › Backup. Works folded and unfolded, in book and table-top posture,
  with TalkBack, with animations off, and in all five languages. Existing users
  and imported settings never see it (ADR-0006).

- Project documentation set: `SPEC.md`, `CLAUDE.md`, `ARCHITECTURE.md`,
  `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, `SECURITY.md`, ADRs, and the design
  document.
- Design decisions locked: native Kotlin + Jetpack Compose, local-first
  notifications (per-topic opt-in), snapshot JSON backend + native RSS for
  custom feeds, and a US/International default edition.

## [0.1.0] - 2026-11-15

### Added

- Initial planning and specification for the Editrove Android rebuild (no
  application code yet).
