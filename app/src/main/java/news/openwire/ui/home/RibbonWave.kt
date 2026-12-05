// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import news.openwire.ui.theme.Amber400
import news.openwire.ui.theme.Fuchsia400
import news.openwire.ui.theme.Glass
import news.openwire.ui.theme.rememberReduceMotion

/**
 * Editrove's waveform: a bundle of strands tracing one standing wave, each at a little more
 * amplitude than the last, so they fan apart at the crests and pinch back together at the nodes,
 * with the gaps between them filled. The nodes stay where they are and the figure swells and
 * settles between them — it never slides along its own length, which would read as a progress
 * bar rather than as sound. Colour runs along its length, cool at the ends and warm in the middle.
 *
 * It is the only waveform in the app, and it is always a backing: it fills whatever card, pill
 * or player it belongs to, behind the words, at an alpha the caller sets.
 *
 * Its swell is measured, not invented — see [WaveLevel].
 *
 * Drawn at [FrameMs] rather than on every frame, with its brush and its paths kept and reused.
 * Several of these can be on screen at once (a card, a player, the corner pill); at a phone's
 * full refresh rate, rebuilding a brush and a dozen paths for each of them every frame is felt
 * in the battery and in the smoothness of a scroll.
 */
@Composable
fun RibbonWave(
    active: Boolean,
    modifier: Modifier = Modifier,
    /** Along the wave's length. Two or more; the middle of the run is the hot core. */
    colors: List<Color> = defaultWaveColors(),
    strands: Int = 7,
    /** How much of the box the crests use. */
    swell: Float = 1f,
) {
    val still = rememberReduceMotion()
    val running = active && !still
    val clock = remember { mutableFloatStateOf(0f) }
    // The measured loudness, followed quickly on the way up and let down gently, so a crest
    // lands on the beat of the voice instead of lagging it.
    val loud = remember { mutableFloatStateOf(0f) }
    val brush = remember(colors) { Brush.horizontalGradient(colors) }
    val paths = remember(strands) { RibbonPaths(strands) }
    LaunchedEffect(running) {
        if (!running) { loud.floatValue = 0f; return@LaunchedEffect }
        val t0 = withFrameMillis { it }
        var last = 0L
        while (true) withFrameMillis { ms ->
            if (ms - last >= FrameMs) {
                last = ms
                val m = WaveLevel.now()
                val was = loud.floatValue
                loud.floatValue = if (m > was) was + (m - was) * 0.45f else was + (m - was) * 0.12f
                clock.floatValue = (ms - t0) / 1_000f
            }
        }
    }
    Canvas(modifier) { drawRibbon(clock.floatValue.toDouble(), running, loud.floatValue, brush, paths, swell) }
}

/** The ribbon behind [content], filling it: the way every player and card wears it. */
@Composable
fun WaveBacked(
    active: Boolean,
    modifier: Modifier = Modifier,
    alpha: Float = 0.8f,
    colors: List<Color> = defaultWaveColors(),
    strands: Int = 7,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier) {
        RibbonWave(active, Modifier.matchParentSize().alpha(alpha), colors, strands)
        content()
    }
}

/** Indigo through the accent to a warm edge: the app's own colours along the wave. */
@Composable
fun defaultWaveColors(): List<Color> {
    val g = Glass
    return listOf(g.indigo, Fuchsia400, g.accent, Amber400, g.accent, Fuchsia400, g.indigo)
}

/** About thirty redraws a second: enough for the eye, a quarter of the work at 120 Hz. */
private const val FrameMs = 33L
private const val POINTS = 40

/** Kept and rewound each frame; building these fresh every time is what costs. */
private class RibbonPaths(strands: Int) {
    val strand = Array(strands.coerceAtLeast(1)) { Path() }
    val band = Array((strands - 1).coerceAtLeast(1)) { Path() }
    val wave = FloatArray(POINTS + 1)
}

