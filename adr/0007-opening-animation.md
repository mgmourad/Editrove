# 7. The opening animation

Date: 2026-12-07

## Status

Accepted.

## Context

Editrove opened on a bare system splash and then the front page. The paper has a strong
identity — the masthead, the rose rule, the dateline — and none of it was used at the one
moment every reader sees.

An opening animation is also the easiest thing in an app to get wrong. It can delay content,
play when the reader asked for something specific, repeat itself until it is tiresome, or
land badly on the page it hands over to.

## Decision

**Two openings, chosen by the clock.** The full press — the paper being printed — plays on
the first cold start of each local day. Any other cold start gets the quick fold. A warm
start plays nothing. So the long one is seen once a day at most, and the common case is
short.

**Nothing at all when the reader asked for something.** Opened from a notification, a widget,
a briefing or a link, the app goes straight there. Setup and the feature tour come first when
they are due. With the system animation scale at zero there is no custom animation.

**It never waits.** The length is fixed — about 2.8 s and 1.55 s. Nothing in it depends on the
network, and the real front page is composed underneath from the first frame, so content is
never held back. A tap anywhere jumps to the landing.

**Handed off from the system splash, not started beside it.** `installSplashScreen` is called
before `super.onCreate`, and the exit listener reads the real rectangle of the system's icon
from `SplashScreenViewProvider.iconView` rather than guessing it. The animation's first frame
puts its own monogram exactly there, on the same obsidian the theme already declares. Below
API 31 there is no system splash and the same frame simply opens the animation.

**The landing is to the page's own nameplate.** On Today that nameplate is the logo artwork,
so the figure flying in and the page's own are the same picture and meet exactly. The page is
kept covered until the flying wordmark has faded, because the one thing that cannot happen is
two nameplates on screen at once, out of register.

## Consequences

- One new dependency, `androidx.core:core-splashscreen`.
- The version choice and the "new since" count are pure functions in `domain`, where they are
  unit-tested; everything else is drawing.
- "N new since" is honest or absent: the count comes from comparing the cached headlines with
  the ones kept from the last visit, and when there is nothing to compare against the splash
  shows the dateline instead. It never shows an estimate.
- The animation reads one clock in the layer and draw phases, so no frame of it costs a
  recomposition. The monogram and the wordmark are layers rather than canvas drawings because
  they need what only a layer gives: a camera, for the fold's hinge, and a blur.
- The hand-off is guarded. `SplashScreenViewProvider.iconView` throws on devices where the
  system splash has no icon view, and a throw on that path would leave the system splash on
  screen for good. It is wrapped, `remove()` is in a `finally`, and the animation falls back
  to the size and place the system would have used.
- The dateline is the day and the edition's city, read in `onCreate` from settings already in
  memory. It is the one piece of real data the full version shows, and like the count it never
  waits: there is always a date, and the city falls away when there is none.
- Testing a release build on a phone that holds real settings used to be impossible — a debug
  build cannot be installed over a release one, and uninstalling takes the settings with it.
  The debug build type now carries its own application id, so the two live side by side. This
  is why the verification below could be done on a real phone at all.
