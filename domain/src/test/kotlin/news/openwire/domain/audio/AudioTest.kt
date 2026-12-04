// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.domain.audio

import kotlinx.serialization.json.Json
import news.openwire.domain.model.BriefingDetail
import news.openwire.domain.model.Presenter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArabicNumbersTest {
    private fun news(n: Long) = ArabicNumbers.counted(n, ArabicNumbers.NEWS)

    @Test fun countedNounAgreesWithTheNumber() {
        assertEquals("خبر واحد", news(1))
        assertEquals("خبران", news(2))
        assertEquals("ثلاثة أخبار", news(3))
        assertEquals("عشرة أخبار", news(10))
        assertEquals("أحد عشر خبراً", news(11))
        assertEquals("اثنا عشر خبراً", news(12))
        assertEquals("خمسة عشر خبراً", news(15))
        assertEquals("عشرون خبراً", news(20))
        assertEquals("واحد وعشرون خبراً", news(21))
        assertEquals("ثلاثة وعشرون خبراً", news(23))
        assertEquals("مئة خبر", news(100))
        assertEquals("مئة وخمسة أخبار", news(105))
        assertEquals("مئتان وأحد عشر خبراً", news(211))
    }

    @Test fun feminineNounsTakeTheOppositeForm() {
        val story = ArabicNumbers.STORY
        assertEquals("قصة واحدة", ArabicNumbers.counted(1, story))
        assertEquals("ثلاث قصص", ArabicNumbers.counted(3, story))
        assertEquals("إحدى عشرة قصةً", ArabicNumbers.counted(11, story))
        assertEquals("اثنتا عشرة قصةً", ArabicNumbers.counted(12, story))
        assertEquals("ثلاث عشرة قصةً", ArabicNumbers.counted(13, story))
        assertEquals("ثلاث وعشرون قصةً", ArabicNumbers.counted(23, story))
    }

    @Test fun largeNumbers() {
        assertEquals("ألفان وستة وعشرون", ArabicNumbers.cardinal(2026))
        assertEquals("ألف", ArabicNumbers.cardinal(1000))
        assertEquals("ثلاثة آلاف", ArabicNumbers.cardinal(3000))
        assertEquals("أحد عشر ألفاً", ArabicNumbers.cardinal(11_000))
        assertEquals("مئة ألف", ArabicNumbers.cardinal(100_000))
        assertEquals("مليونان", ArabicNumbers.cardinal(2_000_000))
        assertEquals("ثلاثة مليارات دولار", ArabicNumbers.counted(3, ArabicNumbers.BILLION) + " دولار")
        assertEquals("صفر", ArabicNumbers.cardinal(0))
    }

    @Test fun decimalsPercentagesOrdinals() {
        assertEquals("ثلاثة فاصل خمسة", ArabicNumbers.decimal("3.5"))
        assertEquals("ثلاثة فاصل صفر خمسة", ArabicNumbers.decimal("3.05"))
        assertEquals("خمسة وعشرون في المئة", ArabicNumbers.percent("25"))
        assertEquals("ثلاثة فاصل خمسة", ArabicNumbers.decimal("٣٫٥"))
        assertEquals("الأول", ArabicNumbers.ordinal(1))
        assertEquals("الحادي عشر", ArabicNumbers.ordinal(11))
        assertEquals("العشرون", ArabicNumbers.ordinal(20))
        assertEquals("الحادي والثلاثون", ArabicNumbers.ordinal(31))
        assertEquals("الأولى", ArabicNumbers.ordinal(1, feminine = true))
    }
}

class SpeechTextTest {
    @Test fun englishNumbersAndMoneyAreSaidInListeningOrder() {
        assertEquals("Inflation rose 3.5 percent.", SpeechText.prepare("Inflation rose 3.5%.", "en"))
        assertEquals("The deal is worth 2.4 billion dollars.", SpeechText.prepare("The deal is worth $2.4 billion.", "en"))
        assertEquals("It costs 1 dollar, or 40 euros.", SpeechText.prepare("It costs $1, or €40.", "en"))
    }

    @Test fun abbreviationsDontSplitSentences() {
        val t = SpeechText.prepare("U.S. officials met Mr. Smith in Washington, D.C. on Monday. Talks continue.", "en")
        assertEquals("US officials met Mr Smith in Washington, DC on Monday. Talks continue.", t)
        assertEquals(2, SpeechText.sentences(t).size)
    }

    @Test fun pageLeftoversGo() {
        assertEquals("Read the report.", SpeechText.prepare("Read the report https://example.com/x [Photo: AP].", "en").replace(" .", "."))
        assertFalse(SpeechText.prepare("Contact news@example.com for tips.", "en").contains("@"))
    }

