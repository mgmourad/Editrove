// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.splash

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import news.openwire.R
import news.openwire.domain.motion.SplashChoice
import news.openwire.i18n.tr
import news.openwire.ui.home.LOGO_ASPECT
import news.openwire.ui.home.MastheadPerch
import news.openwire.ui.theme.Glass
import kotlin.math.floor
import kotlin.math.min

/* ---- timing -------------------------------------------------------------------------------- */

private object Press {
    const val HANDOFF_END = 450
    const val RULE_START = 450
    const val REVEAL = 820
    const val KICKER_START = 1_350
    const val DATELINE_START = 1_530
    const val STREAK_START = 1_350
    const val STREAK = 850
    const val LAND_START = 2_150
    const val TOTAL = 2_800
}

private object Fold {
    const val CREASE_START = 100
    const val CREASE_END = 400
    const val PART_START = 220
    const val PART_END = 480
    const val UNFOLD_START = 400
    const val UNFOLD_END = 840
    const val BOTTOM_LAG = 20
    const val RULE_START = 520
    const val RULE_END = 900
    const val NEWS_START = 560
    const val STREAK_START = 620
    const val STREAK = 420
    const val LAND_START = 1_050
    const val TOTAL = 1_550
}

/* ---- the overlay ----------------------------------------------------------------------------- */

/**
 * Editrove's opening: the paper being printed, or the fold opening.
 *
 * It draws over the real front page, which lays itself out underneath from the very first
 * frame — the animation never holds content back and never waits for the network. Its length
 * is fixed, a tap anywhere jumps to the landing, and when it ends it takes itself off the
 * screen rather than leaving a transparent layer behind.
 *
 * The figure is a handful of layers whose transforms are read in the layer and draw phases
 * from one clock, so no frame of it costs a recomposition. The monogram and the wordmark are
 * layers rather than canvas drawings because they need what only a layer gives: a camera for
 * the fold's hinge, and a blur for the hand-offs.
 */
/** How a test finds the overlay; the masthead underneath is also named "Editrove". */
const val TAG: String = "splash-overlay"

