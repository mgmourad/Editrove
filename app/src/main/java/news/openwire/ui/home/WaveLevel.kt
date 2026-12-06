// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.ui.home

/**
 * What the thing on the air sounds like, right now, band by band — what the waveform is drawn
 * from, so the figure is the sound rather than a loop playing beside it.
 *
 * [BANDS] figures, low frequency first, each between 0 and 1. One source holds the air at a
 * time, which is already how the app behaves: a live stream, a briefing and a story read aloud
 * each close the others.
 *
 * A live stream reports the real thing: its samples are read on their way to the speaker and
 * put through a Fourier transform, so every band is measured
 * ([news.openwire.live.StreamLevel]).
 *
 * Speech read aloud cannot be. Android hands an app no audio from its own text-to-speech voice,
 * and the only way to the output mix is the microphone permission, which Editrove does not take
 * and will not. What a reading reports is therefore modelled, not measured — see
 * [speechBands] — and it is the one place in this app where the figure is an estimate of the
 * sound instead of the sound itself.
 */
object WaveLevel {

    /** Low to high. Six is what the drawing uses, one to a dune. */
    const val BANDS = 6

    fun interface Source {
        /** Fill [out] with [BANDS] figures, 0..1, lowest frequency first. */
        fun read(out: FloatArray)
    }

    @Volatile
    private var source: Source? = null

    /** Whoever starts playing takes the air; [release] only gives it up if it is still theirs. */
    fun hold(of: Source) { source = of }

    fun release(of: Source) { if (source === of) source = null }

    /** The current spectrum, or silence when nothing is playing. */
    fun read(out: FloatArray) {
        val s = source
        if (s == null) { out.fill(0f); return }
        runCatching { s.read(out) }.onFailure { out.fill(0f) }
        for (i in out.indices) {
            val v = out[i]
            out[i] = if (v.isNaN()) 0f else v.coerceIn(0f, 1f)
        }
    }
}

/**
 * A spoken word's shape across the bands — modelled, because Android gives an app no access to
 * what its own text-to-speech voice is putting out (see [WaveLevel]).
 *
 * It is built from what is actually known about the word being spoken: when it started, how
 * long it is expected to last and how much weight it carries. Energy rises and falls across the
 * word and goes quiet between words, and it is tilted the way speech is — most of the power
 * low, a second rise where the vowels sit, little at the top — with the upper bands flickering
 * faster, as consonants do.
 */
fun speechBands(out: FloatArray, at: Long, ms: Long, level: Float, loading: Boolean) {
    val t = android.os.SystemClock.elapsedRealtime() - at
    val d = ms.coerceAtLeast(120)
    val body = when {
        loading -> 0.06f
        t < 0 || t > d -> 0.05f
        else -> {
            val x = t.toFloat() / d
            (level * kotlin.math.sqrt(kotlin.math.sin(Math.PI * x).toFloat())).coerceIn(0f, 1f)
        }
    }
    // The tilt of a voice: strongest in the low-mid, thinning towards the top.
    val tilt = floatArrayOf(0.78f, 1.00f, 0.92f, 0.70f, 0.48f, 0.33f)
    val now = android.os.SystemClock.elapsedRealtime()
    for (b in out.indices) {
        // The higher the band the faster it flutters, which is roughly how consonants sit on
        // top of a vowel.
        val rate = 0.004 + 0.0032 * b
        val flutter = 0.70f + 0.30f * kotlin.math.abs(kotlin.math.sin(now * rate + b)).toFloat()
        out[b] = (body * tilt[b % tilt.size] * flutter).coerceIn(0f, 1f)
    }
}
