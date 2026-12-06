// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import kotlin.math.pow
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import news.openwire.ui.theme.Fuchsia400
import news.openwire.ui.theme.Orange400
import news.openwire.ui.theme.Sky300
import news.openwire.ui.theme.Glass
import news.openwire.ui.theme.rememberReduceMotion

/**
 * Editrove's waveform: layers of liquid, one in front of the other.
 *
 * Each layer is a smooth ridge filled solid from its own crest all the way down, drawn from the
 * back forward, so what you see between two ridges is a band of the colour behind. The ridges
 * are not one curve scaled up and down — each carries its own swell, so they cross and part and
 * overlap the way poured light does, rather than fanning open and shut about a centre line.
 *
 * Nothing here is stroked. A waveform drawn in lines reads as a bundle of wires; drawn in fills
 * it reads as a substance, which is what the eye wants from sound.
 *
 * The colour is one family running from pale at the crest to deep at the foot, in the app's own
 * tones — not a spectrum across the width, which fights the shape instead of describing it.
 *
 * It never slides along its own length: every component stands still and swings in place, so the
 * figure swells and settles where it is rather than reading as a progress bar.
 *
 * Its swell is measured, not invented — see [WaveLevel].
 *
 * Drawn at [FrameMs] with its paths kept and reused: several of these can be on screen at once,
 * and rebuilding them at a phone's full refresh rate is felt in the battery and in a scroll.
 */
@Composable
fun RibbonWave(
    active: Boolean,
    modifier: Modifier = Modifier,
    /** Crest to foot. Two or more; the first is the colour of the topmost ridge. */
    colors: List<Color> = defaultWaveColors(),
    /** How many ridges are stacked. */
    strands: Int = 6,
    /** How much of the box the ridges range over. */
    swell: Float = 1f,
) {
    val still = rememberReduceMotion()
    val running = active && !still
    val clock = remember { mutableFloatStateOf(0f) }
    // The spectrum, band by band, followed quickly on the way up and let down gently, so a
    // crest lands on the beat instead of lagging it. Written on the frame clock and read by the
    // draw on the same frame, so neither needs to be snapshot state.
    val heard = remember { FloatArray(WaveLevel.BANDS) }
    val lvl = remember { FloatArray(WaveLevel.BANDS) }
    val layers = strands.coerceAtLeast(2)
    val paths = remember(layers) { Array(layers) { Path() } }
    val shape = remember(layers) { Ridges(layers) }
    val tint = remember(colors, layers) { ramp(colors, layers) }
    LaunchedEffect(running) {
        if (!running) { lvl.fill(0f); heard.fill(0f); return@LaunchedEffect }
        val t0 = withFrameMillis { it }
        var last = 0L
        while (true) withFrameMillis { ms ->
            if (ms - last >= FrameMs) {
                last = ms
                WaveLevel.read(heard)
                for (b in lvl.indices) {
                    val m = heard[b]
                    val was = lvl[b]
                    lvl[b] = if (m > was) was + (m - was) * 0.52f else was + (m - was) * 0.15f
                }
                clock.floatValue = (ms - t0) / 1_000f
            }
        }
    }
    Canvas(modifier) { drawRidges(clock.floatValue.toDouble(), running, lvl, tint, paths, shape, swell) }
}

/** The ribbon behind [content], filling it: the way every player and card wears it. */
@Composable
fun WaveBacked(
    active: Boolean,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
    colors: List<Color> = defaultWaveColors(),
    strands: Int = 6,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier) {
        RibbonWave(active, Modifier.matchParentSize().alpha(alpha), colors, strands)
        content()
    }
}

/**
 * Light at the crest, deep at the foot. Mostly the app's own pink and indigo, but a bright sky
 * blue sits on top and a bright orange runs through the middle: two tones from outside the
 * family, which is what stops a stack of near neighbours reading as one flat wash and gives the
 * figure something to glow with.
 *
 * They are part-transparent on purpose — these ridges carry words on top of them, and where they
 * lie over one another the colour gathers. That gathering is the light.
 */