@Composable
fun SplashOverlay(kind: SplashChoice.Kind, onFinished: () -> Unit) {
    if (kind == SplashChoice.Kind.NONE) return
    val press = kind == SplashChoice.Kind.PRESS
    val total = if (press) Press.TOTAL else Fold.TOTAL
    val landStart = if (press) Press.LAND_START else Fold.LAND_START
    // A rotation or a fold rebuilds the activity mid-flight: the clock starts where the last
    // one left off rather than at zero, so the opening weathers the change instead of
    // playing again from the top.
    val from = remember { SplashState.elapsed().coerceIn(0, total) }
    val clock = remember { Animatable(from.toFloat()) }
    var skipped by remember { mutableStateOf(false) }

    LaunchedEffect(kind) {
        val left = total - from
        if (left <= 0) { onFinished(); return@LaunchedEffect }
        clock.animateTo(total.toFloat(), tween(left, easing = LinearEasing))
        onFinished()
    }
    LaunchedEffect(skipped) {
        if (!skipped || clock.value >= landStart) return@LaunchedEffect
        clock.snapTo(landStart.toFloat())
        clock.animateTo(total.toFloat(), tween(total - landStart, easing = LinearEasing))
        onFinished()
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { skipped = true } }
            // Announced once, by name. None of the animated text below is read: it is all
            // drawn on a canvas and carries no semantics of its own.
            .testTag(TAG)
            .semantics { contentDescription = "Editrove" },
    ) {
        val density = LocalDensity.current
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val g = Glass
        // The opening is drawn on obsidian in every theme, so its own colours are fixed to
        // that ground rather than taken from the reader's. A light theme's ink-grey kicker and
        // dark-red rule are all but invisible on it — the same mistake as the black wordmark.
        val onDark = Color(0xFFFB3768)
        val onDarkDim = Color(0xFFA7A3B8)
        // Always the cream wordmark, whatever the reader's theme is.
        //
        // The ground here is not the app's: it is the obsidian the system splash hands over
        // on, the same in every theme. Choosing the artwork by the theme put the black
        // wordmark on black for anyone reading on paper — an opening that showed nothing at
        // all. The page's own nameplate takes over at the landing, and by then this one has
        // faded.
        val logo = painterResource(R.drawable.logo_cream)
        val mark = painterResource(R.mipmap.ic_launcher_foreground)
        val measurer = rememberTextMeasurer(cacheSize = 96)
        val grain = remember { grainTile() }
        val grainBrush = remember(grain) { ShaderBrush(ImageShader(grain, TileMode.Repeated, TileMode.Repeated)) }
        var root by remember { mutableStateOf(Rect.Zero) }

        val kicker = remember { editionWord() }
        val dateline = remember { datelineText(SplashState.city) }
        val newCount = remember { SplashState.newCount }

        val w = with(density) { maxWidth.toPx() }
        val h = with(density) { maxHeight.toPx() }
        val wide = maxWidth >= 600.dp
        // Where the wordmark rests, and where it is going.
        val restWidth = min(w * 0.82f, with(density) { (if (wide) 520.dp else 340.dp).toPx() })
        val restHeight = restWidth / LOGO_ASPECT
        val rest = Rect(Offset((w - restWidth) / 2f, h * 0.44f - restHeight / 2f), Size(restWidth, restHeight))
        // Where the system left its icon. There is not always one to measure — the library
        // throws rather than returning null on some devices — so the fallback is the size and
        // place the system would have used: a square of 160dp, centred on the window.
        val iconAt = SplashState.iconRect?.translate(-root.left, -root.top) ?: run {
            val s = with(density) { 160.dp.toPx() }
            Rect(Offset((w - s) / 2f, (h - s) / 2f), Size(s, s))
        }

        fun land(t: Int) = span(t, landStart, total)
        fun here(t: Int): Rect {
            val target = MastheadPerch.rect?.translate(-root.left, -root.top) ?: rest
            return lerpRect(rest, target, decel(land(t)))
        }

        Box(Modifier.fillMaxSize().onGloballyPositioned { root = it.boundsInWindow() }) {

            // Obsidian, the icon's own gradient blooming behind the monogram, and grain.
            Canvas(Modifier.fillMaxSize()) {
                val t = clock.value.toInt()
                // The page stays covered until the wordmark has gone: uncover it sooner and
                // for a moment two nameplates are on screen at once, out of register.
                val back = 1f - span(land(t), 0.55f, 1f)
                if (back <= 0f) return@Canvas
                drawRect(Color(0xFF090A0F), alpha = back)
                val bloom = if (press) span(t, 0, Press.HANDOFF_END) else span(t, Fold.CREASE_START, Fold.CREASE_END)
                val centre = Offset(size.width / 2f, h * 0.44f)
                val r = size.minDimension * (0.35f + 0.65f * decel(bloom))
                drawCircle(
                    Brush.radialGradient(
                        0f to Color(0xFF9B1450).copy(alpha = 0.55f * back * bloom),
                        0.45f to Color(0xFF54196D).copy(alpha = 0.38f * back * bloom),
                        1f to Color(0xFF120F3B).copy(alpha = 0f),
                        center = centre, radius = r,
                    ),
                    radius = r, center = centre,
                )
                drawRect(grainBrush, alpha = 0.05f * back)
            }

            // The monogram: the frame the system splash left, carried on and taken away.
            Monogram(press, clock, iconAt, mark, density)

            // The rule, the wordmark, and the lines under it.
            Canvas(Modifier.fillMaxSize()) {
                val t = clock.value.toInt()
                drawRule(t, press, here(t), land(t), onDark, w, wide, density)
            }
            Wordmark(press, clock, { here(it) }, { land(it) }, logo, rtl, density)
            Canvas(Modifier.fillMaxSize()) {
                val t = clock.value.toInt()
                drawLines(t, press, here(t), land(t), measurer, kicker, dateline, newCount, onDark, onDarkDim, rtl, density)
            }
        }
    }
}

/* ---- the monogram ------------------------------------------------------------------------------ */

/**
 * The press pops it and takes it away behind a blur; the fold splits it along its crease and
 * parts the halves. Either way it begins exactly where the system splash left its icon.
 */
