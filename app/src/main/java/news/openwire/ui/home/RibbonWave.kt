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
import androidx.compose.ui.util.lerp
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import kotlin.math.pow
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
                // Close to the measurement: enough to carry a value smoothly between one
                // window of audio and the next, not enough to lag behind the sound.
                for (b in lvl.indices) {
                    val m = heard[b]
                    val was = lvl[b]
                    lvl[b] = if (m > was) was + (m - was) * 0.80f else was + (m - was) * 0.34f
                }
                clock.floatValue = (ms - t0) / 1_000f
            }
        }
    }
    val lit = Glass.isDark
    Canvas(modifier) { drawRidges(clock.floatValue.toDouble(), running, lvl, tint, paths, shape, swell, lit) }
}

/**
 * A wash laid over the waveform and under the words: deepest along the foot, gone by the top.
 *
 * The figure is brightest exactly where it is busiest — low down, where the dunes stand and
 * cross — and words sitting over that have no fixed ground to be read against: the contrast
 * under a line changes as the sound does. A drop shadow helps a glyph's edge but cannot give
 * it one. This does: it puts a settled tone beneath the text while leaving the crests, which
 * are the part worth seeing, in the clear.
 *
 * It follows the page rather than the word "dark": ink in the dark theme, paper in the light
 * one. A black wash over Editorial Paper would bury the dark text it is meant to lift.
 *
 * How far up it reaches depends on how tall the box is, because the figure does not: the dunes
 * fill whatever they are given. On a tall card the words sit well above the crests and the wash
 * need only settle along the foot. On a bar or a pill of fifty-odd points the crests come up
 * through the words themselves — there the whole box is the bottom, and the wash has to start
 * almost at the top to be of any use. One fixed ramp cannot do both: it is either too little
 * for the pill or too much for the card.
 */
private fun scrimBrush(base: Color, heightDp: Float): Brush {
    // 0 for a pill or bar, 1 for a card: how much room the words have above the crests.
    val roomy = ((heightDp - 56f) / 120f).coerceIn(0f, 1f)
    val peak = lerp(0.74f, 0.56f, roomy)
    val from = lerp(0.04f, 0.30f, roomy)
    val stops = Array(7) { i ->
        val y = i / 6f
        val u = ((y - from) / (1f - from)).coerceIn(0f, 1f)
        // Eased, so it gathers rather than arriving as a visible edge.
        y to base.copy(alpha = peak * u * u * (3f - 2f * u))
    }
    return Brush.verticalGradient(*stops)
}

