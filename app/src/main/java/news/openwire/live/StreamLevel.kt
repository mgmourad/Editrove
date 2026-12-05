// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.live

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer

/**
 * Listens in on the samples on their way to the speaker and keeps their loudness, so the
 * waveform drawn for a live stream is that stream and not an animation standing in for it.
 *
 * It only measures: every sample is passed through untouched. Nothing is recorded, nothing is
 * kept — one number, overwritten as fast as the audio arrives — and because this reads the
 * app's own playback it needs no microphone permission.
 */
@UnstableApi
class StreamLevel : BaseAudioProcessor() {

    /** Root-mean-square of the last buffer, scaled to 0..1 against a loud broadcast. */
    @Volatile
    var level: Float = 0f
        private set

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        // 16-bit is what the sink hands us for everything Editrove streams; anything else is
        // passed along unmeasured rather than refused, so playback is never the one that suffers.
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val from = inputBuffer.position()
        val to = inputBuffer.limit()
        if (to <= from) return
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) {
            var sum = 0.0
            var n = 0
            // Every eighth frame is plenty for a meter and keeps this off the audio thread's back.
            var i = from
            val stride = 2 * 8
            while (i + 1 < to) {
                val s = ((inputBuffer.get(i + 1).toInt() shl 8) or (inputBuffer.get(i).toInt() and 0xFF)).toShort().toInt()
                sum += s.toDouble() * s
                n++
                i += stride
            }
            if (n > 0) {
                // Against a quarter of full scale: speech and broadcast music sit near the top
                // of the figure without a loud passage pinning it there.
                val rms = kotlin.math.sqrt(sum / n)
                level = (rms / 8_192.0).coerceIn(0.0, 1.0).toFloat()
            }
        }
        val out = replaceOutputBuffer(to - from)
        out.put(inputBuffer)
        out.flip()
    }

    override fun onFlush() { level = 0f }

    override fun onReset() { level = 0f }
}
