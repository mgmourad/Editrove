// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.domain.engine

import news.openwire.domain.model.Article

/**
 * Keeps a custom topic's Google News search from being one outlet's front page.
 *
 * Google News matches a search against publishers' names as well as their stories: a topic
 * called "الشرق الأوسط" (the Middle East) came back 91 of 100 from the newspaper of that name,
 * Asharq Al-Awsat, whatever its stories were about. So results from an outlet whose name *is*
 * one of the search terms are dropped unless the headline itself says the term, and no single
 * outlet may fill more than a fair share of the search's stories.
 */
object SearchBalance {

    /** At most this share of a search's stories from one outlet (never fewer than [FLOOR]). */
    const val MAX_SHARE = 0.2

    const val FLOOR = 3

    private val RX_MARKS = Regex("[\\p{Mn}\\u0640]") // Arabic diacritics and tatweel
    private val RX_PUNCT = Regex("[^\\p{L}\\p{N}\\s]")
    private val RX_SPACE = Regex("\\s+")

    /** Lower-case, no diacritics or punctuation, single spaces; alef/ya/ta-marbuta forms unified. */
    fun normalize(text: String?): String = text.orEmpty().lowercase()
        .replace(RX_MARKS, "")
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ى', 'ي').replace('ة', 'ه')
        .replace(RX_PUNCT, " ").replace(RX_SPACE, " ").trim()

    /** The headline without Google's " - Publisher" ending. */
    private fun headline(a: Article): String {
        val src = a.source?.trim().orEmpty()
        val t = a.title.trim()
        return if (src.isNotEmpty() && t.endsWith(src)) t.removeSuffix(src).trimEnd(' ', '-', '–', '—', '|') else t
    }

    /** Stories found only because their outlet is named like a search term. */
    fun withoutNameMatches(articles: List<Article>, terms: List<String>): List<Article> {
        val names = terms.map(::normalize).filter { it.isNotEmpty() }.toSet()
        if (names.isEmpty()) return articles
        return articles.filterNot { a ->
            val outlet = normalize(a.source)
            outlet in names && names.none { normalize(headline(a)).contains(it) }
        }
    }

    /** No outlet beyond its fair share; the order is kept and each outlet keeps its first stories. */
    fun capPerOutlet(articles: List<Article>, share: Double = MAX_SHARE, floor: Int = FLOOR): List<Article> {
        val cap = maxOf(floor, (articles.size * share).toInt())
        val counts = HashMap<String, Int>()
        return articles.filter { a ->
            val key = normalize(a.source ?: a.domain).ifEmpty { return@filter true }
            val n = counts.getOrDefault(key, 0)
            counts[key] = n + 1
            n < cap
        }
    }

    /** Both, for a custom topic's search: [terms] are its keywords, or its name when it has none. */
    fun balance(articles: List<Article>, terms: List<String>): List<Article> =
        capPerOutlet(withoutNameMatches(articles, terms))
}
