// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.domain.engine

import news.openwire.domain.model.Article
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchBalanceTest {

    private fun a(i: Int, source: String, title: String = "خبر رقم $i - $source") = Article(id = "a$i", title = title, source = source)

    @Test fun `an outlet named like the topic doesn't take over its search`() {
        val results = (1..91).map { a(it, "الشرق الأوسط") } +
            listOf(a(92, "اليوم السابع"), a(93, "العربية"), a(94, "الجزيرة نت"), a(95, "العربي الجديد"))
        val out = SearchBalance.balance(results, listOf("الشرق الأوسط"))
        assertEquals(4, out.size)
        assertTrue(out.none { it.source == "الشرق الأوسط" })
    }

    @Test fun `its stories that are about the term stay`() {
        val about = a(1, "الشرق الأوسط", "توترات جديدة في الشرق الأوسط - الشرق الأوسط")
        val other = a(2, "الشرق الأوسط")
        assertEquals(listOf(about), SearchBalance.withoutNameMatches(listOf(about, other), listOf("الشرق الاوسط")))
    }

    @Test fun `no outlet fills more than its share`() {
        val list = (1..20).map { a(it, "Reuters") } + (21..40).map { a(it, "Source $it") }
        val out = SearchBalance.capPerOutlet(list)
        assertEquals(8, out.count { it.source == "Reuters" }) // 20% of 40
        assertEquals(20, out.count { it.source != "Reuters" })
        assertEquals("a1", out.first().id)
    }

    @Test fun `a small search keeps a few from each`() {
        val list = (1..6).map { a(it, "AP") }
        assertEquals(SearchBalance.FLOOR, SearchBalance.capPerOutlet(list).size)
    }

    @Test fun `latin names match whatever the case`() {
        val out = SearchBalance.withoutNameMatches(listOf(a(1, "The Hill", "Senate votes - The Hill")), listOf("the hill"))
        assertTrue(out.isEmpty())
    }
}
