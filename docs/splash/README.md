# The opening animation, recorded

What is here, and on what. See [ADR 0007](../../adr/0007-opening-animation.md) for the design.

## On a real phone — Galaxy Z Fold (SM-F976U), Android 16, folded

The cover screen, captured off the display itself (`screenrecord --display-id`), so these are
the frames the panel was given.

| File | What |
|---|---|
| `press-folded-1x.mp4` | The press, at speed. The first start of a day. |
| `press-folded-5x.mp4` | The press at animator scale 5, for checking frame by frame. |
| `press-folded-frames.png` | Every half second of the above. |
| `fold-folded-1x.mp4` | The fold opening, at speed. Every start after the first. |
| `fold-folded-5x.mp4` | The same at scale 5. |
| `fold-folded-frames.png` | Every third of a second of the above. |

The long still of the icon at the head of each take is the **system** splash, not ours: these
are cold starts of the debug build, which is unminified and takes about two seconds to reach
its first frame. The release build reaches it in about 230 ms (below), and our own animation
begins the frame after the system's last one either way.

In `fold-folded-5x.mp4` the picture is briefly squeezed into a horizontal band part way
through. That is `screenrecord` re-fitting after the display changed mode, not something the
phone showed: the same moment is clean in the 1x take and in the stills.

## On an emulator — unfolded

`emulator-press-unfolded-3x.mp4`, `emulator-fold-unfolded-3x.mp4` and their frame sheets. The
unfolded layout has not been recorded on the real foldable yet; it needs the phone open.

## Numbers

Release build, Galaxy Z Fold, cold start from the launcher, animations at 1x:

- **Time to first frame**: 234 / 195 / 276 ms over three cold starts (`am start -W`).
- **Across the opening and the landing** (`dumpsys gfxinfo`, 397 frames, 120 Hz panel, so an
  8.3 ms budget): 3.5% janky. p50 7 ms, p90 11 ms, p95 18 ms, p99 81 ms. The handful of frames
  over 40 ms are the first of the cold start — class loading and the first text layout — and
  they fall before the animation has anything moving.

**Not measured: a low-end device.** There isn't one here. The emulator was tried as a stand-in
and gave 9.7 s to first frame — that is the emulator and an unminified debug build under a
Gradle load, not a phone, and reporting it as a low-end figure would be worthless. The thing
that would actually matter on slow hardware is covered by design rather than by measurement:
the animation is drawn over a Home that is already composing, it never gates content, and its
length is fixed, so a slow start shows the system splash for longer and then the same
animation — it cannot delay the page.
