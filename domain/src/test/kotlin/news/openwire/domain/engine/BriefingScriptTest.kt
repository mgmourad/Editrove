// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.domain.engine

import java.time.LocalDateTime
import news.openwire.domain.audio.Pause
import news.openwire.domain.audio.SegmentType
import news.openwire.domain.model.BriefingDetail
import news.openwire.domain.model.Presenter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BriefingScriptTest {
    private val body = List(6) { "The council voted on the plan in paragraph ${it + 1}, adding detail about funding, routes and the timetable for construction work." }.joinToString("\n\n")
    private val story = BriefingScript.Story(
        "Council approves transit plan", "Reuters",
        summary = "The plan adds three light rail lines by 2030 and is funded by a regional sales tax.",
        body = body, id = "a1",
    )
    private val mon8 = LocalDateTime.of(2026, 11, 16, 8, 0)
    private fun text(segs: List<news.openwire.domain.audio.SpeechSegment>) = segs.joinToString(" ") { it.text }

    // ---- Openings ----

    @Test fun anchorOpensWithGreetingDateAndProgramme() {
        assertEquals(
            "Good morning. It's Monday, November 16, and this is your Top Stories briefing from Editrove. Here are the top eight headlines.",
            BriefingScript.intro("Top Stories", 8, BriefingDetail.HEADLINES, mon8),
        )
    }

    @Test fun eachPresenterOpensDifferentlyAndConcisely() {
        val all = Presenter.entries.map { BriefingScript.intro("Top Stories", 5, BriefingDetail.SUMMARIES, mon8, "en", it) }
        assertEquals(all.size, all.toSet().size)
        assertTrue(all.all { it.split(' ').size <= 30 })
        // Only the anchor and the friendly host greet; the correspondent is the shortest.
        assertFalse(all[Presenter.MODERN.ordinal].startsWith("Good"))
        assertFalse(all[Presenter.CORRESPONDENT.ordinal].startsWith("Good"))
        assertEquals("Here are the latest developments. Top Stories: five stories, with the key details.", all[Presenter.CORRESPONDENT.ordinal])
    }

    @Test fun openingIsTheSameForTheSameBriefing() {
        val a = BriefingScript.opening("Top Stories", 5, BriefingDetail.HEADLINES, mon8, "en", Presenter.MODERN, variant = 7)
        val b = BriefingScript.opening("Top Stories", 5, BriefingDetail.HEADLINES, mon8.plusMinutes(9), "en", Presenter.MODERN, variant = 7)
        assertEquals(a, b)
        assertEquals(Pause.STORY, a.last().pauseAfter)
    }

    @Test fun oneStoryIsSingular() {
        assertTrue(BriefingScript.intro("X", 1, BriefingDetail.HEADLINES, mon8).endsWith("Here are the top headline.") ||
            BriefingScript.intro("X", 1, BriefingDetail.HEADLINES, mon8).contains("the top headline"))
        assertTrue(BriefingScript.intro("X", 1, BriefingDetail.FULL, mon8, presenter = Presenter.MODERN).contains("one story, read in full"))
    }

    // ---- Arabic openings ----

    @Test fun arabicOpeningUsesSpokenTopicWordsAndAgreement() {
        val topic = BriefingScript.spokenTopic("TOP", "Top Stories", "ar")
        assertEquals("أهم الأخبار", topic)
        val s = BriefingScript.intro(topic!!, 12, BriefingDetail.HEADLINES, mon8, "ar")
        assertEquals("صباح الخير. اليوم الاثنين، السادس عشر من نوفمبر، وهذه نشرة أهم الأخبار من Editrove، وفيها اثنا عشر عنواناً.", s)
        assertTrue(BriefingScript.intro(topic, 8, BriefingDetail.SUMMARIES, mon8, "ar", Presenter.MODERN).contains("وفيها ثمانية أخبار مع أبرز تفاصيلها."))
        assertTrue(BriefingScript.intro(topic, 2, BriefingDetail.FULL, mon8, "ar", Presenter.MODERN).contains("وفيها خبران نقرؤهما كاملين."))
        assertTrue(BriefingScript.intro(topic, 1, BriefingDetail.HEADLINES, mon8, "ar", Presenter.MODERN).contains("وفيها عنوان واحد."))
        assertFalse(BriefingScript.intro(topic, 5, BriefingDetail.HEADLINES, mon8, "ar", Presenter.CORRESPONDENT).contains(Regex("[0-9]")))
    }

    @Test fun spokenTopicNeverMixesScripts() {
        assertEquals("الأخبار الدولية", BriefingScript.spokenTopic("INTERNATIONAL", "دولي", "ar"))
        // A custom English tab in an Arabic briefing: no topic rather than «نشرة My Feed».
        assertNull(BriefingScript.spokenTopic("custom-1", "My Feed", "ar"))
        assertEquals("مصر", BriefingScript.spokenTopic("custom-2", "مصر", "ar"))
        assertNull(BriefingScript.spokenTopic("custom-3", "مصر", "en"))
        assertEquals("Top Stories", BriefingScript.spokenTopic("TOP", "أهم الأخبار", "en"))
        assertTrue(BriefingScript.intro("", 5, BriefingDetail.HEADLINES, mon8, "ar").contains("نشرة الأخبار"))
    }

    // ---- Transitions ----

    private fun stories(vararg s: BriefingScript.Story) = s.toList()

    @Test fun transitionsFollowWhatIsTrueOfEachStory() {
        val local = story.copy(scope = BriefingScript.Scope.LOCAL)
        val world = story.copy(scope = BriefingScript.Scope.INTERNATIONAL)
        val list = stories(story.copy(breaking = true), local, world, story.copy(relatedToPrevious = true), story)
        val r = BriefingScript.relations(list)
        assertEquals(listOf(BriefingScript.Relation.BREAKING_NEWS, BriefingScript.Relation.DEFAULT, BriefingScript.Relation.NEW_GEOGRAPHY, BriefingScript.Relation.RELATED_UPDATE, BriefingScript.Relation.FINAL_STORY), r)
        val t = BriefingScript.transitions(list)
        assertEquals("We begin with breaking news.", t[0]?.text)
        assertEquals("Turning to international news,", t[2]?.text)
        assertEquals("In a related development,", t[3]?.text)
        assertEquals("And finally,", t[4]?.text)
    }

    @Test fun relatedNeedsTheSameSection() {
        val a = story.copy(category = BriefingScript.Category.SPORTS)
        val b = story.copy(category = BriefingScript.Category.BUSINESS, relatedToPrevious = true)
        assertEquals(BriefingScript.Relation.NEW_SECTION, BriefingScript.relations(stories(a, b))[1])
        assertEquals("In business news,", BriefingScript.transitions(stories(a, b))[1]?.text)
    }

    @Test fun ordinaryStoriesAreNotForcedTransitions() {
        val list = List(7) { story }
        val anchor = BriefingScript.transitions(list, presenter = Presenter.ANCHOR)
        // Every other ordinary story gets a lead-in; the rest go straight to the headline.
        assertEquals(listOf(true, true, false, true, false, true, true), anchor.map { it != null })
        // Never the same words twice running.
        anchor.filterNotNull().zipWithNext().forEach { (x, y) -> assertNotEquals(x.text, y.text) }
        // The correspondent: straight in, no first-story line, only "Finally".
        val corr = BriefingScript.transitions(list, presenter = Presenter.CORRESPONDENT)
        assertEquals(listOf(null, null, null, null, null, null, "Finally,"), corr.map { it?.text })
    }

    @Test fun sameSectionNeedsNoTransition() {
        val a = story.copy(category = BriefingScript.Category.SPORTS)
        assertNull(BriefingScript.transitions(stories(a, a, story.copy(category = BriefingScript.Category.BUSINESS)))[1])
    }

    @Test fun friendlyHostStartsWithTheFirstStorysSection() {
        val t = BriefingScript.transitions(stories(story.copy(category = BriefingScript.Category.ECONOMY), story), "en", Presenter.CONVERSATIONAL)
        assertEquals("Let's start with the economy.", t[0]?.text)
        assertEquals("لنبدأ بالاقتصاد.", BriefingScript.transitions(stories(story.copy(category = BriefingScript.Category.ECONOMY)), "ar", Presenter.CONVERSATIONAL)[0]?.text)
    }

    @Test fun transitionsAreDeterministic() {
        val list = List(6) { story }
        assertEquals(BriefingScript.transitions(list, variant = 3), BriefingScript.transitions(list, variant = 3))
    }

    // ---- Stories ----

    @Test fun leadInIsSaidInOneBreathWithTheHeadline() {
        val segs = BriefingScript.story(1, 5, story, BriefingDetail.HEADLINES, transition = BriefingScript.Transition("Meanwhile,", true))
        assertEquals("Meanwhile, Council approves transit plan.", segs.first().text)
        assertEquals(SegmentType.HEADLINE, segs.first().type)
        assertEquals(Pause.STORY, segs.last().pauseAfter)
    }

    @Test fun headlinesReadOneSupportingDetailAndAttribution() {
        val segs = BriefingScript.story(0, 5, story, BriefingDetail.HEADLINES)
        assertEquals(listOf("Council approves transit plan.", "Reuters reports.", "The plan adds three light rail lines by 2030 and is funded by a regional sales tax."), segs.map { it.text })
        // The same outlet as the story before isn't credited again (except by the correspondent).
        assertTrue(BriefingScript.story(1, 5, story, BriefingDetail.HEADLINES, previousSource = "Reuters").none { it.type == SegmentType.ATTRIBUTION })
        assertTrue(BriefingScript.story(1, 5, story, BriefingDetail.HEADLINES, presenter = Presenter.CORRESPONDENT, previousSource = "Reuters").any { it.text == "According to Reuters." })
    }

    @Test fun headlineDropsNewsroomLabelsAndItsOwnSourceSuffix() {
        assertEquals("Fed holds rates", BriefingScript.spokenHeadline("BREAKING: Fed holds rates - Reuters", "Reuters"))
        // A dash that is part of the headline stays.
        assertEquals("Fed holds rates — but signals cuts", BriefingScript.spokenHeadline("Fed holds rates — but signals cuts", "Reuters"))
        assertEquals("ارتفاع أسعار النفط", BriefingScript.spokenHeadline("عاجل: ارتفاع أسعار النفط", null))
    }

    @Test fun summaryIsOneReportWithoutRepeatingTheDeck() {
        val points = listOf("The plan adds three light rail lines by 2030 and is funded by a regional sales tax.", "Construction is due to start next spring in the northern suburbs.")
        val segs = BriefingScript.story(0, 5, story.copy(subtitle = story.summary, keyPoints = points), BriefingDetail.SUMMARIES)
        val said = segs.map { it.text }
        assertEquals(1, said.count { it.startsWith("The plan adds") })
        assertTrue(said.contains("Construction is due to start next spring in the northern suburbs."))
        assertFalse(said.any { it == "Here's what we know." })
    }

    @Test fun summaryOfAnRssOnlyStoryIsJustItsDescription() {
        val segs = BriefingScript.story(0, 5, story.copy(body = null, keyPoints = listOf("Invented elsewhere point that should not be read at all.")), BriefingDetail.SUMMARIES)
        assertEquals(listOf("Council approves transit plan.", "Reuters reports.", "The plan adds three light rail lines by 2030 and is funded by a regional sales tax."), segs.map { it.text })
    }

    @Test fun insufficientContentIsJustTheHeadline() {
        val segs = BriefingScript.story(0, 5, story.copy(body = null, summary = null), BriefingDetail.SUMMARIES)
        assertEquals(listOf("Council approves transit plan.", "Reuters reports."), segs.map { it.text })
    }

    @Test fun fullArticleIsReadByParagraphAndCredited() {
        val segs = BriefingScript.story(0, 5, story, BriefingDetail.FULL)
        assertEquals("Reuters reports.", segs[1].text)
        assertEquals(6, segs.count { it.type == SegmentType.ARTICLE_BODY })
        assertTrue(segs.filter { it.type == SegmentType.ARTICLE_BODY }.dropLast(1).all { it.pauseAfter == Pause.PARAGRAPH })
        assertEquals("That report from Reuters.", segs.last().text)
    }

    @Test fun partialTextIsCalledAnExcerpt() {
        val segs = BriefingScript.story(0, 5, story.copy(body = body.take(300), partial = true), BriefingDetail.FULL)
        assertTrue(segs.any { it.text == "This is an excerpt; the full article wasn't available." })
        assertEquals("That's the end of the available text.", segs.last().text)
        assertTrue(segs.none { it.text.startsWith("That report from") })
    }

    @Test fun anotherOutletsReportIsCreditedAsSuch() {
        val segs = BriefingScript.story(0, 5, story.copy(source = "The New York Times", via = "CNN"), BriefingDetail.FULL)
        assertEquals("As reported by CNN.", segs[1].text)
    }

    @Test fun otherOutletsAreNamedOnlyForBreakingOrDeveloping() {
        val merged = story.copy(alsoReportedBy = listOf("AP", "BBC News", "CNN"))
        assertTrue(BriefingScript.story(1, 5, merged, BriefingDetail.HEADLINES).none { it.text.contains("AP") })
        assertEquals("Other outlets, including AP and BBC News, are also reporting this.", BriefingScript.story(1, 5, merged.copy(developing = true), BriefingDetail.HEADLINES).last().text)
    }

    @Test fun developingIsSaidOnlyWhenLabelled() {
        assertTrue(BriefingScript.story(0, 3, story.copy(developing = true), BriefingDetail.HEADLINES).any { it.text == "This is a developing story." })
        assertTrue(BriefingScript.story(0, 3, story, BriefingDetail.HEADLINES).none { it.text.contains("developing") })
    }

    @Test fun aStoryInAnotherLanguageIsReadInItsOwn() {
        val ar = story.copy(title = "ارتفاع أسعار النفط", language = "ar")
        val segs = BriefingScript.story(1, 3, ar, BriefingDetail.HEADLINES, "en", transition = BriefingScript.Transition("Meanwhile,", true))
        assertEquals("Meanwhile,", segs[0].text); assertEquals("en", segs[0].language)
        assertEquals("ar", segs[1].language)
        assertEquals("ar", BriefingScript.storyLanguage("ارتفاع أسعار النفط", "en", "en"))
        assertEquals("en", BriefingScript.storyLanguage("Oil rises", "ar", "ar"))
    }

    // ---- Sign-off ----

    @Test fun signOffIsOnePresenterCloseWithoutRepeats() {
        val night = LocalDateTime.of(2026, 11, 16, 23, 0)
        assertEquals("That's your Top Stories briefing from Editrove. Thank you for listening. Good night.", BriefingScript.outro("Top Stories", "en", Presenter.ANCHOR, night))
        assertEquals("That's the latest. You're all caught up.", BriefingScript.outro("Top Stories", "en", Presenter.MODERN, night))
        assertEquals("For updates on the breaking story, check back with Editrove. Those are the latest developments at this hour.",
            BriefingScript.outro("Top Stories", "en", Presenter.CORRESPONDENT, night, breaking = true))
        for (p in Presenter.entries) for (h in listOf(8, 14, 19, 23)) {
            val s = BriefingScript.outro("X", "en", p, LocalDateTime.of(2026, 11, 16, h, 0))
            assertTrue(s, Regex("(?i)thank").findAll(s).count() <= 1)
        }
    }

    @Test fun arabicSignOffNamesThePartOfTheDay() {
        assertEquals("بهذا نصل إلى ختام موجز الليلة. شكراً لحسن استماعكم. تصبحون على خير.",
            BriefingScript.outro("أهم الأخبار", "ar", Presenter.ANCHOR, LocalDateTime.of(2026, 11, 16, 23, 0)))
    }

    @Test fun everyLanguageHasEveryPresenter() {
        val now = LocalDateTime.of(2026, 11, 16, 20, 0)
        for (lang in listOf("en", "ar", "fr", "es", "de")) for (p in Presenter.entries) {
            assertTrue(BriefingScript.intro("X", 5, BriefingDetail.SUMMARIES, now, lang, p).isNotBlank())
            assertTrue(BriefingScript.outro("X", lang, p, now, breaking = true).isNotBlank())
            val list = List(5) { story.copy(scope = BriefingScript.Scope.entries[it % 3], category = BriefingScript.Category.entries[it]) }
            val t = BriefingScript.transitions(list, lang, p)
            list.forEachIndexed { i, s -> for (d in BriefingDetail.entries) assertTrue(BriefingScript.story(i, 5, s, d, lang, p, t[i]).isNotEmpty()) }
        }
    }
}