@Composable
fun defaultWaveColors(): List<Color> {
    val g = Glass
    return listOf(
        // Thin washes. They are added to one another, so the figure's brightness comes from
        // where they cross — and the six of them together must still come to about one, or on a
        // short panel, where every dune overlaps every other, the whole thing burns out white.
        lerp(Sky300, Color.White, 0.10f).copy(alpha = 0.18f),
        lerp(g.accentSoft, Color.White, 0.50f).copy(alpha = 0.13f),
        lerp(Orange400, Color.White, 0.08f).copy(alpha = 0.17f),
        lerp(Fuchsia400, Color.White, 0.06f).copy(alpha = 0.16f),
        g.accent.copy(alpha = 0.16f),
        lerp(g.indigo, Fuchsia400, 0.30f).copy(alpha = 0.16f),
    )
}

/**
 * Redrawn on every frame the display offers, which on a 120 Hz panel is 120 a second.
 *
 * It was held to about thirty for the sake of the battery, and at thirty a figure this smooth
 * stutters visibly — the whole point of it is that it flows. The cost is kept down instead by
 * what is drawn: six filled paths and no strokes, no blur and no offscreen layer, with the
 * paths kept and rewound rather than built afresh.
 */
private const val FrameMs = 0L
// Enough samples that the steep taper at either end of the mountain reads as a curve. At 64 the
// slopes came out faceted, which is the one place this drawing cannot afford a straight line.
private const val POINTS = 120

/** The given colours spread over however many ridges there are. */
private fun ramp(colors: List<Color>, layers: Int): List<Color> {
    if (colors.isEmpty()) return List(layers) { Color.Transparent }
    if (colors.size == 1) return List(layers) { colors[0] }
    return List(layers) { i ->
        val at = i.toFloat() / (layers - 1) * (colors.size - 1)
        val lo = at.toInt().coerceAtMost(colors.size - 2)
        lerp(colors[lo], colors[lo + 1], at - lo)
    }
}

/**
 * Where each dune of the range stands.
 *
 * Every one is a hill of its own at its own place along the width, not the whole width scaled
 * up and down: that is what lets them overlap in part, pass across one another, and leave the
 * ragged skyline of a range rather than the tidy contour lines of one shape drawn six times.
 */
private class Ridges(val layers: Int) {
    val wave = FloatArray(POINTS + 1)
    /** Spread across the width, the first and last set in from the edges. */
    val at = DoubleArray(layers) { 0.13 + 0.74 * it / (layers - 1).coerceAtLeast(1).toDouble() }
    /** Broad enough that neighbours overlap; no two quite alike. */
    val wide = DoubleArray(layers) { 0.165 + 0.055 * kotlin.math.sin(it * 2.07 + 0.4) }
    val tall = DoubleArray(layers) { 0.74 + 0.26 * kotlin.math.sin(it * 1.73 + 0.6) }
    /** Each dune rises and falls on its own clock, so the skyline is never twice the same. */
    val beat = DoubleArray(layers) { 2.35 + 0.52 * it }
    val off = DoubleArray(layers) { it * 1.27 }
    /** A ripple over the dune's own back, so it is not a bare bell curve. */
    val rip = DoubleArray(layers) { 8.0 + 2.4 * it }
    val ripBeat = DoubleArray(layers) { 2.9 + 0.47 * it }
}

