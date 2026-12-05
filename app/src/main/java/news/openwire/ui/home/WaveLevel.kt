// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.ui.home

/**
 * How loud the thing on the air is, right now, between 0 and 1 — what the waveform is drawn
 * from, so the figure is the sound rather than a loop playing beside it.
 *
 * One source at a time, which is already how the app behaves: a live stream, a briefing and a
 * story read aloud each close the others. A stream reports the real thing, measured off the
 * samples on their way to the speaker ([news.openwire.live.StreamLevel]). Speech reports the
 * energy of the word being spoken — Android gives an app no access to what its own text-to-speech
 * voice is putting out, and Editrove will not take the microphone permission that would be the
 * only way around that, so the word is as close to the sound as it can honestly get.
 */
object WaveLevel {
    /** Asked for the current loudness each frame; null when nothing is playing. */
    @Volatile
    private var source: (() -> Float)? = null

    /** Whoever starts playing takes the air; [release] only gives it up if it is still theirs. */
    fun hold(of: () -> Float) { source = of }

    fun release(of: () -> Float) { if (source === of) source = null }

    fun now(): Float = runCatching { source?.invoke() ?: 0f }.getOrDefault(0f).coerceIn(0f, 1f)
}

/**
 * A spoken word's swell: it rises and falls across the word and goes quiet between words, so a
 * reading looks like speech rather than a tone. [level] is the word's own weight (longer and
 * stressed words carry more), [at] when it started and [ms] how long it is expected to last.
 */
fun spokenEnvelope(at: Long, ms: Long, level: Float, loading: Boolean): Float {
    if (loading) return 0.06f
    val t = android.os.SystemClock.elapsedRealtime() - at
    val d = ms.coerceAtLeast(120)
    if (t < 0 || t > d) return 0.05f
    val x = t.toFloat() / d
    val swell = kotlin.math.sqrt(kotlin.math.sin(Math.PI * x).toFloat())
    val flutter = 0.74f + 0.26f * kotlin.math.abs(kotlin.math.sin(t / 55.0)).toFloat()
    return (level * swell * flutter).coerceIn(0f, 1f)
}
