// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.live

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import news.openwire.ui.home.WaveLevel
import java.nio.ByteBuffer

/**
 * Listens in on the samples on their way to the speaker and reports what the stream sounds like
 * band by band, so the waveform drawn for it is that stream and not an animation standing in
 * for it.
 *
 * It takes a window of samples, windows it, puts it through a Fourier transform and gathers the
 * result into [WaveLevel.BANDS] logarithmic bands from the bass to the top end — the way the
 * ear divides sound, rather than in equal slices of hertz, which would put five of six bands
 * above anything you can hear in speech.
 *
 * It only measures: every sample is passed through untouched. Nothing is recorded and nothing
 * is kept — one short window, overwritten as fast as the audio arrives — and because this reads
 * the app's own playback it needs no microphone permission.
 */
@UnstableApi
class StreamLevel : BaseAudioProcessor() {

    /** Root-mean-square of the last window, 0..1: the whole sound in one figure. */
    @Volatile
    var level: Float = 0f
        private set

    private val re = FloatArray(N)
    private val im = FloatArray(N)
    private val window = FloatArray(N)
    private var fill = 0
    private var rate = 44_100

    /** Written on the audio thread, read on the frame clock; neither waits for the other. */
    @Volatile
    private var out = FloatArray(WaveLevel.BANDS)
    private val held = FloatArray(WaveLevel.BANDS)

    /** The spectrum as it stands. Safe to call from anywhere. */
    fun bands(dst: FloatArray) {
        val src = out
        for (i in dst.indices) dst[i] = if (i < src.size) src[i] else 0f
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        // 16-bit is what the sink hands us for everything Editrove streams; anything else is
        // passed along unmeasured rather than refused, so playback is never the one that suffers.
        rate = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val from = inputBuffer.position()
        val to = inputBuffer.limit()
        if (to <= from) return
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) {
            var sum = 0.0
            var n = 0
            var i = from
            // Every frame. Taking one in four stretched the window over 93 ms of audio, so
            // the spectrum only told the drawing anything about eleven times a second and
            // everything it showed was an average of the last tenth of a second — which is
            // exactly how a figure comes to look like jelly.
            val stride = 2
            while (i + 1 < to) {
                val s = ((inputBuffer.get(i + 1).toInt() shl 8) or (inputBuffer.get(i).toInt() and 0xFF)).toShort().toInt()
                sum += s.toDouble() * s
                n++
                window[fill] = s / 32_768f
                if (++fill == N) { transform(); fill = 0 }
                i += stride
            }
            if (n > 0) {
                val rms = kotlin.math.sqrt(sum / n)
                level = (rms / 8_192.0).coerceIn(0.0, 1.0).toFloat()
            }
        }
        val outBuf = replaceOutputBuffer(to - from)
        outBuf.put(inputBuffer)
        outBuf.flip()
    }

    /** One window: Hann, transform, gather into bands, smooth, publish. */
    private fun transform() {
        for (k in 0 until N) {
            // Hann: without it the ends of the window read as a click and smear across every band.
            val w = 0.5f - 0.5f * kotlin.math.cos(2.0 * Math.PI * k / (N - 1)).toFloat()
            re[k] = window[k] * w
            im[k] = 0f
        }
        fft()
        // The band edges, in hertz, spaced the way the ear hears rather than evenly.
        val lo = 55.0
        val hi = (rate / 2.0).coerceAtMost(11_000.0)
        val step = (hi / lo).pow(1.0 / WaveLevel.BANDS)
        val binHz = rate.toDouble() / N
        var edge = lo
        for (b in 0 until WaveLevel.BANDS) {
            val next = edge * step
            val first = (edge / binHz).toInt().coerceIn(1, N / 2 - 1)
            val last = (next / binHz).toInt().coerceIn(first, N / 2 - 1)
            var acc = 0.0
            for (k in first..last) acc += kotlin.math.sqrt(re[k] * re[k] + im[k] * im[k]).toDouble()
            val mean = acc / (last - first + 1)
            // Loudness is logarithmic; shown raw, everything but the bass reads as nothing.
            val db = 20.0 * kotlin.math.log10(mean + 1e-7)
            // -62 dB to -14 dB covers quiet speech up to a loud passage.
            val v = ((db + 62.0) / 48.0).coerceIn(0.0, 1.0).toFloat()
            // Quick up, gentle down, so a beat lands on time and does not flicker away.
            // Straight up, eased down: a peak should land on the beat, and only the fall needs
            // smoothing to stop the figure flickering.
            held[b] = if (v > held[b]) v else held[b] + (v - held[b]) * 0.40f
            edge = next
        }
        out = held.copyOf()
    }

    /** Iterative radix-2 Cooley-Tukey, in place over [re] and [im]. */
    private fun fft() {
        var j = 0
        for (i in 1 until N) {
            var bit = N shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j or bit
            if (i < j) {
                var t = re[i]; re[i] = re[j]; re[j] = t
                t = im[i]; im[i] = im[j]; im[j] = t
            }
        }
        var len = 2
        while (len <= N) {
            val ang = -2.0 * Math.PI / len
            val wr = kotlin.math.cos(ang).toFloat()
            val wi = kotlin.math.sin(ang).toFloat()
            var i = 0
            while (i < N) {
                var cr = 1f
                var ci = 0f
                for (k in 0 until len / 2) {
                    val ur = re[i + k]
                    val ui = im[i + k]
                    val vr = re[i + k + len / 2] * cr - im[i + k + len / 2] * ci
                    val vi = re[i + k + len / 2] * ci + im[i + k + len / 2] * cr
                    re[i + k] = ur + vr
                    im[i + k] = ui + vi
                    re[i + k + len / 2] = ur - vr
                    im[i + k + len / 2] = ui - vi
                    val nr = cr * wr - ci * wi
                    ci = cr * wi + ci * wr
                    cr = nr
                }
                i += len
            }
            len = len shl 1
        }
    }

    override fun onFlush() { reset0() }

    override fun onReset() { reset0() }

    private fun reset0() {
        level = 0f
        fill = 0
        held.fill(0f)
        out = FloatArray(WaveLevel.BANDS)
    }

    private companion object {
        /**
         * A power of two. At 44.1 kHz this is a window of 12 ms, so the spectrum is reported
         * about eighty times a second — quick enough that the figure moves with the sound
         * rather than after it, and still long enough to tell the bands apart.
         */
        const val N = 512
    }
}

private fun Double.pow(e: Double) = Math.pow(this, e)