/** The wash, over the waveform it is given and under whatever is drawn after it. */
@Composable
fun Modifier.waveScrim(): Modifier {
    val g = Glass
    val base = if (g.isDark) Color.Black else g.canvas
    return this.drawWithCache {
        val brush = scrimBrush(base, size.height / density)
        onDrawBehind { drawRect(brush) }
    }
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
        // Over the figure, under the words.
        Box(Modifier.matchParentSize().waveScrim())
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
    // On paper the figure is laid down as ink, not as light, so the colours have to be deep
    // enough to read against it. Adding a pale wash to a pale page changes nothing, which is
    // why the waveform was all but invisible in the light theme.
    if (!g.isDark) return listOf(
        lerp(Sky300, Color.Black, 0.34f).copy(alpha = 0.60f),
        lerp(g.accentSoft, Color.Black, 0.20f).copy(alpha = 0.52f),
        lerp(Orange400, Color.Black, 0.26f).copy(alpha = 0.60f),
        lerp(Fuchsia400, Color.Black, 0.30f).copy(alpha = 0.58f),
        lerp(g.accent, Color.Black, 0.12f).copy(alpha = 0.58f),
        lerp(g.indigo, Color.Black, 0.22f).copy(alpha = 0.58f),
    )
    return listOf(
        // Each is laid down as its own colour at the crest fading away to nothing at the
        // seam, and they are added to one another, so the brightness is where the peaks are
        // and where they cross. Nothing gathers along the foot, which is what used to take the
        // whole lower half of a short panel to white.
        lerp(Sky300, Color.White, 0.06f).copy(alpha = 0.78f),
        lerp(g.accentSoft, Color.White, 0.35f).copy(alpha = 0.60f),
        lerp(Orange400, Color.White, 0.04f).copy(alpha = 0.76f),
        Fuchsia400.copy(alpha = 0.70f),
        g.accent.copy(alpha = 0.70f),
        lerp(g.indigo, Fuchsia400, 0.40f).copy(alpha = 0.70f),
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
    val wide = DoubleArray(layers) { 0.118 + 0.034 * kotlin.math.sin(it * 2.07 + 0.4) }
    val tall = DoubleArray(layers) { 0.84 + 0.16 * kotlin.math.sin(it * 1.73 + 0.6) }
    /** The quick shimmer over each dune, each on its own clock. Rad/s: these are a few hertz. */
    val beat = DoubleArray(layers) { 6.15 + 1.0 * it }
    val off = DoubleArray(layers) { it * 1.27 }
    /**
     * The ripple across a dune's own back, counted in cycles over the dune — not over the
     * width of the box. A dune spans about a tenth of the box, so a frequency counted across
     * the box changes by a fraction of a cycle over the dune and is seen as no ripple at all,
     * only as the dune quietly growing and shrinking where nobody notices.
     */
    val rip = DoubleArray(layers) { 4.6 + 0.9 * it }
    val ripBeat = DoubleArray(layers) { 9.4 + 1.4 * it }

    /**
     * Each dune is filled with its colour at the crest fading to nothing at the seam, not with
     * a flat wash down to it. Flat, every dune's fill lies over every other one near the foot,
     * and six of them added together take that whole strip to white whatever their colour. The
     * fade puts the light where the sound is and leaves the foot alone. Built once per size,
     * since a gradient made on every frame is a shader made on every frame.
     */
    var brush: Array<Brush> = emptyArray()
    private var builtFor = 0f
    private var builtTint: List<Color>? = null

    fun fades(height: Float, from: Float, to: Float, tint: List<Color>) {
        if (builtFor == height && builtTint === tint && brush.size == layers) return
        builtFor = height
        builtTint = tint
        brush = Array(layers) { i ->
            val c = tint.getOrElse(i) { Color.Transparent }
            Brush.verticalGradient(0f to c, 1f to c.copy(alpha = 0f), startY = from, endY = to)
        }
    }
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
    /** Dark theme: the dunes are light and are added together. Light theme: they are ink. */
    lit: Boolean,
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
    val top = size.height * 0.95f * s
    // A wave of the app's own, laid over the measured range and running right across it.
    //
    // The band data says how tall each dune stands; this says what its surface is doing, and
    // it is the part the eye reads as motion. Three standing components at about one hertz —
    // standing, so the figure never slides along its own length and is never taken for a
    // progress bar. Measured sound on its own gives a range that changes shape but looks
    // carved; this is what makes it look alive.
    val q0 = kotlin.math.sin(t * 5.5)
    val q1 = kotlin.math.sin(t * 7.5 + 1.1)
    val q2 = kotlin.math.sin(t * 10.0 + 2.3)
    val synthAmp = size.height * 0.085f * s
    shape.fades(size.height, base - top, base, tint)

    // Added, not laid over. Each dune is a thin wash of light, and where two of them cross the
    // light gathers and brightens instead of the nearer one hiding the further. That is the
    // whole difference between a stack of coloured paper and water with a lamp under it — and
    // it is why no dune needs an edge drawn round it to be seen.
    for (i in 0 until layers) {
        // Each dune stands for one band of the sound, the bass at the left and the top end at
        // the right, which is the order a spectrum is read in. Its height is that band and
        // nothing else.
        //
        // Over that sits a shimmer the sound did not cause: a shallow breath on the height and
        // a ripple across the dune's back. It was there before at under a hertz, and slow
        // motion of that kind reads as jelly and smothers the motion the sound did cause. At a
        // Several hertz it does the opposite — it gives the figure a live surface, quick
        // enough that the eye never mistakes it for the shape itself wallowing, while the band
        // still decides where the dune stands.
        val band = lvl.getOrElse(i) { 0f }.let { if (it.isNaN()) 0f else it.coerceIn(0f, 1f) }
        val breath = 0.86 + 0.14 * kotlin.math.sin(t * shape.beat[i] + shape.off[i])
        val ripple = kotlin.math.sin(t * shape.ripBeat[i])
        // The floor is set so that a quiet passage still covers the lower half of whatever
        // the figure fills, and a loud one about three quarters of it: half is the resting
        // state, not the ceiling. Nothing playing rests at the same half.
        val h = top * shape.tall[i] * breath * (if (running) 0.50 + 0.26 * band else 0.52)
        for (p in 0..POINTS) {
            val x = p / POINTS.toDouble()
            val u = (x - shape.at[i]) / shape.wide[i]
            // The dune itself, and a ripple over its back that swells in place and never slides
            // along it — a figure that travels sideways reads as a progress bar, not as sound.
            // Raised to a power below two rather than squared: a squared fall-off is a bell,
            // round at the top, and these want a peak.
            val fall = kotlin.math.exp(-kotlin.math.abs(u).pow(1.25))
            // Counted in u, the distance out from this dune's own centre, so the ripple is
            // actually seen on the dune instead of being spread across the whole box.
            val ride = 1.0 + 0.22 * kotlin.math.sin(u * shape.rip[i] + shape.off[i]) * ripple
            // The shared wave, carrying this dune's own phase so no two ride it together, and
            // eased away at the ends of the box so it never meets an edge square on.
            val sx = x * 2.0 * Math.PI
            val o = shape.off[i]
            val swell = 0.50 * kotlin.math.sin(sx * 2.0 + o) * q0 +
                0.32 * kotlin.math.sin(sx * 3.0 + o * 1.4) * q1 +
                0.18 * kotlin.math.sin(sx * 5.0 + o * 0.7) * q2
            val ease = kotlin.math.sin(Math.PI * x).pow(0.5)
            shape.wave[p] = (base - h * fall * ride - synthAmp * ease * swell).toFloat()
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
        // The crest, before the path is closed into a shape: stroked on its own below, so the
        // line follows the dune's top edge and nothing else.
        val crest = Path().also { it.addPath(path) }
        path.lineTo(size.width, size.height)
        path.lineTo(0f, size.height)
        path.close()
        val blend = if (lit) BlendMode.Plus else BlendMode.SrcOver
        drawPath(path, shape.brush[i], blendMode = blend)
        // A bright outline along the top of each dune. The body is a soft wash and the eye
        // loses the shapes where they overlap; the line gives each one an edge to be read by.
        drawPath(
            crest,
            lerp(tint.getOrElse(i) { Color.Transparent }, if (lit) Color.White else Color.Black, 0.45f)
                .copy(alpha = if (lit) 0.72f else 0.55f),
            style = Stroke(width = (size.height * 0.012f).coerceIn(1.1f, 2.6f), cap = StrokeCap.Round),
            blendMode = blend,
        )
    }
}

private val DarkWaveShadow = Shadow(Color.Black.copy(alpha = 0.62f), Offset(0f, 2f), 7f)

/**
 * A soft dark shadow for anything laid over the waveform — in the dark themes only.
 *
 * There the ridges are bright and they move, so a word on top of them has no fixed contrast to
 * lean on: a line that reads against the deep foot of the stack can be sitting on a lit crest
 * a second later. The shadow gives it a ground that does not depend on what is underneath.
 *
 * On paper none of that holds. The figure is laid down as ink, not light, the words over it
 * are dark on a pale page, and a black shadow under dark type does not lift it off anything —
 * it only thickens and dirties the letters. So on paper there is no shadow at all.
 */
val WaveShadow: Shadow?
    @Composable get() = if (Glass.isDark) DarkWaveShadow else null

/** The same shadow for a glyph: the icon laid down in black a hair below itself. */
@Composable
fun ShadedIcon(icon: ImageVector, description: String?, tint: Color, modifier: Modifier = Modifier) {
    if (!Glass.isDark) { Icon(icon, description, tint = tint, modifier = modifier); return }
    Box {
        Icon(icon, null, tint = Color.Black.copy(alpha = 0.52f), modifier = modifier.offset(y = 1.5.dp))
        Icon(icon, description, tint = tint, modifier = modifier)
    }
}