    @Test fun arabicMoneyPercentAndNames() {
        assertEquals("ارتفع التضخم بنسبة ثلاثة فاصل خمسة في المئة.", SpeechText.prepare("ارتفع التضخم بنسبة 3.5%.", "ar"))
        assertEquals("صفقة بقيمة ثلاثة مليارات دولار.", SpeechText.prepare("صفقة بقيمة $3 billion.", "ar"))
        assertEquals("صفقة بقيمة خمسمئة دولار.", SpeechText.prepare("صفقة بقيمة $500.", "ar"))
        assertEquals("بحسب رويترز وحلف الناتو.", SpeechText.prepare("بحسب Reuters وحلف NATO.", "ar"))
        assertEquals("من بي بي سي نيوز.", SpeechText.prepare("من BBC News.", "ar"))
        assertEquals("من إيديتروف", SpeechText.prepare("من Editrove", "ar"))
        assertEquals("نسبة خمسة وعشرين في المئة", SpeechText.prepare("نسبة ٢٥٪", "ar"))
    }

    @Test fun arabicSentencesSplitOnArabicQuestionMarks() {
        assertEquals(2, SpeechText.sentences("ما الذي حدث؟ تفاصيل الخبر.").size)
    }

    @Test fun displayTextUntouchedWithoutNumbers() {
        assertEquals("Fed holds rates steady.", SpeechText.prepare("Fed holds rates steady.", "en"))
    }
}

class AudioSummaryTest {
    private val body = "x".repeat(2000)

    @Test fun teasersAreNotRead() {
        assertNull(AudioSummary.supportingDetail("Fed holds rates", "Here's what you need to know about the decision."))
        assertNull(AudioSummary.supportingDetail("Fed holds rates", "Will the Fed cut rates next month?"))
        assertEquals("The central bank kept its benchmark rate at 4.5 percent.", AudioSummary.supportingDetail("Fed holds rates", "The central bank kept its benchmark rate at 4.5 percent. More follows."))
    }

    @Test fun shortArticlesGetShortSummaries() {
        val points = listOf("First point that is long enough to be read aloud.", "Second point that is quite different from the first.", "Third point about another aspect entirely of the story.")
        assertEquals(2, AudioSummary.of("s1", "Headline", null, "y".repeat(800), points, ContentClass.FULL_ARTICLE, "en").size)
        assertEquals(3, AudioSummary.of("s2", "Headline", null, body, points, ContentClass.FULL_ARTICLE, "en").size)
    }

    @Test fun summariesAreCached() {
        val a = AudioSummary.of("s3", "Headline", "A deck sentence that adds to the headline.", body, emptyList(), ContentClass.FULL_ARTICLE, "en")
        val b = AudioSummary.of("s3", "Headline", "A deck sentence that adds to the headline.", body, emptyList(), ContentClass.FULL_ARTICLE, "en")
        assertTrue(a === b)
    }

    @Test fun emptyOrMalformedMaterialFallsBackToNothing() {
        assertTrue(AudioSummary.of("s4", "Headline", "", "", listOf("", "  ", "short"), ContentClass.FULL_ARTICLE, "en").isEmpty())
        assertTrue(AudioSummary.of("s5", "Headline", null, null, emptyList(), ContentClass.INSUFFICIENT_CONTENT, "en").isEmpty())
    }
}

class ContentClassTest {
    @Test fun classifiesFromTheTextItself() {
        assertEquals(ContentClass.FULL_ARTICLE, ContentClass.of("x".repeat(800), false, null))
        assertEquals(ContentClass.PARTIAL_ARTICLE, ContentClass.of("x".repeat(800), true, null))
        assertEquals(ContentClass.PARTIAL_ARTICLE, ContentClass.of("x".repeat(300), false, null))
        assertEquals(ContentClass.RSS_ONLY, ContentClass.of(null, false, "A feed description of reasonable length here."))
        assertEquals(ContentClass.INSUFFICIENT_CONTENT, ContentClass.of(null, false, "Short."))
    }
}

class ArticleNarrationTest {
    private val body = List(4) { "Paragraph ${it + 1} of the story, with enough words to be a real paragraph of reporting." }.joinToString("\n\n")

    @Test fun speakerReadsHeadlineSourceDeckAndText() {
        val segs = ArticleNarration.build("Fed holds rates", "Reuters", null, "The central bank kept its benchmark rate unchanged.", body, false, "en", ArticleNarration.Mode.SPEAKER)
        assertEquals(listOf("Fed holds rates.", "From Reuters.", "The central bank kept its benchmark rate unchanged."), segs.take(3).map { it.text })
        assertEquals(4, segs.count { it.type == SegmentType.ARTICLE_BODY })
    }

