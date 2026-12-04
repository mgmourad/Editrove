// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.domain.audio

import news.openwire.domain.engine.BriefingScript
import news.openwire.domain.engine.FeedWeaver

/**
 * What is said when one article is read on its own. The speaker button on a story card and
 * the Reader's Listen card choose their text differently ([Mode]) but are spoken the same way:
 * the headline, who reported it (in the article's language), the deck when it adds something,
 * then the text paragraph by paragraph.
 */
object ArticleNarration {

    enum class Mode {
        /** A story card's speaker button: the full text, or the deck alone (never a teaser). */
        SPEAKER,
        /** The Reader's Listen card: the text as the reader shows it, called an excerpt when it is one. */
        READER,
    }

    /**
     * @param source the publisher.
     * @param via the outlet whose report was read when the publisher's page couldn't be.
     * @param deck the publisher's standfirst, or the feed's description.
     * @param body the text, paragraphs separated by blank lines.
     * @param lang the article's language (its headline's script decides; see [BriefingScript.storyLanguage]).
     */
    fun build(
        title: String,
        source: String?,
        via: String?,
        deck: String?,
        body: String?,
        partial: Boolean,
        lang: String,
        mode: Mode,
    ): List<SpeechSegment> {
        val out = mutableListOf<SpeechSegment>()
        fun add(type: SegmentType, text: String, pause: Pause = Pause.SENTENCE) { if (text.isNotBlank()) out += SpeechSegment(type, text.trim(), lang, pause, 0) }
        val headline = BriefingScript.spokenHeadline(title, source).let { if (it.isNotEmpty() && it.last() !in ".?!؟”\"…") "$it." else it }
        add(SegmentType.HEADLINE, headline, Pause.SHORT)
        source?.takeIf { it.isNotBlank() }?.let { add(SegmentType.ATTRIBUTION, BriefingScript.from(it, lang), Pause.SHORT) }
        via?.takeIf { it.isNotBlank() && !it.equals(source, true) }?.let { add(SegmentType.ATTRIBUTION, BriefingScript.via(it, lang), Pause.SHORT) }
        val paragraphs = paragraphs(body, title)
        val readBody = when (mode) {
            Mode.SPEAKER -> !partial && paragraphs.sumOf { it.length } >= 200
            Mode.READER -> paragraphs.isNotEmpty()
        }
        val opening = paragraphs.firstOrNull().orEmpty()
        AudioSummary.deck(deck, title)
            ?.takeIf { d -> !readBody || (!opening.startsWith(d.take(40)) && FeedWeaver.calculateTitleSimilarity(d, opening.take(d.length + 40)) < 0.6) }
            ?.let { add(SegmentType.CONTEXT, it, Pause.PARAGRAPH) }
        if (readBody) {
            if (partial) add(SegmentType.NOTICE, BriefingScript.excerptNotice(lang), Pause.PARAGRAPH)
            out += BriefingScript.body(paragraphs.joinToString("\n\n"), lang, 0)
            if (partial) add(SegmentType.NOTICE, BriefingScript.excerptEnd(lang), Pause.NONE)
        }
        if (out.isNotEmpty()) out[out.lastIndex] = out.last().copy(pauseAfter = Pause.NONE)
        return out
    }

    /** The story's paragraphs without page furniture, and without the headline repeated as the first line. */
    fun paragraphs(body: String?, title: String): List<String> {
        val ps = body.orEmpty().split(RX_PARAGRAPH).map { it.trim() }.filter { it.isNotEmpty() && !isChrome(it) }
        return if (ps.isNotEmpty() && FeedWeaver.calculateTitleSimilarity(ps.first(), title) >= 0.8) ps.drop(1) else ps
    }

    /** Lines a page carries around a story that are not the story: share prompts, sign-ups, credits, copyright. */
    fun isChrome(p: String): Boolean = p.length < 160 && (RX_CHROME.containsMatchIn(p) || RX_CREDIT_LINE.containsMatchIn(p))
}

private val RX_PARAGRAPH = Regex("\\n\\s*\\n")
/** "Mulvihill reported from Haddonfield, New Jersey." / "Jane Doe contributed to this report." */
private val RX_CREDIT_LINE = Regex("^[\\p{Lu}][\\p{L}.’'-]+( [\\p{Lu}][\\p{L}.’'-]+)*(,? and [\\p{Lu}][\\p{L}.’'-]+( [\\p{Lu}][\\p{L}.’'-]+)*)? (reported (from|in)|contributed( reporting)?( to this (report|story))?)\\b[^.]{0,50}\\.?$")
private val RX_CHROME = Regex(
    "^(advertisement|sponsored|share( this)?( article| story)?|sign up|subscribe|follow us|read more|related( stories| articles)?:?|" +
        "most read|recommended|copyright|©|all rights reserved|click here|listen to this article|accept (all )?cookies|we use cookies|" +
        "image (source|caption)|photo:|getty images|إعلان|اقرأ أيضاً|اقرأ المزيد|شارك|تابعونا|اشترك|جميع الحقوق محفوظة)",
    RegexOption.IGNORE_CASE,
)
