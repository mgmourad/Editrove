// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.domain.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import news.openwire.domain.model.Article

class RelatedStoriesTest {

    private fun story(id: String, title: String, domain: String = "example.com", at: Long = 0L) =
        Article(id = id, title = title, source = domain, domain = domain, originalUrl = "https://$domain/$id", publishedAt = at)

    private val open = story("open", "Ocasio-Cortez announces plan to run for Senate in 2028", "nytimes.com")

    @Test
    fun `a story about the same subject is related`() {
        val pool = listOf(
            story("a", "Senate Democrats weigh the 2028 field after Ocasio-Cortez decision", "politico.com"),
            story("b", "Rain expected across the north west on Thursday", "weather.com"),
        )
        val out = RelatedStories.of(open, pool)
        assertEquals(listOf("a"), out.map { it.id })
    }

    @Test
    fun `the same story from another newsroom is not related — it is the same story`() {
        val pool = listOf(story("same", "Ocasio-Cortez announces plan to run for Senate in 2028", "cnn.com"))
        assertTrue(RelatedStories.of(open, pool).isEmpty())
    }

    @Test
    fun `the open story itself never comes back`() {
        assertTrue(RelatedStories.of(open, listOf(open)).isEmpty())
    }

    @Test
    fun `no newsroom takes more than two of the places`() {
        val pool = (1..6).map { story("p$it", "Senate 2028 field reshaped by Ocasio-Cortez decision, part $it", "politico.com", at = it.toLong()) } +
            story("q", "Senate Democrats regroup around the 2028 question", "apnews.com")
        val out = RelatedStories.of(open, pool)
        assertEquals(2, out.count { it.domain == "politico.com" })
        assertTrue(out.any { it.domain == "apnews.com" })
    }

    @Test
    fun `an advertisement is never a related story`() {
        val pool = listOf(story("ad", "Deals on Ocasio Cortez Senate 2028 campaign merchandise", "shop.example"))
        assertFalse(RelatedStories.of(open, pool).any { it.id == "ad" })
    }

    @Test
    fun `a headline of one word relates to nothing`() {
        assertTrue(RelatedStories.of(story("t", "Breaking"), listOf(story("u", "Breaking news from the Senate"))).isEmpty())
    }
}
