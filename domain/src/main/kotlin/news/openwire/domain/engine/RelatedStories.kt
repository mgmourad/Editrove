// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.domain.engine

import news.openwire.domain.model.Article

/**
 * Which other stories the reader already has are about the same subject as the one open.
 *
 * This is deliberately *not* a search. Every story the app has fetched is already in memory,
 * with its picture, its outlet and its time; asking a search engine what is related to a story
 * the reader is holding would mean a network round trip to be told about stories we could not
 * then illustrate. So the pool is the feeds themselves.
 *
 * "Related" here means: about the same thing, but not the same report. A story that scores a
 * near-identical headline is the same story from another newsroom — that belongs under the
 * other outlets, not here — so the top of the range is cut off as well as the bottom.
 */
object RelatedStories {

    /** Below this two headlines share too little to be about one subject. */
    private const val FLOOR = 0.12

    /** At or above this they are the same story, which another section already covers. */
    private const val SAME = 0.62

    /**
     * [pool] is every story loaded, from every topic; the answer is the best [max], one per
     * story and never two reports of the same one.
     */
    fun of(article: Article, pool: List<Article>, max: Int = 6): List<Article> {
        val mine = words(article.title)
        if (mine.size < 2) return emptyList()
        val myKey = FeedOrdering.storyKey(article)
        val scored = pool.asSequence()
            .filter { it.id != article.id && FeedOrdering.storyKey(it) != myKey }
            .filter { !Promotional.isPromotionalTitle(it.title) }
            .map { it to score(mine, words(it.title)) }
            .filter { (_, s) -> s >= FLOOR && s < SAME }
            // The better match first; between two equal ones, the fresher.
            .sortedWith(compareByDescending<Pair<Article, Double>> { it.second }.thenByDescending { it.first.publishedAt ?: 0L })
            .distinctBy { FeedOrdering.storyKey(it.first) }
            .toList()
        // Six headlines all from one newsroom read as that newsroom's index, not as the
        // story's neighbours, so no outlet may take more than two of the places.
        return scored.groupBy { it.first.domain ?: it.first.source.orEmpty() }
            .values.flatMap { byOutlet -> byOutlet.take(2) }
            .sortedByDescending { it.second }
            .take(max)
            .map { it.first }
    }

    private fun words(title: String): Set<String> =
        FeedWeaver.normalizeTitleForComparison(title).split(' ').filter { it.length > 2 }.toSet()

    /** Jaccard overlap of two headlines' words. */
    private fun score(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val (small, big) = if (a.size <= b.size) a to b else b to a
        val inter = small.count { it in big }
        return inter.toDouble() / (a.size + b.size - inter)
    }
}
