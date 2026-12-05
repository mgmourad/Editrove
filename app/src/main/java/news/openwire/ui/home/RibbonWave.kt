// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.ui.home

import androidx.compose.foundation.Canvas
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
 * amplitude than the last, so they fan apart at the crests and pinch back together at the nodes.
 * The nodes stay where they are and the figure swells and settles between them — it never slides
 * along its own length, which would read as a progress bar rather than as sound. Colour runs along its length, cool at one end and warm at the other.
 *
 * It is the only waveform in the app, and it is always a backing: it fills whatever card, pill
 * or player it belongs to, behind the words, at an alpha the caller sets. The briefing player,
 * the story mini-player, the reader's Listen card, the Live page's on-air panel and the corner
 * pill all draw this.
 *
 * Still (paused, or the system's animation scale off) it holds a shallow pose rather than
 * vanishing, so the shape still reads as sound that is loaded but not running.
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
    LaunchedEffect(running) {
        if (!running) { loud.floatValue = 0f; return@LaunchedEffect }
        val t0 = withFrameMillis { it }
        while (true) withFrameMillis {
            clock.floatValue = (it - t0) / 1_000f
            val m = WaveLevel.now()
            val was = loud.floatValue
            loud.floatValue = if (m > was) was + (m - was) * 0.45f else was + (m - was) * 0.12f
        }
    }
    Canvas(modifier) { drawRibbon(clock.floatValue.toDouble(), running, loud.floatValue, colors, strands, swell) }
}

/** The ribbon behind [content], filling it: the way every player and card wears it. */
@Composable
fun WaveBacked(
    active: Boolean,
    modifier: Modifier = Modifier,
    alpha: Float = 0.8f,
    colors: List<Color> = defaultWaveColors(),
    strands: Int = 7,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    androidx.compose.foundation.layout.Box(modifier) {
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

private const val POINTS = 56

private fun DrawScope.drawRibbon(
    t: Double,
    running: Boolean,
    /** The measured loudness of what is playing, 0..1. */
    loud: Float,
    colors: List<Color>,
    strands: Int,
    swell: Float,
) {
    if (size.width <= 0f || size.height <= 0f) return
    val mid = size.height / 2f
    val amp = size.height / 2f * swell
    val brush = Brush.horizontalGradient(colors)
    val thin = (size.height * 0.035f).coerceIn(1.2f, 3.2f)
    val half = (strands - 1) / 2f

    // One shape, sampled once: every strand is this wave at its own amplitude.
    // A standing wave, not a travelling one: each component is a shape fixed along the width
    // (its nodes always in the same places) swinging up and down on its own clock. The figure
    // forms and settles in place; nothing slides along it, which would read as a progress bar.
    val swing1 = kotlin.math.sin(t * 1.90)
    val swing2 = kotlin.math.sin(t * 1.27 + 1.1)
    val swing3 = kotlin.math.sin(t * 2.90 + 0.4)
    // A floor so the figure never collapses to a line between words, and the rest of the
    // height earned by how loud it actually is.
    val gain = if (running) 0.22 + 0.78 * loud else 0.26
    val wave = FloatArray(POINTS + 1)
    for (i in 0..POINTS) {
        val x = i / POINTS.toDouble()
        val a = kotlin.math.sin(x * 9.4) * swing1
        val b = kotlin.math.sin(x * 5.1 + 0.7) * swing2
        val c = kotlin.math.sin(x * 15.3 + 1.9) * swing3
        val amplitude = ((0.54 * a + 0.32 * b + 0.14 * c) * 2.3).coerceIn(-1.0, 1.0)
        // Tapered at both ends, so the ribbon fades into the box instead of being cut.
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

    fun strand(k: Float): Path = Path().apply { trace(this, k, forward = true, start = true) }

    /** The sheet of colour between two neighbouring strands. */
    fun band(kA: Float, kB: Float): Path = Path().apply {
        trace(this, kA, forward = true, start = true)
        trace(this, kB, forward = false, start = false)
        close()
    }

    // The colour lives between the strands: each gap is filled, and the fills stack toward the
    // middle, so the figure is a body of light with the lines reading as its grain.
    val ks = FloatArray(strands) { (it - half) / half.coerceAtLeast(1f) }
    for (s in 0 until strands - 1) {
        val mids = kotlin.math.abs((ks[s] + ks[s + 1]) / 2f)
        drawPath(band(ks[s], ks[s + 1]), brush, alpha = 0.20f + 0.26f * (1f - mids))
    }
    // The strands themselves, over their own colour.
    for (s in 0 until strands) {
        val out = kotlin.math.abs(ks[s])
        val path = strand(ks[s])
        // A soft wide pass under a crisp one: a glow without the cost of a blur.
        drawPath(path, brush, alpha = 0.22f * (1f - out * 0.45f), style = Stroke(thin * 3.4f, cap = StrokeCap.Round))
        drawPath(path, brush, alpha = 0.42f + 0.38f * (1f - out), style = Stroke(thin, cap = StrokeCap.Round))
    }
}