@Composable
private fun Monogram(
    press: Boolean,
    clock: Animatable<Float, *>,
    at: Rect,
    mark: androidx.compose.ui.graphics.painter.Painter,
    density: Density,
) {
    // The crease runs through the monogram's own middle, which sits above the artwork's centre
    // because the small lettering hangs below it.
    val creaseFraction = 0.42f
    val size = with(density) { androidx.compose.ui.unit.DpSize(at.width.toDp(), at.height.toDp()) }

    @Composable
    fun half(top: Boolean) {
        Box(
            Modifier
                .graphicsLayer {
                    val t = clock.value.toInt()
                    if (press) {
                        val p = span(t, 0, Press.HANDOFF_END)
                        // A small pop before it goes, so the hand-off reads as a beat.
                        val s = if (p < 0.25f) 1f + 0.04f * (p / 0.25f) else 1.04f - 0.42f * accel((p - 0.25f) / 0.75f)
                        scaleX = s; scaleY = s
                        alpha = 1f - accel(p)
                        renderEffect = blur(6.dp.toPx() * accel(p))
                    } else {
                        val p = span(t, Fold.PART_START, Fold.PART_END)
                        val s = 1f - 0.06f * p
                        scaleX = s; scaleY = s
                        alpha = 1f - accel(p)
                        translationY = (if (top) -1f else 1f) * 30.dp.toPx() * p
                        renderEffect = blur(5.dp.toPx() * p)
                    }
                    translationX += at.left
                    translationY += at.top
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                }
                .then(
                    if (press) Modifier
                    else Modifier.drawWithContent {
                        // Each half shows only its own side of the crease.
                        val c = this.size.height * creaseFraction
                        if (top) clipRect(0f, 0f, this.size.width, c) { this@drawWithContent.drawContent() }
                        else clipRect(0f, c, this.size.width, this.size.height) { this@drawWithContent.drawContent() }
                    },
                ),
        ) {
            Image(mark, contentDescription = null, modifier = Modifier.size(size))
        }
    }

    if (press) half(top = true) else { half(top = true); half(top = false) }
}

/* ---- the wordmark -------------------------------------------------------------------------------- */

/**
 * The wordmark: revealed behind a bar of light in the press, opened out of the crease in the
 * fold, then flown to the front page's own nameplate.
 *
 * Both halves of the fold are hinged on the crease with a camera behind them, so each catches
 * the light as it comes flat. The diagonal streak is drawn inside the layer and composited
 * only where the letters are, so it runs across the lettering and nowhere else.
 */
@Composable
private fun Wordmark(
    press: Boolean,
    clock: Animatable<Float, *>,
    here: (Int) -> Rect,
    land: (Int) -> Float,
    logo: androidx.compose.ui.graphics.painter.Painter,
    rtl: Boolean,
    density: Density,
) {
    @Composable
    fun piece(top: Boolean?) {
        Box(
            Modifier
                .graphicsLayer {
                    val t = clock.value.toInt()
                    val at = here(t)
                    val l = land(t)
                    translationX = at.left
                    translationY = at.top
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                    // It holds until past the middle of the flight, then goes behind a blur as
                    // the page's own comes up.
                    val out = span(l, 0.50f, 0.80f)
                    val shown = if (press) pressCurve(span(t, Press.RULE_START, Press.RULE_START + Press.REVEAL))
                    else span(t, Fold.UNFOLD_START, Fold.UNFOLD_END)
                    alpha = (1f - out) * (if (press) 1f else 1f) * (if (shown > 0f) 1f else 0f)
                    renderEffect = blur(3.dp.toPx() * out)
                    if (top != null) {
                        // The hinge: each half swings up from the crease until it lies flat.
                        val lag = if (top) 0 else Fold.BOTTOM_LAG
                        val p = decel(span(t, Fold.UNFOLD_START + lag, Fold.UNFOLD_END + lag))
                        cameraDistance = 14f * this.density
                        rotationX = (if (top) -88f else 88f) * (1f - p)
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, if (top) 1f else 0f)
                        translationY = at.top + if (top) 0f else at.height / 2f
                    }
                }
                // Offscreen, and outside the drawing below: SrcAtop keeps the streak only
                // where the artwork already is, and it can only do that when the artwork and
                // the streak are drawn into one layer. Inside the drawing it wraps the picture
                // alone, the streak falls outside it, and what shows is a grey sheet over
                // everything.
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .then(
                    Modifier.drawWithContent {
                        val t = clock.value.toInt()
                        val at = here(t)
                        val l = land(t)
                        if (top != null) {
                            // Half the artwork, drawn into half the box.
                            val c = at.height / 2f
                            clipRect(0f, if (top) 0f else 0f, at.width, c) {
                                translate(0f, if (top) 0f else -c) { this@drawWithContent.drawContent() }
                            }
                        } else {
                            val shown = pressCurve(span(t, Press.RULE_START, Press.RULE_START + Press.REVEAL))
                            // The bar reveals it; once it has passed, the whole mark is there.
                            val x = if (l > 0f) at.width else at.width * shown
                            if (rtl) clipRect(at.width - x, 0f, at.width, at.height) { this@drawWithContent.drawContent() }
                            else clipRect(0f, 0f, x, at.height) { this@drawWithContent.drawContent() }
                        }
                        // A diagonal streak over the letters, and nowhere else: drawn on top of
                        // the artwork and kept only where the artwork already is.
                        val streakFrom = if (press) Press.STREAK_START else Fold.STREAK_START
                        val streakFor = if (press) Press.STREAK else Fold.STREAK
                        val s = span(t, streakFrom, streakFrom + streakFor)
                        if (s > 0f && s < 1f && l == 0f) {
                            val band = at.width * 0.10f
                            val cx = (if (rtl) 1f - s else s) * (at.width + band * 2f) - band
                            rotate(-18f, pivot = Offset(cx, at.height / 2f)) {
                                drawRect(
                                    Brush.horizontalGradient(
                                        0f to Color.White.copy(alpha = 0f),
                                        0.5f to Color.White.copy(alpha = 0.38f),
                                        1f to Color.White.copy(alpha = 0f),
                                        startX = cx - band, endX = cx + band,
                                    ),
                                    topLeft = Offset(cx - band, -at.height),
                                    size = Size(band * 2f, at.height * 3f),
                                    blendMode = BlendMode.SrcAtop,
                                )
                            }
                        }
                    },
                )
,
        ) {
            val t = clock.value.toInt()
            val at = here(t)
            Image(
                logo,
                contentDescription = null,
                modifier = Modifier.size(with(density) { androidx.compose.ui.unit.DpSize(at.width.toDp(), at.height.toDp()) }),
            )
        }
    }

    if (press) piece(null) else { piece(true); piece(false) }
}

