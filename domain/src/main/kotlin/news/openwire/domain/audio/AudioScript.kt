// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.domain.audio

import kotlinx.serialization.Serializable
import news.openwire.domain.model.BriefingDetail
import news.openwire.domain.model.Presenter

/** What a piece of narration is, editorially. */
@Serializable
enum class SegmentType {
    GREETING, INTRODUCTION, PROGRAMME_IDENTIFICATION, TRANSITION, HEADLINE, CONTEXT, SUMMARY, KEY_POINT,
    ATTRIBUTION, QUOTATION, ARTICLE_BODY, SUBHEADING,
    /** Something the listener should know about the text itself ("This is an excerpt."). */
    NOTICE,
    SIGN_OFF,
}

/**
 * The silence after a segment. Made with the speech engine's own silent utterances (no SSML),
 * so it is the same on every engine.
 */
@Serializable
enum class Pause(val ms: Long) {
    NONE(0), SHORT(200), SENTENCE(320), PARAGRAPH(480), STORY(700), SECTION(850),
}

/**
 * One thing the narrator says: written text (display form) plus the language it is read in.
 * [storyIndex] is -1 for the opening and the number of stories for the sign-off.
 */
@Serializable
data class SpeechSegment(
    val type: SegmentType,
    val text: String,
    val language: String,
    val pauseAfter: Pause = Pause.SENTENCE,
    val storyIndex: Int = -1,
)

/**
 * A briefing's words, fixed once written: pausing, resuming or skipping never rewrites them.
 * Stories are filled in as their text arrives ([stories] holds null until then).
 *
 * @param storyIds the articles, in order; a different set or order is a different briefing.
 * @param version [VERSION] of the writer that produced it; an older script is written anew.
 */
@Serializable
data class AudioBriefingScript(
    val id: String,
    val createdAt: Long,
    val language: String,
    val presenter: Presenter,
    val detail: BriefingDetail,
    val topic: String,
    val voice: String? = null,
    val storyIds: List<String>,
    val opening: List<SpeechSegment>,
    val stories: List<List<SpeechSegment>?>,
    val signOff: List<SpeechSegment>,
    val version: Int = VERSION,
) {
    /** The same stories, presenter, length and language: the script can be read again as written. */
    fun matches(language: String, presenter: Presenter, detail: BriefingDetail, storyIds: List<String>) =
        version == VERSION && this.language == language && this.presenter == presenter && this.detail == detail && this.storyIds == storyIds

    companion object {
        /** Bumped whenever the wording rules change, so stored scripts aren't reused across them. */
        const val VERSION = 2

        /** A stable id for a set of stories (the briefing's identity, also its phrase variant). */
        fun idFor(storyIds: List<String>, language: String, presenter: Presenter, detail: BriefingDetail): String =
            Integer.toHexString((storyIds.joinToString("|") + "#$language#${presenter.name}#${detail.name}").hashCode())
    }
}

/**
 * How a presenter's lines are delivered by the speech engine: a rate relative to the
 * listener's chosen speed, and a pitch kept at or very near the voice's own. Never random.
 */
enum class Delivery(val rate: Float, val pitch: Float) {
    ANCHOR(0.96f, 1.0f),
    MODERN(1.01f, 1.0f),
    CORRESPONDENT(0.98f, 1.0f),
    HOST(0.98f, 1.0f),
    /** One article read on its own (speaker button, Reader). */
    ARTICLE(0.98f, 1.0f),
    ;

    /**
     * The rate to give the engine: the listener's [speed] times this profile, adjusted for
     * [language] (Google's Arabic voices run quicker than its English ones at the same setting).
     */
    fun engineRate(speed: Float, language: String): Float = (speed * rate * (LANGUAGE_RATE[language] ?: 1f)).coerceIn(0.5f, 2.5f)

    companion object {
        private val LANGUAGE_RATE = mapOf("ar" to 0.95f)

        fun of(p: Presenter) = when (p) {
            Presenter.ANCHOR -> ANCHOR
            Presenter.MODERN -> MODERN
            Presenter.CORRESPONDENT -> CORRESPONDENT
            Presenter.CONVERSATIONAL -> HOST
        }
    }
}

/** How much of a story Editrove actually has, judged from the text itself. */
enum class ContentClass {
    /** The article's text: it may be summarised and read in full. */
    FULL_ARTICLE,
    /** Part of it (a teaser, a cut page): a shorter summary, and said to be partial when read. */
    PARTIAL_ARTICLE,
    /** Only the feed's headline and description: never presented as the article. */
    RSS_ONLY,
    /** A headline and nothing else worth reading. */
    INSUFFICIENT_CONTENT,
    ;

    companion object {
        fun of(body: String?, partial: Boolean, description: String?): ContentClass {
            val len = body?.trim()?.length ?: 0
            return when {
                len >= FULL_MIN && !partial -> FULL_ARTICLE
                len >= PARTIAL_MIN -> PARTIAL_ARTICLE
                (description?.trim()?.length ?: 0) >= 40 -> RSS_ONLY
                else -> INSUFFICIENT_CONTENT
            }
        }

        const val FULL_MIN = 500
        const val PARTIAL_MIN = 200
    }
}