    @Test fun sourceIsSaidInTheArticlesLanguage() {
        val segs = ArticleNarration.build("ارتفاع أسعار النفط", "الشرق الأوسط", null, null, null, false, "ar", ArticleNarration.Mode.SPEAKER)
        assertEquals("من الشرق الأوسط.", segs[1].text)
        assertTrue(segs.all { it.language == "ar" })
    }

    @Test fun readerSaysAnExcerptIsAnExcerptAndCreditsTheOtherOutlet() {
        val segs = ArticleNarration.build("Fed holds rates", "The New York Times", "CNN", null, body, true, "en", ArticleNarration.Mode.READER)
        assertTrue(segs.any { it.text == "As reported by CNN." })
        assertTrue(segs.any { it.text == "This is an excerpt; the full article wasn't available." })
        assertEquals("That's the end of the available text.", segs.last().text)
        // The speaker button never reads a teaser.
        assertTrue(ArticleNarration.build("Fed holds rates", "NYT", null, null, body, true, "en", ArticleNarration.Mode.SPEAKER).none { it.type == SegmentType.ARTICLE_BODY })
    }

    @Test fun pageFurnitureAndRepeatedHeadlineAreDropped() {
        val messy = "Fed holds rates\n\nShare this article\n\n$body\n\nCopyright 2026 Reuters. All rights reserved."
        val ps = ArticleNarration.paragraphs(messy, "Fed holds rates")
        assertEquals(4, ps.size)
    }

    @Test fun deckIsNotReadTwice() {
        val b = "The central bank kept its benchmark rate unchanged, officials said on Wednesday.\n\n$body"
        val segs = ArticleNarration.build("Fed holds rates", "Reuters", null, "The central bank kept its benchmark rate unchanged, officials said on Wednesday.", b, false, "en", ArticleNarration.Mode.SPEAKER)
        assertEquals(1, segs.count { it.text.startsWith("The central bank") })
    }
}

class AudioScriptTest {
    @Test fun scriptRoundTripsAndMatchesOnlyTheSameBriefing() {
        val s = AudioBriefingScript(
            id = "x", createdAt = 1L, language = "ar", presenter = Presenter.MODERN, detail = BriefingDetail.SUMMARIES, topic = "أهم الأخبار",
            storyIds = listOf("a", "b"), opening = listOf(SpeechSegment(SegmentType.INTRODUCTION, "إليكم آخر المستجدات.", "ar")),
            stories = listOf(null, listOf(SpeechSegment(SegmentType.HEADLINE, "عنوان.", "ar", Pause.STORY, 1))), signOff = emptyList(),
        )
        val back = Json.decodeFromString(AudioBriefingScript.serializer(), Json.encodeToString(AudioBriefingScript.serializer(), s))
        assertEquals(s, back)
        assertTrue(back.matches("ar", Presenter.MODERN, BriefingDetail.SUMMARIES, listOf("a", "b")))
        assertFalse(back.matches("ar", Presenter.MODERN, BriefingDetail.SUMMARIES, listOf("b", "a")))
        assertFalse(back.matches("en", Presenter.MODERN, BriefingDetail.SUMMARIES, listOf("a", "b")))
    }

    @Test fun deliveryProfilesStayInTheirRanges() {
        assertTrue(Delivery.ANCHOR.rate in 0.94f..0.98f)
        assertTrue(Delivery.MODERN.rate in 0.98f..1.03f)
        assertTrue(Delivery.CORRESPONDENT.rate in 0.96f..1.00f)
        assertTrue(Delivery.HOST.rate in 0.96f..1.00f)
        assertTrue(Delivery.entries.all { it.pitch in 0.98f..1.02f })
        assertEquals(2.5f, Delivery.MODERN.engineRate(9f, "en"))
    }

    @Test fun pausesAreInTheirRanges() {
        assertTrue(Pause.SHORT.ms in 150..250)
        assertTrue(Pause.SENTENCE.ms in 250..400)
        assertTrue(Pause.PARAGRAPH.ms in 400..550)
        assertTrue(Pause.STORY.ms in 550..800)
        assertTrue(Pause.SECTION.ms in 650..1000)
    }
}

class SpeechCaseTest {
    @Test fun arabicNumbersAfterPrepositionsAreGenitive() {
        assertEquals("تحسن بنسبة عشرين في المئة", SpeechText.prepare("تحسن بنسبة 20%", "ar"))
        assertEquals("خطة بقيمة اثنين فاصل أربعة مليار دولار", SpeechText.prepare("خطة بقيمة $2.4 billion", "ar"))
        assertEquals("ارتفع إلى ثلاثة فاصل خمسة في المئة", SpeechText.prepare("ارتفع إلى 3.5%", "ar"))
        assertEquals("التضخم خمسة وعشرون في المئة", SpeechText.prepare("التضخم 25%", "ar"))
        assertEquals("بنسبة خمسة وعشرين في المئة", SpeechText.prepare("بنسبة 25%", "ar"))
    }

