// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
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
import kotlin.math.min

/* ---- timing ------------------------------------------------------------------------------ */

/** Every phase of the press, in milliseconds from the first frame. */
private object Press {
    const val HANDOFF_END = 450
    const val RULE_START = 450
    const val RULE_END = 1_350
    const val DATELINE_START = 1_350
    const val DATELINE_END = 2_150
    const val LAND_START = 2_150
    const val TOTAL = 2_800
}

/** And of the fold. */
private object Fold {
    const val CREASE_START = 100
    const val CREASE_END = 400
    const val PART_START = 220
    const val PART_END = 480
    const val UNFOLD_START = 400
    const val UNFOLD_END = 840
    const val RULE_START = 520
    const val RULE_END = 900
    const val NEWS_START = 560
    const val NEWS_END = 1_000
    const val LAND_START = 1_050
    const val TOTAL = 1_550
}

/** 0 before [from], 1 after [to], straight between. */
private fun span(t: Int, from: Int, to: Int): Float =
    if (to <= from) 0f else ((t - from).toFloat() / (to - from)).coerceIn(0f, 1f)

/** The same, over a fraction rather than a clock: used to time one thing against the flight. */
private fun span(t: Float, from: Float, to: Float): Float =
    if (to <= from) 0f else ((t - from) / (to - from)).coerceIn(0f, 1f)

/** Material's emphasized decelerate, close enough for a curve read every frame. */
private fun decel(x: Float): Float = 1f - (1f - x) * (1f - x) * (1f - x)

private fun accel(x: Float): Float = x * x

/** The prototype's cubic-bezier(.45,0,.25,1), as its closest smooth approximation. */
private fun press(x: Float): Float = x * x * (3f - 2f * x)

/* ---- the overlay -------------------------------------------------------------------------- */

/**
 * Editrove's opening: the paper being printed, or the fold opening.
 *
 * It is drawn over the real front page, which lays itself out underneath from the very first
 * frame — the animation never holds content back and never waits for the network. Its length
 * is fixed; a tap anywhere jumps to the landing; when it ends it takes itself off the screen
 * entirely rather than leaving a transparent layer behind.
 *
 * Everything that moves is read in the draw or layer phase from one clock, so no frame of it
 * costs a recomposition.
 */
@Composable
fun SplashOverlay(kind: SplashChoice.Kind, onFinished: () -> Unit) {
    if (kind == SplashChoice.Kind.NONE) return
    val total = if (kind == SplashChoice.Kind.PRESS) Press.TOTAL else Fold.TOTAL
    val landStart = if (kind == SplashChoice.Kind.PRESS) Press.LAND_START else Fold.LAND_START
    val clock = remember { Animatable(0f) }
    var skipped by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val g = Glass

    LaunchedEffect(kind) {
        clock.animateTo(total.toFloat(), tween(total, easing = LinearEasing))
        onFinished()
    }
    // A tap jumps to the landing rather than cutting: the page still arrives, just sooner.
    LaunchedEffect(skipped) {
        if (!skipped) return@LaunchedEffect
        if (clock.value < landStart) {
            val left = total - landStart
            clock.snapTo(landStart.toFloat())
            clock.animateTo(total.toFloat(), tween(left, easing = LinearEasing))
            onFinished()
        }
    }

    val icon = SplashState.iconRect
    val logo = painterResource(if (g.isDark) R.drawable.logo_cream else R.drawable.logo_ink)
    val mark = painterResource(R.mipmap.ic_launcher_foreground)
    val measurer = rememberTextMeasurer(cacheSize = 32)
    var root by remember { mutableStateOf(Rect.Zero) }

    val kicker = remember { editionWord() }
    val dateline = remember(kind) { datelineText() }
    val newLine = remember(kind) { SplashState.newCount }

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { root = it.boundsInWindow() }
            .pointerInput(Unit) { detectTapGestures { skipped = true } }
            .semantics { contentDescription = "Editrove" },
    ) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val t = clock.value.toInt()
            val land = span(t, landStart, total)
            val landed = decel(land)
            // The page is kept covered until the wordmark has gone. Fading the backdrop across
            // the whole flight shows the page's own nameplate through it while the splash's is
            // still flying, and for a moment there are two of them, out of register. The
            // wordmark fades out over 0.55 to 0.85 of the flight; the cover goes after it.
            val back = 1f - span(land, 0.55f, 1f)
            drawBackdrop(back, t, kind)

            // Where the wordmark rests before it flies, and where it is going.
            val w = size.width
            val h = size.height
            val restWidth = min(w * 0.72f, with(density) { (if (w > with(density) { 600.dp.toPx() }) 520.dp else 340.dp).toPx() } * 1.25f)
            val restHeight = restWidth / LOGO_ASPECT
            val rest = Rect(
                Offset((w - restWidth) / 2f, h * 0.44f - restHeight / 2f),
                Size(restWidth, restHeight),
            )
            val target = MastheadPerch.rect?.translate(-root.left, -root.top) ?: rest
            val here = lerpRect(rest, target, landed)

            // The monogram, and the handoff from the system splash.
            val start = icon?.translate(-root.left, -root.top)
            if (kind == SplashChoice.Kind.PRESS) {
                drawPressMark(t, start ?: rest, mark)
            } else {
                drawFoldMark(t, start ?: rest, mark)
            }

            // The rule, the wordmark, and the lines under it.
            drawRule(t, kind, here, land, g.accent, w, density)
            drawWordmark(t, kind, here, land, logo, rtl)
            drawLines(t, kind, here, land, measurer, kicker, dateline, newLine, g.accent, g.textSecondary, rtl, density)
        }
    }
}