private fun DrawScope.drawRibbon(
    t: Double,
    running: Boolean,
    /** The measured loudness of what is playing, 0..1. */
    loud: Float,
    brush: Brush,
    paths: RibbonPaths,
    swell: Float,
) {
    if (size.width <= 0f || size.height <= 0f) return
    val strands = paths.strand.size
    val mid = size.height / 2f
    val amp = size.height / 2f * swell
    val thin = (size.height * 0.035f).coerceIn(1.2f, 3.2f)
    val half = (strands - 1) / 2f

    // A standing wave, not a travelling one: each component is a shape fixed along the width
    // (its nodes always in the same places) swinging up and down on its own clock.
    val swing1 = kotlin.math.sin(t * 1.90)
    val swing2 = kotlin.math.sin(t * 1.27 + 1.1)
    val swing3 = kotlin.math.sin(t * 2.90 + 0.4)
    // A floor so the figure never collapses to a line between words, and the rest of the height
    // earned by how loud it actually is. A level that is not a number must not reach the
    // geometry: one NaN would spread into every point of every path.
    val safe = if (loud.isNaN()) 0f else loud.coerceIn(0f, 1f)
    val gain = if (running) 0.46 + 0.54 * safe else 0.40
    val wave = paths.wave
    for (i in 0..POINTS) {
        val x = i / POINTS.toDouble()
        val a = kotlin.math.sin(x * 9.4) * swing1
        val b = kotlin.math.sin(x * 5.1 + 0.7) * swing2
        val c = kotlin.math.sin(x * 15.3 + 1.9) * swing3
        val amplitude = ((0.54 * a + 0.32 * b + 0.14 * c) * 2.3).coerceIn(-1.0, 1.0)
        // Eased at the ends rather than pinched to nothing, so colour reaches both edges.
        val edge = 0.45 + 0.55 * kotlin.math.sin(Math.PI * x)
        wave[i] = (amplitude * edge * gain).toFloat()
    }

    val dx = size.width / POINTS

    fun trace(path: Path, k: Float, forward: Boolean, start: Boolean) {
        val range = if (forward) 0..POINTS else POINTS downTo 0
        var first = true
        for (i in range) {
            val x = i * dx
            val y = mid + k * amp * wave[i]
            if (first && start) path.moveTo(x, y) else if (first) path.lineTo(x, y) else {
                // A smooth join: the control points sit halfway between the samples.
                val j = if (forward) i - 1 else i + 1
                val px = j * dx
                val py = mid + k * amp * wave[j]
                path.cubicTo((px + x) / 2f, py, (px + x) / 2f, y, x, y)
            }
            first = false
        }
    }

    val ks = FloatArray(strands) { (it - half) / half.coerceAtLeast(1f) }
    for (s in 0 until strands) {
        paths.strand[s].rewind()
        trace(paths.strand[s], ks[s], forward = true, start = true)
    }
    // The colour lives between the strands: each gap is filled, and the fills stack toward the
    // middle, so the figure is a body of light with the lines reading as its grain.
    for (s in 0 until strands - 1) {
        val p = paths.band[s]
        p.rewind()
        trace(p, ks[s], forward = true, start = true)
        trace(p, ks[s + 1], forward = false, start = false)
        p.close()
        val mids = kotlin.math.abs((ks[s] + ks[s + 1]) / 2f)
        drawPath(p, brush, alpha = 0.20f + 0.26f * (1f - mids))
    }
    // The strands themselves, over their own colour.
    for (s in 0 until strands) {
        val out = kotlin.math.abs(ks[s])
        val path = paths.strand[s]
        // A soft wide pass under a crisp one: a glow without the cost of a blur.
        drawPath(path, brush, alpha = 0.22f * (1f - out * 0.45f), style = Stroke(thin * 3.4f, cap = StrokeCap.Round))
        drawPath(path, brush, alpha = 0.42f + 0.38f * (1f - out), style = Stroke(thin, cap = StrokeCap.Round))
    }
}