private fun DrawScope.drawRidges(
    t: Double,
    running: Boolean,
    /** The spectrum of what is playing: one figure per band, low to high, 0..1. */
    lvl: FloatArray,
    tint: List<Color>,
    paths: Array<Path>,
    shape: Ridges,
    swell: Float,
) {
    if (size.width <= 0f || size.height <= 0f) return
    val layers = shape.layers
    // A level that is not a number must not reach the geometry: one NaN would spread into
    // every point of every path. Guarded where each band is read, below.
    val dx = size.width / POINTS
    val s = swell.coerceIn(0.1f, 1f)
    // One line near the foot of the box that every dune rises from, so the figure reads as a
    // range standing on ground rather than as bands filling a panel. It sits low: below it every
    // dune's fill overlaps every other, and because they are added that strip goes to white — a
    // seam is wanted there, not a bar.
    val base = size.height * 0.975f
    val top = size.height * 0.66f * s

    // Added, not laid over. Each dune is a thin wash of light, and where two of them cross the
    // light gathers and brightens instead of the nearer one hiding the further. That is the
    // whole difference between a stack of coloured paper and water with a lamp under it — and
    // it is why no dune needs an edge drawn round it to be seen.
    for (i in 0 until layers) {
        // Each dune stands for one band of the sound, the bass at the left and the top end at
        // the right, which is the order a spectrum is read in. Its height is that band, with a
        // floor under it and a slow breath over it so the range is alive rather than frozen
        // between words.
        val band = lvl.getOrElse(i) { 0f }.let { if (it.isNaN()) 0f else it.coerceIn(0f, 1f) }
        val breath = 0.88 + 0.12 * kotlin.math.sin(t * shape.beat[i] + shape.off[i])
        val lift = shape.tall[i] * breath * (if (running) 0.16 + 0.84 * band else 0.26)
        val h = top * lift
        val ripple = kotlin.math.sin(t * shape.ripBeat[i])
        for (p in 0..POINTS) {
            val x = p / POINTS.toDouble()
            val u = (x - shape.at[i]) / shape.wide[i]
            // The dune itself, and a ripple over its back that swells in place and never slides
            // along it — a figure that travels sideways reads as a progress bar, not as sound.
            val ride = 1.0 + 0.20 * kotlin.math.sin(x * shape.rip[i] + shape.off[i]) * ripple
            shape.wave[p] = (base - h * kotlin.math.exp(-u * u) * ride).toFloat()
        }
        val path = paths[i]
        path.rewind()
        path.moveTo(0f, shape.wave[0])
        val wv = shape.wave
        for (p in 1..POINTS) {
            val x = p * dx
            val px = (p - 1) * dx
            // A Catmull-Rom spline, written as a Bezier: each sample's tangent is the slope
            // through its neighbours, so the curve leaves a point at the angle it arrived.
            // Control points parked on the midpoint are cheaper but meet at a corner on every
            // sample, and on a steep flank those corners read as stair steps.
            val y0 = wv[(p - 2).coerceAtLeast(0)]
            val y1 = wv[p - 1]
            val y2 = wv[p]
            val y3 = wv[(p + 1).coerceAtMost(POINTS)]
            path.cubicTo(
                px + dx / 3f, y1 + (y2 - y0) / 6f,
                x - dx / 3f, y2 - (y3 - y1) / 6f,
                x, y2,
            )
        }
        path.lineTo(size.width, size.height)
        path.lineTo(0f, size.height)
        path.close()
        drawPath(path, tint[i], blendMode = BlendMode.Plus)
    }
}

/**
 * A soft dark shadow for anything laid over the waveform.
 *
 * The ridges are bright and they move, so a word on top of them has no fixed contrast to lean
 * on: a line that reads against the deep foot of the stack can be sitting on a lit crest a
 * second later. The shadow gives it one that does not depend on what is underneath.
 */
val WaveShadow = Shadow(Color.Black.copy(alpha = 0.62f), Offset(0f, 2f), 7f)

/** The same shadow for a glyph: the icon laid down in black a hair below itself. */
@Composable
fun ShadedIcon(icon: ImageVector, description: String?, tint: Color, modifier: Modifier = Modifier) {
    Box {
        Icon(icon, null, tint = Color.Black.copy(alpha = 0.52f), modifier = modifier.offset(y = 1.5.dp))
        Icon(icon, description, tint = tint, modifier = modifier)
    }
}