/* ---- the pieces ---------------------------------------------------------------------------- */

/** Obsidian, the icon's gradient blooming behind the monogram, and a little grain over both. */
private fun DrawScope.drawBackdrop(alpha: Float, t: Int, kind: SplashChoice.Kind) {
    if (alpha <= 0f) return
    drawRect(Color(0xFF090A0F), alpha = alpha)
    val bloom = if (kind == SplashChoice.Kind.PRESS) span(t, 0, Press.HANDOFF_END) else span(t, Fold.CREASE_START, Fold.CREASE_END)
    val r = size.minDimension * (0.35f + 0.65f * decel(bloom))
    drawCircle(
        Brush.radialGradient(
            0f to Color(0xFF9B1450).copy(alpha = 0.55f * alpha * bloom),
            0.45f to Color(0xFF54196D).copy(alpha = 0.38f * alpha * bloom),
            1f to Color(0xFF120F3B).copy(alpha = 0f),
            center = Offset(size.width / 2f, size.height * 0.44f),
            radius = r,
        ),
        radius = r,
        center = Offset(size.width / 2f, size.height * 0.44f),
    )
}

/** The press: the monogram pops, then shrinks away behind its own blur. */
private fun DrawScope.drawPressMark(t: Int, start: Rect, mark: androidx.compose.ui.graphics.painter.Painter) {
    val p = span(t, 0, Press.HANDOFF_END)
    if (p >= 1f) return
    // A very small pop before it goes, so the handoff reads as a beat and not a cut.
    val pop = if (p < 0.25f) 1f + 0.04f * (p / 0.25f) else 1.04f - 0.42f * accel((p - 0.25f) / 0.75f)
    drawMark(mark, start, pop, 1f - accel(p))
}

/** The fold: the monogram splits along its crease and the halves part. */
private fun DrawScope.drawFoldMark(t: Int, start: Rect, mark: androidx.compose.ui.graphics.painter.Painter) {
    val p = span(t, Fold.PART_START, Fold.PART_END)
    if (p >= 1f) return
    val alpha = 1f - accel(p)
    val scale = 1f - 0.06f * p
    val lift = 30.dp.toPx() * p
    // The crease runs through the monogram's own middle, which sits above the artwork's
    // centre because the small lettering hangs below it.
    val crease = start.top + start.height * 0.42f
    clipRect(start.left, start.top - lift - 4f, start.right, crease) {
        translate(0f, -lift) { drawMark(mark, start, scale, alpha) }
    }
    clipRect(start.left, crease, start.right, start.bottom + lift + 4f) {
        translate(0f, lift) { drawMark(mark, start, scale, alpha) }
    }
}

private fun DrawScope.drawMark(
    mark: androidx.compose.ui.graphics.painter.Painter,
    at: Rect,
    scale: Float,
    alpha: Float,
) {
    if (alpha <= 0f) return
    val c = at.center
    scale(scale, scale, pivot = c) {
        translate(at.left, at.top) {
            with(mark) { draw(Size(at.width, at.height), alpha = alpha) }
        }
    }
}

/** The rose hairline: out from the centre, then down to its rest under the wordmark. */
private fun DrawScope.drawRule(
    t: Int,
    kind: SplashChoice.Kind,
    mark: Rect,
    land: Float,
    accent: Color,
    width: Float,
    density: androidx.compose.ui.unit.Density,
) {
    val grow = if (kind == SplashChoice.Kind.PRESS) span(t, Press.RULE_START, Press.RULE_START + 420) else span(t, Fold.RULE_START, Fold.RULE_END)
    if (grow <= 0f) return
    val wide = with(density) { (if (width > 600.dp.toPx()) 520.dp else 340.dp).toPx() }
    val full = min(width * 0.82f, wide)
    val len = full * decel(grow) * (1f - land)
    if (len <= 0f) return
    val y = mark.bottom + with(density) { 18.dp.toPx() }
    val cx = mark.center.x
    drawLine(accent.copy(alpha = (1f - land) * 0.95f), Offset(cx - len / 2f, y), Offset(cx + len / 2f, y), strokeWidth = with(density) { 1.5.dp.toPx() })
}

