// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.domain.audio

import news.openwire.domain.engine.FeedWeaver
import news.openwire.domain.engine.Summarizer

/**
 * The spoken summary of a story: one short report built only from the story's own sentences
 * (its deck, then the key points Editrove's on-device summariser picked from the article),
 * never invented and never saying the same thing twice. There is no generative model in
 * Editrove, so nothing here is rewritten: sentences are chosen, cleaned and ordered.
 *
 * How much is said follows what Editrove actually has ([ContentClass]): a full article gives
 * up to three sentences, a short or partial one fewer, a feed description only its own words.
 *
 * Results are cached by story, content, language and [VERSION], so the briefing, a replay and
 * the Reader don't summarise the same article twice.
 */
object AudioSummary {
    /** Bumped when the selection rules change. */
    const val VERSION = 1

    private const val MAX_WORDS = 80
    private val cache = object : LinkedHashMap<String, List<String>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<String>>?) = size > 200
    }

    /**
     * Up to three sentences: the deck when it adds to the headline, then key points that add
     * to both. [keyPoints] are reused when given (the Reader's Summary box); otherwise they are
     * worked out here, once.
     */
    fun of(
        id: String?,
        title: String,
        deck: String?,
        body: String?,
        keyPoints: List<String>,
        content: ContentClass,
        lang: String,
    ): List<String> {
        val key = "${id ?: title}|${(deck.orEmpty() + body.orEmpty() + keyPoints.joinToString()).hashCode()}|$lang|$VERSION|${content.name}"
        synchronized(cache) { cache[key]?.let { return it } }
        val result = compute(title, deck, body, keyPoints, content)
        synchronized(cache) { cache[key] = result }
        return result
    }

    private fun compute(title: String, deck: String?, body: String?, keyPoints: List<String>, content: ContentClass): List<String> {
        if (content == ContentClass.INSUFFICIENT_CONTENT) return emptyList()
        val max = when (content) {
            ContentClass.FULL_ARTICLE -> if ((body?.length ?: 0) < 1500) 2 else 3
            ContentClass.PARTIAL_ARTICLE -> 2
            else -> 2
        }
        val candidates = mutableListOf<String>()
        candidates += deckSentences(deck)
        if (content == ContentClass.FULL_ARTICLE || content == ContentClass.PARTIAL_ARTICLE) {
            val points = keyPoints.ifEmpty { body?.let { Summarizer.keyPoints(it, 3) }.orEmpty() }
            candidates += points
        }
        val picked = mutableListOf<String>()
        var words = 0
        for (raw in candidates) {
            if (picked.size >= max) break
            val s = finish(raw) ?: continue
            if (isTeaser(s)) continue
            // A quotation on its own, with nobody named as saying it, is no summary.
            if (s.first() in "“\"‘«") continue
            if (FeedWeaver.calculateTitleSimilarity(s, title) >= 0.6) continue
            if (picked.any { FeedWeaver.calculateTitleSimilarity(it, s) >= 0.5 || it.contains(s) || s.contains(it) }) continue
            val w = s.split(' ').size
            if (picked.isNotEmpty() && words + w > MAX_WORDS) break
            picked += s
            words += w
        }
        return picked
    }

    /**
     * One short sentence to follow a headline in a headlines briefing: the deck's first
     * sentence, when it says something the headline doesn't and isn't a teaser.
     */
    fun supportingDetail(title: String, deck: String?): String? {
        val s = deckSentences(deck).firstOrNull()?.let(::finish) ?: return null
        if (s.length > 220 || isTeaser(s)) return null
        if (FeedWeaver.calculateTitleSimilarity(s, title) >= 0.6) return null
        return s
    }

    /** The deck (at most two sentences) when it isn't the headline again. */
    fun deck(deck: String?, title: String): String? {
        val sentences = deckSentences(deck).mapNotNull(::finish).filterNot(::isTeaser)
        val text = sentences.joinToString(" ").takeIf { it.length >= 20 } ?: return null
        return text.takeIf { FeedWeaver.calculateTitleSimilarity(it, title) < 0.7 }
    }

    private fun deckSentences(deck: String?): List<String> {
        val d = deck?.let(::flatten)?.takeIf { it.length >= 20 } ?: return emptyList()
        return SpeechText.sentences(d).take(2)
    }

    private fun flatten(t: String) = t.replace(RX_WS, " ").trim()

    /** A complete sentence for the ear, or null when it's too short to stand on its own. */
    private fun finish(s: String): String? {
        val t = flatten(s).trim('•', '-', ' ')
        if (t.length < 25) return null
        return if (t.last() in ".!?؟”\"…") t else "$t."
    }

    /** "Here's what you need to know", "Read more", "Sign up…", a question to tease a click. */
    fun isTeaser(s: String): Boolean = RX_TEASER.containsMatchIn(s) || s.trimEnd().endsWith("?") || s.trimEnd().endsWith("؟")
}

private val RX_WS = Regex("\\s+")
private val RX_TEASER = Regex(
    "^(here'?s|here is|here are|watch|listen|sign up|subscribe|click|read (more|on)|find out|everything you need|what you need to know|" +
        "إليك|شاهد|اقرأ|تابع|اشترك)|(read more|click here|sign up|subscribe|newsletter|اقرأ المزيد|اشترك)",
    RegexOption.IGNORE_CASE,
)