    @Test fun englishMoneyAsAnAdjectiveIsLeftToTheEngine() {
        assertEquals("Council approves $2.4 billion transit plan.", SpeechText.prepare("Council approves $2.4 billion transit plan.", "en"))
        assertEquals("A deal worth 2.4 billion dollars in cash.", SpeechText.prepare("A deal worth $2.4 billion in cash.", "en"))
    }
}

class DeviceFindingsTest {
    @Test fun initialsDontEndSentences() {
        assertEquals(1, SpeechText.sentences("He beat Republican R. Brad Finstad by 317 votes.").size)
    }

    @Test fun datelinesGo() {
        assertEquals("North Korean leader Kim Jong Un returned home.", SpeechText.prepare("SEOUL: North Korean leader Kim Jong Un returned home.", "en"))
        assertEquals("Officials said on Monday.", SpeechText.prepare("WASHINGTON (Reuters) - Officials said on Monday.", "en"))
    }

    @Test fun outletTaglinesGo() {
        assertEquals("ABC News", news.openwire.domain.engine.BriefingScript.outletName("ABC News - Breaking News, Latest News and Videos"))
        assertEquals("Reuters", news.openwire.domain.engine.BriefingScript.outletName("Reuters"))
    }

    @Test fun bareQuotesAreNotSummaryPoints() {
        val pts = listOf("“It is so that girls can compete with and against girls that we have girls sports teams.”", "The measure passed with 56 percent of the vote in November.")
        assertEquals(listOf("The measure passed with 56 percent of the vote in November."), AudioSummary.of("q1", "Judge halts ban", null, "z".repeat(900), pts, ContentClass.FULL_ARTICLE, "en"))
    }
}

class UtterancesTest {
    private fun seg(t: String, lang: String = "en", p: Pause = Pause.SENTENCE) = SpeechSegment(SegmentType.SUMMARY, t, lang, p)

    @Test fun shortLinesRunTogetherAndPausesAllowForTheEngine() {
        val u = Utterances.of(listOf(seg("Headline."), seg("Reuters reports."), seg("A detail.", p = Pause.STORY), seg("Next headline.")), 320)
        assertEquals(listOf("Headline. Reuters reports. A detail.", "Next headline."), u.map { it.text })
        assertEquals(Pause.STORY.ms - Utterances.ENGINE_GAP_MS, u[0].silenceMs)
    }

    @Test fun languageChangesAndParagraphsBreakUtterances() {
        val u = Utterances.of(listOf(seg("Meanwhile,", p = Pause.SHORT), seg("خبر.", "ar"), seg("Para one.", p = Pause.PARAGRAPH), seg("Para two.")), 320)
        assertEquals(listOf("Meanwhile,", "خبر.", "Para one.", "Para two."), u.map { it.text })
    }

    @Test fun longPassagesAreCutAtSentences() {
        val long = List(20) { "Sentence number $it is here." }.joinToString(" ")
        val u = Utterances.of(listOf(seg(long, p = Pause.PARAGRAPH)), 120)
        assertTrue(u.size > 3 && u.all { it.text.length <= 120 })
        assertEquals(long, u.joinToString(" ") { it.text })
        assertTrue(u.dropLast(1).all { it.silenceMs == 0L })
    }
}

class CreditLineTest {
    @Test fun reportingCreditsAreNotRead() {
        assertTrue(ArticleNarration.isChrome("Mulvihill reported from Haddonfield, New Jersey."))
        assertTrue(ArticleNarration.isChrome("Jane Doe and John Roe contributed to this report."))
        assertFalse(ArticleNarration.isChrome("Officials reported from the scene that three people were hurt in the blast on Monday evening."))
    }
}

class LanguageDetectionTest {
    @Test fun articleLanguageComesFromItsText() {
        assertEquals("ar", news.openwire.domain.engine.BriefingScript.storyLanguage("BBC News تجددت احتجاجات مناصري حزب الله في بيروت", "en", "en"))
        assertEquals("en", news.openwire.domain.engine.BriefingScript.storyLanguage("Apple unveils its new chips for laptops", "en", "en"))
        assertTrue(news.openwire.domain.engine.BriefingScript.mostlyArabic("آبل تكشف عن رقائق M5 جديدة"))
    }

    @Test fun dottedTimesAreTimes() {
        assertEquals("It was alerted at about 3:05 AM on Thursday.", SpeechText.prepare("It was alerted at about 3.05am on Thursday.", "en"))
    }
}
