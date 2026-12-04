// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.domain.audio

/**
 * Turns segments into what is handed to the speech engine, the same way for the briefing,
 * a story card's speaker button and the Reader: one utterance per run of short lines in one
 * language (so the voice's own sentence rhythm carries them), long passages cut at sentence
 * ends, and after each utterance only the silence the engine doesn't already leave.
 *
 * The engine pauses by itself between utterances: measured on Google's on-device voices
 * (Galaxy Z Fold, en-US and ar), about 0.6 s from the end of one to the start of the next.
 * [Pause] values are the gaps a listener should hear, so [ENGINE_GAP_MS] is taken off them.
 */
object Utterances {
    /** One utterance: display text (prepare it with [SpeechText] just before speaking), its language, the silence to add after it. */
    data class Utterance(val text: String, val language: String, val silenceMs: Long, val pause: Pause)

    const val ENGINE_GAP_MS = 600L

    /**
     * @param maxChars the longest utterance (the briefing keeps them short so seeking moves by a
     *   sentence or two; a single article can use the engine's own limit).
     */
    fun of(segments: List<SpeechSegment>, maxChars: Int, engineGapMs: Long = ENGINE_GAP_MS): List<Utterance> {
        val out = ArrayList<Utterance>()
        var text = StringBuilder()
        var lang: String? = null
        var pause = Pause.NONE
        fun flush() {
            if (text.isNotBlank()) out += Utterance(text.toString().trim(), lang ?: "en", (pause.ms - engineGapMs).coerceAtLeast(0), pause)
            text = StringBuilder()
        }
        for (seg in segments) {
            val t = seg.text.trim()
            if (t.isEmpty()) continue
            val joinable = lang == seg.language && pause <= Pause.SENTENCE && text.length + t.length + 1 <= maxChars
            if (!joinable) flush()
            lang = seg.language
            if (t.length <= maxChars) {
                if (text.isNotEmpty()) text.append(' ')
                text.append(t)
            } else {
                // A long paragraph: sentence groups, no extra silence between them.
                for (sentence in SpeechText.sentences(t)) {
                    if (text.isNotEmpty() && text.length + sentence.length + 1 > maxChars) { pause = Pause.NONE; flush() }
                    if (text.isNotEmpty()) text.append(' ')
                    text.append(sentence)
                }
            }
            pause = seg.pauseAfter
        }
        flush()
        return out
    }
}