/** The wordmark, revealed behind a light bar, then flown to the page's own nameplate. */
private fun DrawScope.drawWordmark(
    t: Int,
    kind: SplashChoice.Kind,
    at: Rect,
    land: Float,
    logo: androidx.compose.ui.graphics.painter.Painter,
    rtl: Boolean,
) {
    val reveal = if (kind == SplashChoice.Kind.PRESS) press(span(t, Press.RULE_START, Press.RULE_START + 820)) else decel(span(t, Fold.UNFOLD_START, Fold.UNFOLD_END))
    if (reveal <= 0f) return
    // It holds until past the middle of the flight, then goes as the page's own comes up.
    val out = span(land, 0.50f, 0.80f)
    val alpha = (1f - out) * min(1f, reveal * 1.2f)
    if (alpha <= 0f) return
    translate(at.left, at.top) {
        clipRect(0f, 0f, at.width * (if (land > 0f) 1f else reveal), at.height) {
            with(logo) { draw(Size(at.width, at.height), alpha = alpha) }
        }
    }
    // The bar that does the revealing, and the streak that crosses the letters after it.
    if (land == 0f && reveal < 1f) {
        val x = if (rtl) at.right - at.width * reveal else at.left + at.width * reveal
        drawLine(Color.White.copy(alpha = 0.9f), Offset(x, at.top - 6f), Offset(x, at.bottom + 6f), strokeWidth = 2.dp.toPx())
        drawLine(Color(0xFFFB3768).copy(alpha = 0.5f), Offset(x, at.top - 10f), Offset(x, at.bottom + 10f), strokeWidth = 7.dp.toPx())
    }
}

/** The kicker, the dateline, and "N new since …" — each lifting away as the page arrives. */
private fun DrawScope.drawLines(
    t: Int,
    kind: SplashChoice.Kind,
    mark: Rect,
    land: Float,
    measurer: androidx.compose.ui.text.TextMeasurer,
    kicker: String,
    dateline: String,
    newCount: Int?,
    accent: Color,
    dim: Color,
    rtl: Boolean,
    density: androidx.compose.ui.unit.Density,
) {
    val lift = with(density) { 8.dp.toPx() } * land
    val fade = 1f - span(land, 0f, 0.5f)
    if (fade <= 0f) return

    if (kind == SplashChoice.Kind.PRESS) {
        val k = span(t, Press.DATELINE_START, Press.DATELINE_START + 320)
        if (k > 0f) {
            val style = TextStyle(fontSize = 15.sp, fontStyle = FontStyle.Italic, color = dim.copy(alpha = k * fade))
            val r = measurer.measure(kicker, style)
            drawText(r, topLeft = Offset(mark.center.x - r.size.width / 2f, mark.top - r.size.height - 18f - lift))
        }
        // The dateline lands letter by letter, as a split-flap board does.
        val d = span(t, Press.DATELINE_START + 180, Press.DATELINE_END)
        if (d > 0f) {
            val shown = (dateline.length * d).toInt().coerceIn(0, dateline.length)
            val text = if (rtl) dateline.takeLast(shown) else dateline.take(shown)
            val style = TextStyle(fontSize = 12.sp, letterSpacing = 0.18.em, fontWeight = FontWeight.SemiBold, color = accent.copy(alpha = fade))
            val r = measurer.measure(text, style)
            drawText(r, topLeft = Offset(mark.center.x - r.size.width / 2f, mark.bottom + 34f + lift))
        }
    } else {
        val n = span(t, Fold.NEWS_START, Fold.NEWS_END)
        if (n > 0f) {
            val text = when {
                newCount == null -> datelineText()
                newCount <= 0 -> tr(R.string.splash_up_to_date, clockWord())
                else -> tr(R.string.splash_new_since, newCount, clockWord())
            }
            val style = TextStyle(fontSize = 12.sp, letterSpacing = 0.16.em, fontWeight = FontWeight.SemiBold, color = accent.copy(alpha = decel(n) * fade))
            val r = measurer.measure(text, style)
            drawText(r, topLeft = Offset(mark.center.x - r.size.width / 2f, mark.bottom + 34f + lift))
        }
    }
}

/* ---- words --------------------------------------------------------------------------------- */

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

private fun datelineText(): String =
    java.time.LocalDate.now()
        .format(java.time.format.DateTimeFormatter.ofPattern("EEEE • MMM d"))
        .uppercase()

/* ---- maths --------------------------------------------------------------------------------- */

private fun lerpRect(a: Rect, b: Rect, t: Float): Rect {
    if (t <= 0f) return a
    if (t >= 1f) return b
    fun l(x: Float, y: Float) = x + (y - x) * t
    return Rect(l(a.left, b.left), l(a.top, b.top), l(a.right, b.right), l(a.bottom, b.bottom))
}

