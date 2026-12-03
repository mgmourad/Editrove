// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.domain.alerts

/**
 * Alerts arrive only in languages the reader reads: English (the wire services break most
 * stories), Editrove's language, the edition's, and the languages of the reader's own topics.
 * A headline in any other language (a Spanish or Dutch outlet that happened to be first on a
 * story) is left out.
 */
object AlertLanguage {

    /** The languages alerts may be written in. Codes like "en-US" count as "en". */
    fun readerLanguages(appLanguage: String, editionLanguage: String?, topicLanguages: Collection<String?> = emptyList()): Set<String> =
        (listOf("en", appLanguage, editionLanguage) + topicLanguages)
            .mapNotNull { it?.substringBefore('-')?.substringBefore('_')?.lowercase()?.takeIf(String::isNotBlank) }
            .toSet()

    /** The reader's alert languages from their settings (their visible topics included). */
    fun of(s: news.openwire.domain.model.UserSettings): Set<String> {
        val topics = news.openwire.domain.engine.TopicRegistry.buildTopics(s.edition, s.customTopics, s.hiddenTopics, s.topicOrder, s.language)
            .filter { it.isVisible }
        return readerLanguages(
            news.openwire.domain.engine.Languages.effective(s.language),
            news.openwire.domain.engine.TopicRegistry.country(s.edition.country).language,
            topics.map { news.openwire.domain.engine.Languages.feedLanguage(it.liveUrl) },
        )
    }

    // Short, common words of each language. A headline needs two more hits in one language than in any other.
    private val STOPS = mapOf(
        "en" to setOf("the", "and", "of", "to", "in", "for", "on", "with", "is", "says", "after", "over", "from", "at", "as", "by", "his", "her", "are", "was", "will", "has"),
        "fr" to setOf("de", "à", "le", "la", "les", "des", "du", "et", "pour", "dans", "une", "sur", "au", "aux", "est", "qui", "pas", "avec", "selon", "après"),
        "es" to setOf("de", "a", "el", "los", "las", "del", "y", "para", "con", "una", "por", "que", "se", "tras", "según", "sobre", "su", "sus", "al", "es"),
        "de" to setOf("der", "die", "das", "und", "mit", "für", "von", "den", "ist", "ein", "eine", "im", "auf", "nicht", "nach", "bei", "dem", "zu"),
        "nl" to setOf("de", "het", "een", "van", "en", "op", "voor", "met", "niet", "bij", "naar", "zijn", "wordt", "uit", "dat", "ook", "om"),
        "it" to setOf("il", "di", "che", "della", "per", "non", "gli", "nel", "alla", "dei", "delle", "sono", "dopo", "lo"),
        "pt" to setOf("de", "a", "o", "os", "do", "da", "dos", "das", "em", "não", "um", "uma", "com", "ao", "pelo", "pela", "após"),
    )
    private val RX_WORD = Regex("[\\p{L}']+")

    /** The language a headline is written in, or null when it can't tell. */
    fun guess(text: String): String? {
        val letters = text.count { it.isLetter() }
        if (letters == 0) return null
        if (text.count { it in '؀'..'ۿ' } * 3 > letters) return "ar"
        val words = RX_WORD.findAll(text.lowercase()).map { it.value.trim('\'') }.toList()
        val scores = STOPS.mapValues { (_, set) -> words.count { it in set } }.entries.sortedByDescending { it.value }
        val best = scores[0]
        val next = scores.getOrNull(1)?.value ?: 0
        return best.key.takeIf { best.value >= 2 && best.value - next >= 2 }
    }

    /** True unless the headline is clearly in a language outside [languages]. */
    fun readable(text: String, languages: Set<String>): Boolean = guess(text)?.let { it in languages } ?: true
}