/* ---- the rule and the lines -------------------------------------------------------------------- */

private fun DrawScope.drawRule(
    t: Int,
    press: Boolean,
    mark: Rect,
    land: Float,
    accent: Color,
    width: Float,
    wide: Boolean,
    density: Density,
) {
    val grow = if (press) span(t, Press.RULE_START, Press.RULE_START + 420) else span(t, Fold.RULE_START, Fold.RULE_END)
    if (grow <= 0f) return
    val full = min(width * 0.82f, with(density) { (if (wide) 520.dp else 340.dp).toPx() })
    val len = full * decel(grow) * (1f - span(land, 0f, 0.5f))
    if (len <= 0f) return
    val y = mark.bottom + with(density) { 18.dp.toPx() }
    val cx = mark.center.x
    drawLine(
        accent.copy(alpha = 1f - span(land, 0f, 0.5f)),
        Offset(cx - len / 2f, y), Offset(cx + len / 2f, y),
        strokeWidth = with(density) { 1.5.dp.toPx() },
    )
}

private fun DrawScope.drawLines(
    t: Int,
    press: Boolean,
    mark: Rect,
    land: Float,
    measurer: TextMeasurer,
    kicker: String,
    dateline: String,
    newCount: Int?,
    accent: Color,
    dim: Color,
    rtl: Boolean,
    density: Density,
) {
    val lift = with(density) { 8.dp.toPx() } * land
    val fade = 1f - span(land, 0f, 0.5f)
    if (fade <= 0f) return
    val mono = TextStyle(fontSize = 12.sp, letterSpacing = 0.18.em, fontWeight = FontWeight.SemiBold, color = accent.copy(alpha = fade))

    if (press) {
        val k = span(t, Press.KICKER_START, Press.KICKER_START + 320)
        if (k > 0f) {
            val style = TextStyle(fontSize = 15.sp, fontStyle = FontStyle.Italic, color = dim.copy(alpha = decel(k) * fade))
            val r = measurer.measure(kicker, style)
            drawText(r, topLeft = Offset(mark.center.x - r.size.width / 2f, mark.top - r.size.height - with(density) { 18.dp.toPx() } - lift))
        }
        // The dateline lands letter by letter, each spinning before it drops.
        if (t >= Press.DATELINE_START) {
            val whole = measurer.measure(dateline, mono)
            val originX = mark.center.x - whole.size.width / 2f
            val y = mark.bottom + with(density) { 34.dp.toPx() } + lift
            for (i in dateline.indices) {
                // In Arabic the board runs from the other end.
                val order = if (rtl) dateline.length - 1 - i else i
                val ch = SplitFlap.charAt(t, Press.DATELINE_START, order, dateline[i]) ?: continue
                val x = originX + whole.getHorizontalPosition(i, usePrimaryDirection = true)
                drawText(measurer.measure(ch.toString(), mono), topLeft = Offset(x, y))
            }
        }
    } else {
        val n = span(t, Fold.NEWS_START, Fold.NEWS_START + 220)
        if (n <= 0f) return
        val alpha = decel(n) * fade
        val y = mark.bottom + with(density) { 34.dp.toPx() } + lift
        val style = mono.copy(color = accent.copy(alpha = alpha))
        when {
            newCount == null -> {
                val r = measurer.measure(dateline, style)
                drawText(r, topLeft = Offset(mark.center.x - r.size.width / 2f, y))
            }
            newCount <= 0 -> {
                val r = measurer.measure(tr(R.string.splash_up_to_date, clockWord()), style)
                drawText(r, topLeft = Offset(mark.center.x - r.size.width / 2f, y))
            }
            else -> drawOdometerLine(t, newCount, y, mark.center.x, measurer, style, rtl, density)
        }
    }
}

