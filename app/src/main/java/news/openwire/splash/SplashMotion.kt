// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.splash

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.random.Random

/* ---- curves ------------------------------------------------------------------------------- */

/** 0 before [from], 1 after [to], straight between. */
internal fun span(t: Int, from: Int, to: Int): Float =
    if (to <= from) 0f else ((t - from).toFloat() / (to - from)).coerceIn(0f, 1f)

/** The same over a fraction rather than a clock, for timing one thing against the flight. */
internal fun span(t: Float, from: Float, to: Float): Float =
    if (to <= from) 0f else ((t - from) / (to - from)).coerceIn(0f, 1f)

/** Material's emphasized decelerate, near enough for a curve read every frame. */
internal fun decel(x: Float): Float = 1f - (1f - x) * (1f - x) * (1f - x)

internal fun accel(x: Float): Float = x * x

/** The prototype's cubic-bezier(.45,0,.25,1), as its closest smooth approximation. */
internal fun pressCurve(x: Float): Float = x * x * (3f - 2f * x)

/* ---- the split-flap board ------------------------------------------------------------------ */

/**
 * A dateline that lands the way a split-flap board does: each character spins through other
 * glyphs for a moment and then drops into place, one after another across the line.
 *
 * Returns what the character at [index] should read at [t] milliseconds, or null while it has
 * not started. Letters settle [STEP] apart and each spends [SPIN] spinning, so the line lands
 * left to right (right to left in Arabic, where the caller counts from the other end).
 */
internal object SplitFlap {
    const val SPIN = 260
    const val STEP = 22
    private const val FLIP = 34
    private const val GLYPHS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"

    /** When the character at [index] has finished spinning. */
    fun settledAt(start: Int, index: Int) = start + index * STEP + SPIN

    fun lastSettled(start: Int, length: Int) = settledAt(start, (length - 1).coerceAtLeast(0))

    fun charAt(t: Int, start: Int, index: Int, target: Char): Char? {
        val settles = settledAt(start, index)
        val begins = settles - SPIN
        if (t < begins) return null
        if (t >= settles) return target
        // Spaces and marks do not spin: only something that could be a letter flips.
        if (!target.isLetterOrDigit()) return target
        // A new glyph every [FLIP] ms, chosen from the clock so it does not change within a
        // frame and costs nothing to remember.
        val step = (t - begins) / FLIP
        val r = Random(index * 7919 + step * 104_729)
        return GLYPHS[r.nextInt(GLYPHS.length)]
    }
}

/* ---- the odometer --------------------------------------------------------------------------- */

/**
 * A digit rolling into place, as the counter on a press does.
 *
 * Returns how far the wheel has yet to travel, in digit heights: 10 at the start, 0 once it
 * has landed. The caller draws the digit under and the digit over, shifted by the fraction.
 */
internal object Odometer {
    const val ROLL = 400
    const val STEP = 40

    fun travel(t: Int, start: Int, index: Int): Float {
        val p = span(t, start + index * STEP, start + index * STEP + ROLL)
        return (1f - decel(p)) * 10f
    }
}

/* ---- grain ------------------------------------------------------------------------------------ */

/**
 * A small tile of noise, laid over the whole opening at a very low alpha so the gradient has
 * some tooth and does not band on a dark screen. Built once and tiled, never per frame.
 */
internal fun grainTile(size: Int = 64, seed: Int = 20_261_207): ImageBitmap {
    val r = Random(seed)
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val px = IntArray(size * size)
    for (i in px.indices) {
        val v = r.nextInt(256)
        px[i] = (v shl 24) or 0x00FFFFFF
    }
    bmp.setPixels(px, 0, size, 0, 0, size, size)
    return bmp.asImageBitmap()
}
