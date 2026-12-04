// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.domain.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Video Moments follow each tab: its sources, its language, its subject. */
class TopicVideosTest {
    private val now = 1_800_000_000_000L
    private fun v(id: String, title: String, channel: String) = ShortVideo(id, title, channel, null, now - 3_600_000L, VideoChannel.Kind.NEWS)
    private val me = VideoCatalog.Query("CUSTOM_T1_1", true, setOf("aljazeera.net", "www.alarabiya.net"), "ar", "الشرق الأوسط", listOf("الشرق الأوسط", "مصر"))

    @Test fun anArabicTopicDrawsOnArabicChannelsAndItsSources() {
        val chans = VideoCatalog.channelsFor(me)
        assertTrue(chans.isNotEmpty() && chans.all { it.lang == "ar" })
        assertTrue(chans.any { it.name == "الجزيرة" } && chans.any { it.name == "العربية" })
    }

    @Test fun ownSourcesAlwaysOthersOnlyWhenOnTopic() {
        val picked = VideoCatalog.pick(me, listOf(
            v("a", "غارات جديدة على غزة", "الجزيرة"),                // its own source: kept
            v("b", "الأسهم الأوروبية تتراجع", "سكاي نيوز عربية"),      // another channel, off topic: dropped
            v("c", "رئيس مصر يستقبل وفدا", "سكاي نيوز عربية"),         // another channel, a keyword: kept
            v("d", "توترات في الشرق الاوسط", "DW عربية"),               // the name, alef folded: kept
        ), now).map { it.id }.toSet()
        assertEquals(setOf("a", "c", "d"), picked)
    }

    @Test fun englishCustomTopicsKeepToTheirWords() {
        val q = VideoCatalog.Query("CUSTOM_NVIDIA_1", true, emptySet(), "en", "Nvidia", listOf("Nvidia", "GPU"))
        assertTrue(VideoCatalog.channelsFor(q).none { it.lang == "ar" })
        val picked = VideoCatalog.pick(q, listOf(v("x", "Nvidia stock jumps on earnings", "CNBC"), v("y", "Storm hits Florida", "CNBC")), now)
        assertEquals(listOf("x"), picked.map { it.id })
    }

    @Test fun builtInTabsKeepTheirChannelsInTheirLanguage() {
        val q = VideoCatalog.Query("SPORTS", false, emptySet(), "en")
        val chans = VideoCatalog.channelsFor(q)
        assertTrue(chans.isNotEmpty() && chans.all { it.lang == "en" && (it.kind == VideoChannel.Kind.SPORTS || "SPORTS" in it.topics) })
        assertFalse(VideoCatalog.channelOf(VideoCatalog.CHANNELS.first { it.lang == "ar" && it.domain == "bbc.com/arabic" }, setOf("cnn.com")))
        assertTrue(VideoCatalog.channelOf(VideoCatalog.CHANNELS.first { it.domain == "bbc.com/arabic" }, setOf("bbc.com")))
    }

    @Test fun cnnArabicIsNotCnn() {
        val q = VideoCatalog.Query("CUSTOM_T1_1", true, setOf("arabic.cnn.com", "aawsat.com"), "ar", "الشرق الأوسط")
        val names = VideoCatalog.channelsFor(q).map { it.name }
        assertTrue("CNN بالعربية" in names)
        assertFalse("CNN" in names)
        // English CNN's videos are not "own" in that tab, so off-topic ones stay out.
        assertTrue(VideoCatalog.pick(q, listOf(v("e", "Storm hits Florida", "CNN")), now).isEmpty())
    }

    @Test fun aSubdomainWithoutItsOwnChannelUsesItsParents() {
        val q = VideoCatalog.Query("CUSTOM_X_1", true, setOf("edition.cnn.com"), "en", "World")
        assertTrue(VideoCatalog.ownChannels(q).any { it.name == "CNN" })
    }
}