/**
 * "N NEW SINCE 1:55", with each digit of N rolling into place on its own wheel.
 *
 * The words are measured whole so the line stays centred while the digits turn; each digit is
 * drawn in a slot of its own with the number under it and the number over it, clipped, so what
 * shows is a wheel and not a crossfade.
 */
private fun DrawScope.drawOdometerLine(
    t: Int,
    count: Int,
    y: Float,
    centreX: Float,
    measurer: TextMeasurer,
    style: TextStyle,
    rtl: Boolean,
    density: Density,
) {
    val digits = count.toString()
    val whole = tr(R.string.splash_new_since, count, clockWord())
    val laid = measurer.measure(whole, style)
    val originX = centreX - laid.size.width / 2f
    val slot = measurer.measure("0", style)
    val h = slot.size.height.toFloat()
    // Where the number sits inside the line, so the wheels land in their own places.
    val at = whole.indexOf(digits).coerceAtLeast(0)

    // Everything but the number, drawn straight.
    for (i in whole.indices) {
        if (i >= at && i < at + digits.length) continue
        val x = originX + laid.getHorizontalPosition(i, usePrimaryDirection = true)
        drawText(measurer.measure(whole[i].toString(), style), topLeft = Offset(x, y))
    }
    // The number, on its wheels.
    for (d in digits.indices) {
        val order = if (rtl) digits.length - 1 - d else d
        val travel = Odometer.travel(t, Fold.NEWS_START, order)
        val x = originX + laid.getHorizontalPosition(at + d, usePrimaryDirection = true)
        val target = digits[d] - '0'
        val base = target + travel
        val lo = floor(base).toInt()
        val frac = base - lo
        clipRect(x - 2f, y, x + slot.size.width + 2f, y + h) {
            drawText(measurer.measure((lo % 10).toString(), style), topLeft = Offset(x, y + frac * h))
            drawText(measurer.measure(((lo + 1) % 10).toString(), style), topLeft = Offset(x, y + (frac - 1f) * h))
        }
    }
}

/* ---- odds and ends --------------------------------------------------------------------------- */

/** A blur where Android has one, and nothing below Android 12, where it has none. */
private fun blur(radius: Float): RenderEffect? =
    if (radius <= 0.1f || Build.VERSION.SDK_INT < 31) null
    else android.graphics.RenderEffect.createBlurEffect(radius, radius, android.graphics.Shader.TileMode.DECAL).asComposeRenderEffect()

private fun editionWord(): String {
    val h = java.time.LocalTime.now().hour
    return tr(
        when {
            h < 12 -> R.string.splash_morning
            h < 17 -> R.string.splash_afternoon
            h < 22 -> R.string.splash_evening
            else -> R.string.splash_late
        },
    )
}

private fun clockWord(): String =
    java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT))

/**
 * The day and the edition, the way a front page carries them: SUNDAY • DEC 6 · WASHINGTON.
 *
 * The day and month come from the reader's own locale, so Arabic gets Arabic names and the
 * split-flap runs right to left over them. The city is the edition the paper is printed for —
 * only the city itself, not the region the masthead appends, because the dateline is one line.
 */
private fun datelineText(city: String): String {
    val locale = java.util.Locale.getDefault()
    val day = java.time.LocalDate.now()
        .format(java.time.format.DateTimeFormatter.ofPattern("EEEE • MMM d", locale))
    val where = city.substringBefore(',').trim()
    return (if (where.isEmpty()) day else "$day · $where").uppercase(locale)
}

private fun lerpRect(a: Rect, b: Rect, t: Float): Rect {
    if (t <= 0f) return a
    if (t >= 1f) return b
    fun l(x: Float, y: Float) = x + (y - x) * t
    return Rect(l(a.left, b.left), l(a.top, b.top), l(a.right, b.right), l(a.bottom, b.bottom))
}
