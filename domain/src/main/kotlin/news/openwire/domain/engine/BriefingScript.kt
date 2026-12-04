// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.domain.engine

import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import news.openwire.domain.audio.ArabicNumbers
import news.openwire.domain.audio.AudioSummary
import news.openwire.domain.audio.ContentClass
import news.openwire.domain.audio.Pause
import news.openwire.domain.audio.SegmentType
import news.openwire.domain.audio.SpeechSegment
import news.openwire.domain.model.BriefingDetail
import news.openwire.domain.model.Presenter

/**
 * The editorial layer of the audio briefing: what the presenter says, as [SpeechSegment]s.
 *
 * - **Openings and sign-offs** are written per presenter and per language (Arabic is written
 *   as Arabic, not translated), short, and never repeat themselves.
 * - **Transitions** come from what is true of a story and the one before it (breaking,
 *   related, a new section, a move between local and international news, the last story).
 *   When nothing in particular links two stories there is often no transition at all: a pause
 *   and the next headline. Within one of those kinds, the wording is chosen by the briefing's
 *   own identity ([variant]) and how often that kind has already been used, so the same
 *   briefing always reads the same and a phrase isn't used twice running. Nothing is random
 *   and nothing depends on the clock.
 * - **Stories** say only what the material supports: "breaking" and "developing" only when a
 *   newsroom labelled the story so; "related" only when the stories share a subject and
 *   section; a summary from the article's own sentences; a partial text is called an excerpt;
 *   a feed description is never presented as the article.
 */
object BriefingScript {

    /** Where a story happens, relative to the reader's edition. */
    enum class Scope { LOCAL, NATIONAL, INTERNATIONAL }

    /** The section a story belongs to. */
    enum class Category { POLITICS, BUSINESS, ECONOMY, TECHNOLOGY, SCIENCE, HEALTH, SPORTS, ENTERTAINMENT, ENVIRONMENT, WORLD }

    /** Part of the day (and the weekend), for greetings and farewells that fit the moment. */
    enum class Slot { MORNING, AFTERNOON, EVENING, NIGHT, WEEKEND }

    /** How a story connects to the one before it. */
    enum class Relation { FIRST_STORY, BREAKING_NEWS, RELATED_UPDATE, SAME_TOPIC, NEW_SECTION, NEW_GEOGRAPHY, FINAL_STORY, DEFAULT }

    /**
     * The words into a story. [joins]: a lead-in ("Meanwhile,") said in one breath with the
     * headline; otherwise a sentence of its own ("We begin with breaking news.").
     */
    data class Transition(val text: String, val joins: Boolean = false)

    /**
     * One story as the narrator will read it.
     *
     * @param subtitle the publisher's standfirst (the deck under the headline).
     * @param keyPoints the on-device summary — the same key points the reader's Summary box shows.
     * @param summary the feed's description, used when there's no subtitle or article text.
     * @param body the article text, paragraphs separated by blank lines.
     * @param partial the body is only part of the article (a teaser, a cut page).
     * @param via the outlet whose report is read when the publisher's own page couldn't be.
     * @param relatedToPrevious it continues the subject of the story before it.
     * @param alsoReportedBy other outlets carrying the same story (merged, not read twice).
     * @param language the language its headline and text are in (null = the briefing's).
     */
    data class Story(
        val title: String,
        val source: String?,
        val summary: String? = null,
        val body: String? = null,
        val subtitle: String? = null,
        val keyPoints: List<String> = emptyList(),
        val scope: Scope? = null,
        val category: Category? = null,
        val breaking: Boolean = false,
        val developing: Boolean = false,
        val relatedToPrevious: Boolean = false,
        val alsoReportedBy: List<String> = emptyList(),
        val partial: Boolean = false,
        val via: String? = null,
        val id: String? = null,
        val language: String? = null,
    ) {
        val content: ContentClass get() = ContentClass.of(body, partial, subtitle ?: summary)
    }

    private class Phrases(
        val greeting: (Slot) -> String,
        val date: (LocalDateTime) -> String,
        val opens: Map<Presenter, List<String>>,
        /** The programme line, given the spoken topic (null = none) and what the briefing holds. */
        val programme: (Presenter, String?, String) -> String,
        /** What the briefing holds: "the top eight headlines". */
        val what: (BriefingDetail, Int) -> String,
        val first: Map<Presenter, Transition?>,
        /** The first story's section, for the friendly host ("Let's start with business news."). */
        val firstSection: Map<Category, String>,
        val breakingFirst: Map<Presenter, Transition>,
        val breakingLater: Transition,
        val related: List<Transition>,
        val scope: Map<Scope, Transition>,
        val category: Map<Category, Transition>,
        val next: Map<Presenter, List<Transition>>,
        val final: Map<Presenter, Transition>,
        val developing: String,
        val attribution: Map<Presenter, (String) -> String>,
        val via: (String) -> String,
        val reports: (String) -> String,
        val thatReport: (String) -> String,
        val excerpt: String,
        val excerptEnd: String,
        val summaryOnly: String,
        val alsoReported: (String) -> String,
        val and: String,
        val outro: Map<Presenter, (String?, Slot) -> String>,
        val farewell: Map<Presenter, Map<Slot, String>>,
        val breakingOutro: (Int) -> String,
        val from: (String) -> String,
    )

    // ---- English ------------------------------------------------------------------------

    private val EN_COUNT = listOf("no", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen", "twenty")
    private fun enCount(n: Int) = EN_COUNT.getOrNull(n) ?: "$n"

    private val EN = Phrases(
        greeting = { s -> when (s) { Slot.MORNING -> "Good morning"; Slot.AFTERNOON -> "Good afternoon"; Slot.WEEKEND -> "Hello"; else -> "Good evening" } },
        date = { d -> "It's " + d.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.ENGLISH)) },
        opens = mapOf(
            Presenter.ANCHOR to listOf("Here are the stories making headlines today."),
            Presenter.MODERN to listOf("Here's what's happening today.", "Here's what you need to know right now.", "Here's the latest."),
            Presenter.CORRESPONDENT to listOf("Here are the latest developments.", "Here are today's key developments.", "Here's where things stand."),
            Presenter.CONVERSATIONAL to listOf("There's plenty happening today. Let's take a look.", "Let's catch up on what's been happening.", "Here's a look at what's making news."),
        ),
        programme = { p, t, w ->
            when (p) {
                Presenter.ANCHOR -> if (t != null) "and this is your $t briefing from Editrove. Here are $w." else "and this is your Editrove news briefing. Here are $w."
                Presenter.MODERN, Presenter.CONVERSATIONAL -> if (t != null) "This is your $t briefing from Editrove, with $w." else "You're listening to Editrove, with $w."
                Presenter.CORRESPONDENT -> if (t != null) "$t: ${w.replaceFirstChar { it }}." else "${w.replaceFirstChar { it.uppercase() }}."
            }
        },
        what = { detail, n -> when (detail) {
            BriefingDetail.HEADLINES -> if (n == 1) "the top headline" else "the top ${enCount(n)} headlines"
            BriefingDetail.SUMMARIES -> if (n == 1) "one story and its key details" else "${enCount(n)} stories and the key details"
            BriefingDetail.FULL -> if (n == 1) "one story, read in full" else "${enCount(n)} stories, read in full"
        } },
        first = mapOf(
            Presenter.ANCHOR to Transition("We begin with our top story."),
            Presenter.MODERN to Transition("First up,", joins = true),
            Presenter.CORRESPONDENT to null,
            Presenter.CONVERSATIONAL to Transition("Let's start with the biggest story."),
        ),
        firstSection = mapOf(
            Category.POLITICS to "Let's start with politics.", Category.BUSINESS to "Let's start with business news.", Category.ECONOMY to "Let's start with the economy.",
            Category.TECHNOLOGY to "Let's start with technology.", Category.SCIENCE to "Let's start with science.", Category.HEALTH to "Let's start with health.",
            Category.SPORTS to "Let's start with sports.", Category.ENTERTAINMENT to "Let's start with entertainment.", Category.ENVIRONMENT to "Let's start with the environment.",
            Category.WORLD to "Let's start with world news.",
        ),
        breakingFirst = mapOf(
            Presenter.ANCHOR to Transition("We begin with breaking news."),
            Presenter.MODERN to Transition("First, breaking news."),
            Presenter.CORRESPONDENT to Transition("Breaking news."),
            Presenter.CONVERSATIONAL to Transition("We'll start with some breaking news."),
        ),
        breakingLater = Transition("And now, breaking news."),
        related = listOf(Transition("In a related development,", true), Transition("Also on this story,", true)),
        scope = mapOf(
            Scope.LOCAL to Transition("Closer to home,", true),
            Scope.NATIONAL to Transition("Across the country,", true),
            Scope.INTERNATIONAL to Transition("Turning to international news,", true),
        ),
        category = mapOf(
            Category.POLITICS to Transition("In politics,", true), Category.BUSINESS to Transition("In business news,", true), Category.ECONOMY to Transition("Turning to the economy,", true),
            Category.TECHNOLOGY to Transition("In technology,", true), Category.SCIENCE to Transition("In science,", true), Category.HEALTH to Transition("In health news,", true),
            Category.SPORTS to Transition("In sports,", true), Category.ENTERTAINMENT to Transition("In entertainment news,", true), Category.ENVIRONMENT to Transition("On the environment,", true),
            Category.WORLD to Transition("Turning to international news,", true),
        ),
        next = mapOf(
            Presenter.ANCHOR to listOf(Transition("In other news,", true), Transition("Meanwhile,", true), Transition("Elsewhere,", true)),
            Presenter.MODERN to listOf(Transition("Next,", true), Transition("Also today,", true)),
            Presenter.CORRESPONDENT to emptyList(),
            Presenter.CONVERSATIONAL to listOf(Transition("Meanwhile,", true), Transition("Here's another one worth knowing about.")),
        ),
        final = mapOf(
            Presenter.ANCHOR to Transition("And finally,", true),
            Presenter.MODERN to Transition("And finally,", true),
            Presenter.CORRESPONDENT to Transition("Finally,", true),
            Presenter.CONVERSATIONAL to Transition("And one last story.", false),
        ),
        developing = "This is a developing story.",
        attribution = mapOf(
            Presenter.ANCHOR to { s -> "$s reports." },
            Presenter.MODERN to { s -> "That's from $s." },
            Presenter.CORRESPONDENT to { s -> "According to $s." },
            Presenter.CONVERSATIONAL to { s -> "$s has the story." },
        ),
        via = { "As reported by $it." },
        reports = { "$it reports." },
        thatReport = { "That report from $it." },
        excerpt = "This is an excerpt; the full article wasn't available.",
        excerptEnd = "That's the end of the available text.",
        summaryOnly = "Only a short summary of this story is available.",
        alsoReported = { "Other outlets, including $it, are also reporting this." },
        and = " and ",
        outro = mapOf(
            Presenter.ANCHOR to { t, _ -> if (t != null) "That's your $t briefing from Editrove. Thank you for listening." else "That's your Editrove news briefing. Thank you for listening." },
            Presenter.MODERN to { _, _ -> "That's the latest. You're all caught up." },
            Presenter.CORRESPONDENT to { _, _ -> "Those are the latest developments at this hour." },
            Presenter.CONVERSATIONAL to { _, _ -> "And that's your update for now. Thanks for spending a few minutes with us." },
        ),
        farewell = mapOf(
            Presenter.ANCHOR to mapOf(Slot.MORNING to "Have a good day.", Slot.NIGHT to "Good night."),
            Presenter.CONVERSATIONAL to mapOf(Slot.MORNING to "Have a great day.", Slot.EVENING to "Enjoy your evening.", Slot.NIGHT to "Good night.", Slot.WEEKEND to "Enjoy the rest of your weekend."),
        ),
        breakingOutro = { n -> if (n > 1) "For updates on the breaking stories, check back with Editrove." else "For updates on the breaking story, check back with Editrove." },
        from = { "From $it." },
    )

    // ---- Arabic: written for Arabic broadcast, not translated ------------------------------

    private fun arWhat(detail: BriefingDetail, n: Int): String = when (detail) {
        BriefingDetail.HEADLINES -> ArabicNumbers.counted(n.toLong(), ArabicNumbers.HEADLINE)
        BriefingDetail.SUMMARIES -> ArabicNumbers.counted(n.toLong(), ArabicNumbers.NEWS) + " مع أبرز " + when (n) { 1 -> "تفاصيله"; 2 -> "تفاصيلهما"; else -> "تفاصيلها" }
        BriefingDetail.FULL -> ArabicNumbers.counted(n.toLong(), ArabicNumbers.NEWS) + when (n) { 1 -> " نقرؤه كاملاً"; 2 -> " نقرؤهما كاملين"; else -> " نقرؤها كاملة" }
    }

    private fun arDate(d: LocalDateTime): String {
        val loc = Locale("ar")
        val day = d.format(DateTimeFormatter.ofPattern("EEEE", loc))
        val month = d.format(DateTimeFormatter.ofPattern("MMMM", loc))
        return "اليوم $day، ${ArabicNumbers.ordinal(d.dayOfMonth)} من $month"
    }

    /** «موجز الصباح» … for the anchor's close. */
    private fun arSlotName(s: Slot) = when (s) { Slot.MORNING -> "موجز الصباح"; Slot.AFTERNOON, Slot.WEEKEND -> "موجز اليوم"; Slot.EVENING -> "موجز المساء"; Slot.NIGHT -> "موجز الليلة" }

    private val AR = Phrases(
        // Arabic has one evening greeting from noon; the weekend falls on different days by country, so it isn't named.
        greeting = { s -> if (s == Slot.MORNING) "صباح الخير" else "مساء الخير" },
        date = ::arDate,
        opens = mapOf(
            Presenter.ANCHOR to listOf("إليكم أبرز الأخبار اليوم."),
            Presenter.MODERN to listOf("إليكم أبرز ما يحدث اليوم.", "إليكم ما تحتاجون إلى معرفته الآن.", "إليكم آخر المستجدات."),
            Presenter.CORRESPONDENT to listOf("إليكم آخر التطورات.", "إليكم أبرز تطورات اليوم.", "إليكم آخر الأخبار."),
            Presenter.CONVERSATIONAL to listOf("هناك الكثير مما يحدث اليوم. فلنلقِ نظرة.", "لنتعرّف معاً على آخر الأخبار.", "إليكم جولة على أبرز أخبار اليوم."),
        ),
        programme = { p, t, w ->
            val name = if (t != null) "نشرة $t" else "نشرة الأخبار"
            when (p) {
                Presenter.ANCHOR -> "وهذه $name من Editrove، وفيها $w."
                Presenter.MODERN, Presenter.CONVERSATIONAL -> "هذه $name من Editrove، وفيها $w."
                Presenter.CORRESPONDENT -> "$name، وفيها $w."
            }
        },
        what = ::arWhat,
        first = mapOf(
            Presenter.ANCHOR to Transition("نبدأ بالخبر الأبرز."),
            Presenter.MODERN to Transition("أولاً،", joins = true),
            Presenter.CORRESPONDENT to null,
            Presenter.CONVERSATIONAL to Transition("لنبدأ بأهم خبر."),
        ),
        firstSection = mapOf(
            Category.POLITICS to "لنبدأ بالسياسة.", Category.BUSINESS to "لنبدأ بأخبار الأعمال.", Category.ECONOMY to "لنبدأ بالاقتصاد.",
            Category.TECHNOLOGY to "لنبدأ بالتكنولوجيا.", Category.SCIENCE to "لنبدأ بالعلوم.", Category.HEALTH to "لنبدأ بالصحة.",
            Category.SPORTS to "لنبدأ بالرياضة.", Category.ENTERTAINMENT to "لنبدأ بالفن والترفيه.", Category.ENVIRONMENT to "لنبدأ بالبيئة.",
            Category.WORLD to "لنبدأ بالأخبار الدولية.",
        ),
        breakingFirst = mapOf(
            Presenter.ANCHOR to Transition("نبدأ بخبر عاجل."),
            Presenter.MODERN to Transition("أولاً، خبر عاجل."),
            Presenter.CORRESPONDENT to Transition("خبر عاجل."),
            Presenter.CONVERSATIONAL to Transition("نبدأ بخبر عاجل."),
        ),
        breakingLater = Transition("والآن، خبر عاجل."),
        related = listOf(Transition("وفي سياق متصل،", true), Transition("وفي تطور ذي صلة،", true)),
        scope = mapOf(
            Scope.LOCAL to Transition("ومحلياً،", true),
            Scope.NATIONAL to Transition("وعلى المستوى الوطني،", true),
            Scope.INTERNATIONAL to Transition("ننتقل إلى الأخبار الدولية."),
        ),
        category = mapOf(
            Category.POLITICS to Transition("وفي الشأن السياسي،", true), Category.BUSINESS to Transition("وفي أخبار الأعمال،", true), Category.ECONOMY to Transition("وفي الشأن الاقتصادي،", true),
            Category.TECHNOLOGY to Transition("وفي عالم التكنولوجيا،", true), Category.SCIENCE to Transition("وفي أخبار العلوم،", true), Category.HEALTH to Transition("وفي الشأن الصحي،", true),
            Category.SPORTS to Transition("وفي الرياضة،", true), Category.ENTERTAINMENT to Transition("وفي أخبار الفن والترفيه،", true), Category.ENVIRONMENT to Transition("وفي شؤون البيئة،", true),
            Category.WORLD to Transition("ننتقل إلى الأخبار الدولية."),
        ),
        next = mapOf(
            Presenter.ANCHOR to listOf(Transition("وفي خبر آخر،", true), Transition("وفي الأثناء،", true), Transition("ومن جهة أخرى،", true)),
            Presenter.MODERN to listOf(Transition("وأيضاً اليوم،", true), Transition("وفي خبر آخر،", true)),
            Presenter.CORRESPONDENT to emptyList(),
            Presenter.CONVERSATIONAL to listOf(Transition("وفي الأثناء،", true), Transition("وإليكم خبراً آخر.")),
        ),
        final = mapOf(
            Presenter.ANCHOR to Transition("وأخيراً،", true),
            Presenter.MODERN to Transition("وأخيراً،", true),
            Presenter.CORRESPONDENT to Transition("وأخيراً،", true),
            Presenter.CONVERSATIONAL to Transition("وخبرنا الأخير."),
        ),
        developing = "هذا خبر قيد التطور.",
        // Prepositions, not verbs: an outlet's name doesn't say whether it's «أفاد» or «أفادت».
        attribution = mapOf(
            Presenter.ANCHOR to { s -> "بحسب $s." },
            Presenter.MODERN to { s -> "المصدر: $s." },
            Presenter.CORRESPONDENT to { s -> "نقلاً عن $s." },
            Presenter.CONVERSATIONAL to { s -> "والخبر من $s." },
        ),
        via = { "نقلاً عن $it." },
        reports = { "بحسب $it." },
        thatReport = { "كان ذلك تقرير $it." },
        excerpt = "هذا مقتطف من المقال، إذ لم يتوفر النص الكامل.",
        excerptEnd = "هنا ينتهي النص المتاح.",
        summaryOnly = "لا يتوفر لهذا الخبر سوى ملخص قصير.",
        alsoReported = { "وتتناول الخبر أيضاً وسائل إعلام أخرى، منها $it." },
        and = " و",
        outro = mapOf(
            Presenter.ANCHOR to { _, s -> "بهذا نصل إلى ختام ${arSlotName(s)}. شكراً لحسن استماعكم." },
            Presenter.MODERN to { _, _ -> "هذه آخر المستجدات. أصبحتم الآن على اطلاع." },
            Presenter.CORRESPONDENT to { _, _ -> "هذه آخر التطورات حتى هذه الساعة." },
            Presenter.CONVERSATIONAL to { _, _ -> "وهذا كل ما لدينا الآن. شكراً لأنكم أمضيتم معنا بضع دقائق." },
        ),
        farewell = mapOf(
            Presenter.ANCHOR to mapOf(Slot.MORNING to "نتمنى لكم يوماً طيباً.", Slot.NIGHT to "تصبحون على خير."),
            Presenter.CONVERSATIONAL to mapOf(Slot.MORNING to "نتمنى لكم يوماً سعيداً.", Slot.EVENING to "نتمنى لكم أمسية طيبة.", Slot.NIGHT to "تصبحون على خير."),
        ),
        breakingOutro = { n -> if (n > 1) "لمتابعة مستجدات الأخبار العاجلة، عودوا إلى Editrove." else "لمتابعة مستجدات الخبر العاجل، عودوا إلى Editrove." },
        from = { "من $it." },
    )

    // ---- French -------------------------------------------------------------------------

    private val FR = Phrases(
        greeting = { s -> when (s) { Slot.MORNING -> "Bonjour"; Slot.AFTERNOON, Slot.WEEKEND -> "Bonjour"; else -> "Bonsoir" } },
        date = { d -> "Nous sommes le " + d.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)) },
        opens = mapOf(
            Presenter.ANCHOR to listOf("Voici les titres de l’actualité."),
            Presenter.MODERN to listOf("Voici ce qui se passe aujourd’hui.", "Voici l’essentiel du moment."),
            Presenter.CORRESPONDENT to listOf("Voici les derniers développements.", "Voici les faits marquants du jour."),
            Presenter.CONVERSATIONAL to listOf("Il se passe beaucoup de choses aujourd’hui. Faisons le point.", "Prenons un moment pour rattraper l’actualité."),
        ),
        programme = { p, t, w ->
            when (p) {
                Presenter.ANCHOR -> if (t != null) "et voici votre point $t d’Editrove, avec $w." else "et voici votre point d’actualité d’Editrove, avec $w."
                Presenter.MODERN, Presenter.CONVERSATIONAL -> if (t != null) "Voici votre point $t d’Editrove, avec $w." else "Vous écoutez Editrove, avec $w."
                Presenter.CORRESPONDENT -> if (t != null) "$t : $w." else "${w.replaceFirstChar { it.uppercase() }}."
            }
        },
        what = { detail, n -> when (detail) {
            BriefingDetail.HEADLINES -> "les $n principaux titres"
            BriefingDetail.SUMMARIES -> "$n sujets, avec l’essentiel de chacun"
            BriefingDetail.FULL -> "$n articles, lus en entier"
        } },
        first = mapOf(
            Presenter.ANCHOR to Transition("Nous commençons par notre titre principal."),
            Presenter.MODERN to Transition("D’abord,", true),
            Presenter.CORRESPONDENT to null,
            Presenter.CONVERSATIONAL to Transition("Commençons par le sujet le plus important."),
        ),
        firstSection = emptyMap(),
        breakingFirst = Presenter.entries.associateWith { Transition("Nous commençons par une information de dernière minute.") },
        breakingLater = Transition("Et maintenant, une information de dernière minute."),
        related = listOf(Transition("Sur le même sujet,", true), Transition("Dans un développement lié,", true)),
        scope = mapOf(
            Scope.LOCAL to Transition("Plus près de chez nous,", true),
            Scope.NATIONAL to Transition("Dans le pays,", true),
            Scope.INTERNATIONAL to Transition("À l’international,", true),
        ),
        category = mapOf(
            Category.POLITICS to Transition("En politique,", true), Category.BUSINESS to Transition("Côté entreprises,", true), Category.ECONOMY to Transition("Côté économie,", true),
            Category.TECHNOLOGY to Transition("Côté technologie,", true), Category.SCIENCE to Transition("En sciences,", true), Category.HEALTH to Transition("Côté santé,", true),
            Category.SPORTS to Transition("En sport,", true), Category.ENTERTAINMENT to Transition("Côté culture,", true), Category.ENVIRONMENT to Transition("Côté environnement,", true),
            Category.WORLD to Transition("À l’international,", true),
        ),
        next = mapOf(
            Presenter.ANCHOR to listOf(Transition("Dans le reste de l’actualité,", true), Transition("Pendant ce temps,", true)),
            Presenter.MODERN to listOf(Transition("Ensuite,", true)),
            Presenter.CORRESPONDENT to emptyList(),
            Presenter.CONVERSATIONAL to listOf(Transition("Pendant ce temps,", true)),
        ),
        final = Presenter.entries.associateWith { Transition("Et pour finir,", true) },
        developing = "C’est une information en cours d’évolution.",
        attribution = Presenter.entries.associateWith { { s: String -> "Selon $s." } },
        via = { "D’après $it." },
        reports = { "Selon $it." },
        thatReport = { "C’était un article de $it." },
        excerpt = "Ceci est un extrait ; l’article complet n’était pas disponible.",
        excerptEnd = "Fin du texte disponible.",
        summaryOnly = "Seul un court résumé de cet article est disponible.",
        alsoReported = { "D’autres médias, dont $it, en parlent également." },
        and = " et ",
        outro = mapOf(
            Presenter.ANCHOR to { t, _ -> if (t != null) "C’était votre point $t d’Editrove. Merci de votre écoute." else "C’était votre point d’actualité d’Editrove. Merci de votre écoute." },
            Presenter.MODERN to { _, _ -> "Voilà l’essentiel. Vous êtes à jour." },
            Presenter.CORRESPONDENT to { _, _ -> "Ce sont les derniers développements à cette heure." },
            Presenter.CONVERSATIONAL to { _, _ -> "C’est tout pour le moment. Merci d’avoir passé ces quelques minutes avec nous." },
        ),
        farewell = mapOf(
            Presenter.ANCHOR to mapOf(Slot.MORNING to "Excellente journée.", Slot.NIGHT to "Bonne nuit."),
            Presenter.CONVERSATIONAL to mapOf(Slot.MORNING to "Excellente journée.", Slot.EVENING to "Bonne soirée.", Slot.NIGHT to "Bonne nuit.", Slot.WEEKEND to "Bon week-end."),
        ),
        breakingOutro = { "Pour suivre l’actualité de dernière minute, revenez sur Editrove." },
        from = { "De $it." },
    )

    // ---- Spanish ------------------------------------------------------------------------

    private val ES = Phrases(
        greeting = { s -> when (s) { Slot.MORNING -> "Buenos días"; Slot.AFTERNOON, Slot.WEEKEND -> "Buenas tardes"; else -> "Buenas noches" } },
        date = { d -> "Hoy es " + d.format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", Locale("es"))) },
        opens = mapOf(
            Presenter.ANCHOR to listOf("Estas son las noticias del día."),
            Presenter.MODERN to listOf("Esto es lo que está pasando hoy.", "Esto es lo último."),
            Presenter.CORRESPONDENT to listOf("Estos son los últimos acontecimientos.", "Estos son los hechos clave del día."),
            Presenter.CONVERSATIONAL to listOf("Hoy están pasando muchas cosas. Echemos un vistazo.", "Pongámonos al día."),
        ),
        programme = { p, t, w ->
            when (p) {
                Presenter.ANCHOR -> if (t != null) "y este es tu resumen de $t de Editrove, con $w." else "y este es tu resumen informativo de Editrove, con $w."
                Presenter.MODERN, Presenter.CONVERSATIONAL -> if (t != null) "Este es tu resumen de $t de Editrove, con $w." else "Estás escuchando Editrove, con $w."
                Presenter.CORRESPONDENT -> if (t != null) "$t: $w." else "${w.replaceFirstChar { it.uppercase() }}."
            }
        },
        what = { detail, n -> when (detail) {
            BriefingDetail.HEADLINES -> "los $n titulares principales"
            BriefingDetail.SUMMARIES -> "$n noticias, con los datos clave de cada una"
            BriefingDetail.FULL -> "$n noticias, leídas completas"
        } },
        first = mapOf(
            Presenter.ANCHOR to Transition("Comenzamos con nuestra noticia principal."),
            Presenter.MODERN to Transition("Primero,", true),
            Presenter.CORRESPONDENT to null,
            Presenter.CONVERSATIONAL to Transition("Empecemos con la noticia más importante."),
        ),
        firstSection = emptyMap(),
        breakingFirst = Presenter.entries.associateWith { Transition("Comenzamos con una noticia de última hora.") },
        breakingLater = Transition("Y ahora, última hora."),
        related = listOf(Transition("En relación con esto,", true), Transition("Sobre el mismo tema,", true)),
        scope = mapOf(
            Scope.LOCAL to Transition("Más cerca de casa,", true),
            Scope.NATIONAL to Transition("En el país,", true),
            Scope.INTERNATIONAL to Transition("En el ámbito internacional,", true),
        ),
        category = mapOf(
            Category.POLITICS to Transition("En política,", true), Category.BUSINESS to Transition("En noticias de empresas,", true), Category.ECONOMY to Transition("En economía,", true),
            Category.TECHNOLOGY to Transition("En tecnología,", true), Category.SCIENCE to Transition("En ciencia,", true), Category.HEALTH to Transition("En salud,", true),
            Category.SPORTS to Transition("En deportes,", true), Category.ENTERTAINMENT to Transition("En entretenimiento,", true), Category.ENVIRONMENT to Transition("En medio ambiente,", true),
            Category.WORLD to Transition("En el ámbito internacional,", true),
        ),
        next = mapOf(
            Presenter.ANCHOR to listOf(Transition("En otras noticias,", true), Transition("Mientras tanto,", true)),
            Presenter.MODERN to listOf(Transition("A continuación,", true)),
            Presenter.CORRESPONDENT to emptyList(),
            Presenter.CONVERSATIONAL to listOf(Transition("Mientras tanto,", true)),
        ),
        final = Presenter.entries.associateWith { Transition("Y para terminar,", true) },
        developing = "Es una noticia en desarrollo.",
        attribution = Presenter.entries.associateWith { { s: String -> "Según $s." } },
        via = { "Según informa $it." },
        reports = { "Informa $it." },
        thatReport = { "Esa fue la información de $it." },
        excerpt = "Esto es un extracto; el artículo completo no estaba disponible.",
        excerptEnd = "Aquí termina el texto disponible.",
        summaryOnly = "Solo hay un breve resumen de esta noticia.",
        alsoReported = { "Otros medios, como $it, también informan de ello." },
        and = " y ",
        outro = mapOf(
            Presenter.ANCHOR to { t, _ -> if (t != null) "Este fue tu resumen de $t de Editrove. Gracias por escuchar." else "Este fue tu resumen informativo de Editrove. Gracias por escuchar." },
            Presenter.MODERN to { _, _ -> "Eso es lo último. Ya estás al día." },
            Presenter.CORRESPONDENT to { _, _ -> "Esos son los últimos acontecimientos a esta hora." },
            Presenter.CONVERSATIONAL to { _, _ -> "Eso es todo por ahora. Gracias por pasar unos minutos con nosotros." },
        ),
        farewell = mapOf(
            Presenter.ANCHOR to mapOf(Slot.MORNING to "Que tengas un buen día.", Slot.NIGHT to "Buenas noches."),
            Presenter.CONVERSATIONAL to mapOf(Slot.MORNING to "Que tengas un gran día.", Slot.EVENING to "Que tengas una buena noche.", Slot.NIGHT to "Buenas noches.", Slot.WEEKEND to "Disfruta del fin de semana."),
        ),
        breakingOutro = { "Para seguir la última hora, vuelve a Editrove." },
        from = { "De $it." },
    )

    // ---- German -------------------------------------------------------------------------

    private val DE = Phrases(
        greeting = { s -> when (s) { Slot.MORNING -> "Guten Morgen"; Slot.AFTERNOON, Slot.WEEKEND -> "Guten Tag"; else -> "Guten Abend" } },
        date = { d -> "Heute ist " + d.format(DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMAN)) },
        opens = mapOf(
            Presenter.ANCHOR to listOf("Hier sind die Schlagzeilen des Tages."),
            Presenter.MODERN to listOf("Das passiert gerade.", "Hier ist das Neueste."),
            Presenter.CORRESPONDENT to listOf("Hier sind die neuesten Entwicklungen.", "Das sind die wichtigsten Entwicklungen des Tages."),
            Presenter.CONVERSATIONAL to listOf("Heute passiert viel. Schauen wir es uns an.", "Bringen wir uns auf den neuesten Stand."),
        ),
        programme = { p, t, w ->
            when (p) {
                Presenter.ANCHOR -> if (t != null) "und das ist Ihr Briefing $t von Editrove, mit $w." else "und das ist Ihr Nachrichtenüberblick von Editrove, mit $w."
                Presenter.MODERN, Presenter.CONVERSATIONAL -> if (t != null) "Das ist Ihr Briefing $t von Editrove, mit $w." else "Sie hören Editrove, mit $w."
                Presenter.CORRESPONDENT -> if (t != null) "$t, mit $w." else "Mit $w."
            }
        },
        what = { detail, n -> when (detail) {
            BriefingDetail.HEADLINES -> "den $n wichtigsten Schlagzeilen"
            BriefingDetail.SUMMARIES -> "$n Meldungen und den wichtigsten Details"
            BriefingDetail.FULL -> "$n Meldungen in voller Länge"
        } },
        first = mapOf(
            Presenter.ANCHOR to Transition("Wir beginnen mit unserer Hauptmeldung."),
            Presenter.MODERN to Transition("Zuerst:", true),
            Presenter.CORRESPONDENT to null,
            Presenter.CONVERSATIONAL to Transition("Fangen wir mit dem wichtigsten Thema an."),
        ),
        firstSection = emptyMap(),
        breakingFirst = Presenter.entries.associateWith { Transition("Wir beginnen mit einer Eilmeldung.") },
        breakingLater = Transition("Und nun eine Eilmeldung."),
        related = listOf(Transition("Im Zusammenhang damit:", true), Transition("Zum selben Thema:", true)),
        scope = mapOf(
            Scope.LOCAL to Transition("Aus der Region:", true),
            Scope.NATIONAL to Transition("Aus dem Inland:", true),
            Scope.INTERNATIONAL to Transition("Nun zu den internationalen Nachrichten.", false),
        ),
        category = mapOf(
            Category.POLITICS to Transition("Aus der Politik:", true), Category.BUSINESS to Transition("Aus der Wirtschaft:", true), Category.ECONOMY to Transition("Zur Wirtschaftslage:", true),
            Category.TECHNOLOGY to Transition("Aus der Technik:", true), Category.SCIENCE to Transition("Aus der Wissenschaft:", true), Category.HEALTH to Transition("Aus dem Bereich Gesundheit:", true),
            Category.SPORTS to Transition("Zum Sport:", true), Category.ENTERTAINMENT to Transition("Aus Kultur und Unterhaltung:", true), Category.ENVIRONMENT to Transition("Zur Umwelt:", true),
            Category.WORLD to Transition("Nun zu den internationalen Nachrichten.", false),
        ),
        next = mapOf(
            Presenter.ANCHOR to listOf(Transition("Unterdessen:", true), Transition("Weitere Meldungen:", true)),
            Presenter.MODERN to listOf(Transition("Weiter:", true)),
            Presenter.CORRESPONDENT to emptyList(),
            Presenter.CONVERSATIONAL to listOf(Transition("Unterdessen:", true)),
        ),
        final = Presenter.entries.associateWith { Transition("Und zum Schluss:", true) },
        developing = "Die Lage entwickelt sich noch.",
        attribution = Presenter.entries.associateWith { { s: String -> "Laut $s." } },
        via = { "Wie $it berichtet." },
        reports = { "$it berichtet." },
        thatReport = { "Das war der Bericht von $it." },
        excerpt = "Dies ist ein Auszug; der vollständige Artikel war nicht verfügbar.",
        excerptEnd = "Hier endet der verfügbare Text.",
        summaryOnly = "Zu dieser Meldung liegt nur eine kurze Zusammenfassung vor.",
        alsoReported = { "Auch andere Medien, darunter $it, berichten darüber." },
        and = " und ",
        outro = mapOf(
            Presenter.ANCHOR to { t, _ -> if (t != null) "Das war Ihr Briefing $t von Editrove. Vielen Dank fürs Zuhören." else "Das war Ihr Nachrichtenüberblick von Editrove. Vielen Dank fürs Zuhören." },
            Presenter.MODERN to { _, _ -> "Das war das Neueste. Sie sind auf dem aktuellen Stand." },
            Presenter.CORRESPONDENT to { _, _ -> "Das sind die neuesten Entwicklungen zu dieser Stunde." },
            Presenter.CONVERSATIONAL to { _, _ -> "Das war’s für den Moment. Danke, dass Sie sich ein paar Minuten Zeit genommen haben." },
        ),
        farewell = mapOf(
            Presenter.ANCHOR to mapOf(Slot.MORNING to "Einen schönen Tag.", Slot.NIGHT to "Gute Nacht."),
            Presenter.CONVERSATIONAL to mapOf(Slot.MORNING to "Einen schönen Tag noch.", Slot.EVENING to "Einen schönen Abend.", Slot.NIGHT to "Gute Nacht.", Slot.WEEKEND to "Ein schönes Wochenende."),
        ),
        breakingOutro = { "Mehr zu den Eilmeldungen finden Sie in Editrove." },
        from = { "Von $it." },
    )

    private fun phrases(lang: String) = when (Languages.of(lang)?.code) { "ar" -> AR; "fr" -> FR; "es" -> ES; "de" -> DE; else -> EN }

    private fun <T> List<T>.pick(n: Int): T = this[Math.floorMod(n, size)]

    /** Morning, afternoon, evening, late night — or the weekend (daytime Saturday and Sunday). */
    fun slot(now: LocalDateTime): Slot {
        val h = now.hour
        val weekend = now.dayOfWeek == DayOfWeek.SATURDAY || now.dayOfWeek == DayOfWeek.SUNDAY
        return when {
            h >= 22 || h < 4 -> Slot.NIGHT
            weekend && h in 8..20 -> Slot.WEEKEND
            h < 12 -> Slot.MORNING
            h < 17 -> Slot.AFTERNOON
            else -> Slot.EVENING
        }
    }

    // ---- Spoken topic -------------------------------------------------------------------

    private val SPOKEN_TOPIC = mapOf(
        "en" to mapOf(
            "TOP" to "Top Stories", "INTERNATIONAL" to "international", "BUSINESS" to "business", "TECHNOLOGY" to "technology",
            "SCIENCE" to "science", "ENTERTAINMENT" to "entertainment", "SPORTS" to "sports", "POLITICS" to "politics",
            "FINANCE" to "finance", "LIFESTYLE" to "health and lifestyle", "AI" to "AI",
        ),
        "ar" to mapOf(
            "TOP" to "أهم الأخبار", "INTERNATIONAL" to "الأخبار الدولية", "BUSINESS" to "الاقتصاد", "TECHNOLOGY" to "التكنولوجيا",
            "SCIENCE" to "العلوم", "ENTERTAINMENT" to "الفن والترفيه", "SPORTS" to "الرياضة", "POLITICS" to "السياسة",
            "FINANCE" to "المال والأسواق", "LIFESTYLE" to "الصحة والحياة", "AI" to "الذكاء الاصطناعي",
            TopicRegistry.LOCAL_ID to "الأخبار المحلية", TopicRegistry.NATIONAL_ID to "الأخبار الوطنية",
        ),
    )

    /**
     * The topic as the presenter says it in [lang]: a built-in topic by its spoken name in that
     * language («نشرة الأخبار الدولية», not «نشرة دولي»); any other tab by its own name when it is
     * written in that language's script; otherwise null, and the presenter names no topic.
     */
    fun spokenTopic(topicId: String?, label: String, lang: String): String? {
        val code = Languages.of(lang)?.code ?: "en"
        topicId?.let { id -> SPOKEN_TOPIC[code]?.get(id)?.let { return it } }
        if (topicId != null && code != "en" && code != "ar") Languages.topicName(topicId, code)?.takeIf { topicId != "TOP" || code != "en" }?.let { return it }
        val t = label.trim().takeIf { it.isNotEmpty() } ?: return null
        val arabic = RX_ARABIC.containsMatchIn(t)
        val latin = RX_LATIN.containsMatchIn(t)
        return when {
            code == "ar" -> t.takeIf { arabic && !latin }
            else -> t.takeIf { !arabic }
        }
    }

    /**
     * The language to read a story in: Arabic when its text ([title], or headline, deck and
     * opening together) is mostly in Arabic script, else the briefing's (or English, in an
     * Arabic briefing).
     */
    fun storyLanguage(title: String, briefing: String, app: String): String = when {
        mostlyArabic(title) -> "ar"
        briefing != "ar" -> briefing
        app != "ar" -> app
        else -> "en"
    }

    /** More Arabic letters than Latin ones (a Latin brand name inside an Arabic headline doesn't count against it). */
    fun mostlyArabic(text: String): Boolean {
        var ar = 0; var la = 0
        for (c in text) { if (c in '\u0600'..'\u06FF') ar++ else if (c in 'A'..'Z' || c in 'a'..'z') la++ }
        return ar > la
    }

    // ---- Opening ------------------------------------------------------------------------

    /**
     * The opening, as segments: a greeting where the presenter uses one, at most one line of
     * introduction, and the programme line (what this is and how many stories). [topic] is
     * the spoken topic ([spokenTopic]); null names none.
     */
    fun opening(
        topic: String?,
        count: Int,
        detail: BriefingDetail,
        now: LocalDateTime,
        lang: String = "en",
        presenter: Presenter = Presenter.ANCHOR,
        variant: Int = 0,
    ): List<SpeechSegment> {
        val p = phrases(lang)
        val t = topic?.trim()?.takeIf { it.isNotEmpty() }
        val w = p.what(detail, count)
        val slot = slot(now)
        fun seg(type: SegmentType, text: String, pause: Pause = Pause.SENTENCE) = SpeechSegment(type, text, lang, pause, -1)
        return when (presenter) {
            Presenter.ANCHOR -> listOf(
                seg(SegmentType.GREETING, p.greeting(slot) + ".", Pause.SHORT),
                // "It's Thursday, December 4, and this is your … briefing from Editrove."
                seg(SegmentType.PROGRAMME_IDENTIFICATION, p.date(now) + (if (lang == "ar") "، " else ", ") + p.programme(presenter, t, w), Pause.STORY),
            )
            Presenter.MODERN -> listOf(
                seg(SegmentType.INTRODUCTION, p.opens.getValue(presenter).pick(variant), Pause.SHORT),
                seg(SegmentType.PROGRAMME_IDENTIFICATION, p.programme(presenter, t, w), Pause.STORY),
            )
            Presenter.CORRESPONDENT -> listOf(
                seg(SegmentType.INTRODUCTION, p.opens.getValue(presenter).pick(variant), Pause.SHORT),
                seg(SegmentType.PROGRAMME_IDENTIFICATION, p.programme(presenter, t, w), Pause.STORY),
            )
            Presenter.CONVERSATIONAL -> listOf(
                seg(SegmentType.GREETING, p.greeting(slot) + ".", Pause.SHORT),
                seg(SegmentType.INTRODUCTION, p.opens.getValue(presenter).pick(variant), Pause.SHORT),
                seg(SegmentType.PROGRAMME_IDENTIFICATION, p.programme(presenter, t, w), Pause.STORY),
            )
        }
    }

    /** The opening as one line of text (Settings' and setup's sample). */
    fun intro(
        topic: String,
        count: Int,
        detail: BriefingDetail,
        now: LocalDateTime,
        lang: String = "en",
        presenter: Presenter = Presenter.ANCHOR,
        variant: Int = 0,
    ): String = opening(topic, count, detail, now, lang, presenter, variant).joinToString(" ") { it.text }

    // ---- Transitions --------------------------------------------------------------------

    /** How each story relates to the one before it (the first is FIRST_STORY or BREAKING_NEWS). */
    fun relations(stories: List<Story>): List<Relation> = stories.mapIndexed { i, s ->
        val prev = stories.getOrNull(i - 1)
        when {
            s.breaking -> Relation.BREAKING_NEWS
            i == 0 -> Relation.FIRST_STORY
            // "Related" needs more than shared words in two headlines: the same section too, when known.
            s.relatedToPrevious && (s.category == null || prev?.category == null || s.category == prev.category) -> Relation.RELATED_UPDATE
            i == stories.lastIndex && stories.size > 2 -> Relation.FINAL_STORY
            s.scope != null && prev?.scope != null && s.scope != prev.scope -> Relation.NEW_GEOGRAPHY
            s.category != null && prev?.category != null && s.category != prev.category -> Relation.NEW_SECTION
            s.category != null && s.category == prev?.category -> Relation.SAME_TOPIC
            else -> Relation.DEFAULT
        }
    }

    /**
     * The transition into every story, decided together so that the briefing reads as one
     * piece: by [relations], never forced (an ordinary next story gets a lead-in only every
     * other time, and none from the correspondent), never the same words twice running.
     */
    fun transitions(stories: List<Story>, lang: String = "en", presenter: Presenter = Presenter.ANCHOR, variant: Int = 0): List<Transition?> {
        val p = phrases(lang)
        val used = HashMap<Relation, Int>()
        var last: String? = null
        return relations(stories).mapIndexed { i, r ->
            val k = used.getOrDefault(r, 0).also { used[r] = it + 1 }
            val story = stories[i]
            val t: Transition? = when (r) {
                Relation.BREAKING_NEWS -> if (i == 0) p.breakingFirst.getValue(presenter) else p.breakingLater
                Relation.FIRST_STORY -> if (presenter == Presenter.CONVERSATIONAL) story.category?.let { c -> p.firstSection[c]?.let { Transition(it) } } ?: p.first[presenter] else p.first[presenter]
                Relation.RELATED_UPDATE -> p.related.pick(variant + k)
                Relation.FINAL_STORY -> p.final.getValue(presenter)
                Relation.NEW_GEOGRAPHY -> p.scope.getValue(story.scope!!)
                Relation.NEW_SECTION -> p.category.getValue(story.category!!)
                // Same section as the story before: the pause says enough.
                Relation.SAME_TOPIC -> null
                Relation.DEFAULT -> p.next.getValue(presenter).takeIf { it.isNotEmpty() && k % 2 == 0 }?.pick(variant + k / 2)
            }
            // The same words twice running read as a tic: fall back to silence.
            (if (t != null && t.text == last) null else t).also { last = it?.text ?: last }
        }
    }

    // ---- A story ------------------------------------------------------------------------

    /**
     * Everything said for one story, as segments.
     *
     * @param transition from [transitions].
     * @param previousSource the outlet credited for the story before, so the same name isn't
     *   said story after story in a headlines briefing.
     * @param briefingLang the language the presenter speaks (transitions, attribution, notices);
     *   the headline and the story's text are read in [Story.language].
     */
    fun story(
        index: Int,
        total: Int,
        story: Story,
        detail: BriefingDetail,
        briefingLang: String = "en",
        presenter: Presenter = Presenter.ANCHOR,
        transition: Transition? = null,
        previousSource: String? = null,
    ): List<SpeechSegment> {
        val p = phrases(briefingLang)
        val sl = story.language ?: briefingLang
        val out = mutableListOf<SpeechSegment>()
        fun add(type: SegmentType, text: String?, lang: String = briefingLang, pause: Pause = Pause.SENTENCE) {
            val t = text?.trim()?.takeIf { it.isNotEmpty() } ?: return
            out += SpeechSegment(type, t, lang, pause, index)
        }
        val headline = sentence(spokenHeadline(story.title, story.source))
        // The lead-in and the headline in one breath when they're in the same language.
        if (transition != null && transition.joins && sl == briefingLang) add(SegmentType.HEADLINE, "${transition.text} $headline", sl)
        else {
            // A lead-in that can't run into the headline (another language) ends as a sentence: «أولاً.»
            if (transition != null) add(SegmentType.TRANSITION, if (transition.joins) transition.text.trimEnd(',', '،', ':', ' ') + "." else transition.text, pause = Pause.SHORT)
            add(SegmentType.HEADLINE, headline, sl)
        }
        if (story.developing) add(SegmentType.NOTICE, p.developing)
        val credited = (story.via ?: story.source)?.let(::outletName)?.takeIf { it.isNotEmpty() }
        val credit = credited?.let { if (story.via != null && !story.via.equals(story.source, true)) p.via(it) else p.attribution.getValue(presenter)(it) }
        val content = story.content
        when (detail) {
            BriefingDetail.HEADLINES -> {
                // Said once per run of the same outlet (the correspondent always attributes).
                val sameAsBefore = presenter != Presenter.CORRESPONDENT && credited != null && credited.equals(previousSource, true)
                if (!sameAsBefore) add(SegmentType.ATTRIBUTION, credit)
                // One short supporting detail, when the deck adds something to the headline.
                AudioSummary.supportingDetail(story.title, story.subtitle ?: story.summary)?.let { add(SegmentType.CONTEXT, it, sl) }
            }
            BriefingDetail.SUMMARIES -> {
                add(SegmentType.ATTRIBUTION, credit)
                val sentences = AudioSummary.of(story.id, story.title, story.subtitle ?: story.summary, story.body, story.keyPoints, content, sl)
                sentences.forEach { add(SegmentType.SUMMARY, it, sl) }
            }
            BriefingDetail.FULL -> when (content) {
                ContentClass.FULL_ARTICLE, ContentClass.PARTIAL_ARTICLE -> {
                    credited?.let { add(SegmentType.ATTRIBUTION, if (story.via != null && !story.via.equals(story.source, true)) p.via(it) else p.reports(it)) }
                    if (content == ContentClass.PARTIAL_ARTICLE) add(SegmentType.NOTICE, p.excerpt)
                    body(story.body.orEmpty(), sl, index).forEach { out += it }
                    if (content == ContentClass.PARTIAL_ARTICLE) add(SegmentType.NOTICE, p.excerptEnd)
                    else if (presenter != Presenter.MODERN) credited?.let { add(SegmentType.ATTRIBUTION, p.thatReport(it)) }
                }
                ContentClass.RSS_ONLY -> {
                    add(SegmentType.ATTRIBUTION, credit)
                    add(SegmentType.NOTICE, p.summaryOnly)
                    AudioSummary.deck(story.subtitle ?: story.summary, story.title)?.let { add(SegmentType.SUMMARY, it, sl) }
                }
                ContentClass.INSUFFICIENT_CONTENT -> add(SegmentType.ATTRIBUTION, credit)
            }
        }
        // Other outlets are named only where it means something: a breaking or developing story.
        if (story.breaking || story.developing) {
            val others = story.alsoReportedBy.filter { it.isNotBlank() && !it.equals(story.source, true) && !it.equals(story.via, true) }.distinct().take(2)
            if (others.isNotEmpty()) add(SegmentType.ATTRIBUTION, p.alsoReported(others.joinToString(p.and)))
        }
        if (out.isNotEmpty()) out[out.lastIndex] = out.last().copy(pauseAfter = Pause.STORY)
        return out
    }

    /** An article's text as segments: a pause between paragraphs, short headings read as headings. */
    fun body(text: String, lang: String, storyIndex: Int): List<SpeechSegment> =
        text.split(RX_PARAGRAPH).map { clean(it) }.filter { it.isNotEmpty() && !news.openwire.domain.audio.ArticleNarration.isChrome(it) }.map { para ->
            val heading = para.length < 80 && para.last() !in ".!?؟:”\"’…" && para.split(' ').size in 2..10
            if (heading) SpeechSegment(SegmentType.SUBHEADING, "$para.", lang, Pause.SENTENCE, storyIndex)
            else SpeechSegment(SegmentType.ARTICLE_BODY, para, lang, Pause.PARAGRAPH, storyIndex)
        }

    /**
     * The headline for the ear: the newsroom's "BREAKING:" or "Developing:" label goes (the
     * presenter says it in words) and so does a trailing " - Outlet" naming the [source];
     * nothing else changes.
     */
    fun spokenHeadline(title: String, source: String? = null): String {
        var t = title.trim().replace(RX_LABEL, "")
        val tail = RX_TRAILING_SOURCE.find(t)
        if (tail != null && source != null && tail.groupValues[1].trim().equals(source.trim(), ignoreCase = true)) t = t.substring(0, tail.range.first)
        return clean(t)
    }

    // ---- Sign-off -----------------------------------------------------------------------

    /**
     * The sign-off: the presenter's own close; a pointer back to Editrove when the briefing
     * carried breaking news; for the anchor and the friendly host, a farewell where the time
     * of day makes one natural.
     */
    fun signOff(
        topic: String?,
        lang: String = "en",
        presenter: Presenter = Presenter.ANCHOR,
        now: LocalDateTime? = null,
        breakingCount: Int = 0,
        storyCount: Int = 0,
    ): List<SpeechSegment> {
        val p = phrases(lang)
        val slot = now?.let(::slot) ?: Slot.AFTERNOON
        val out = mutableListOf<SpeechSegment>()
        if (breakingCount > 0) out += SpeechSegment(SegmentType.SIGN_OFF, p.breakingOutro(breakingCount), lang, Pause.SENTENCE, storyCount)
        out += SpeechSegment(SegmentType.SIGN_OFF, p.outro.getValue(presenter)(topic?.trim()?.takeIf { it.isNotEmpty() }, slot), lang, Pause.SHORT, storyCount)
        if (now != null) p.farewell[presenter]?.get(slot)?.let { out += SpeechSegment(SegmentType.SIGN_OFF, it, lang, Pause.NONE, storyCount) }
        return out
    }

    /** The sign-off as one line of text. */
    fun outro(topic: String, lang: String = "en", presenter: Presenter = Presenter.ANCHOR, now: LocalDateTime? = null, breaking: Boolean = false): String =
        signOff(topic, lang, presenter, now, if (breaking) 1 else 0).joinToString(" ") { it.text }

    // ---- One article on its own (speaker button, Reader) ------------------------------------

    /** "From Reuters." in [lang] (the article's language, not the app's). */
    fun from(source: String, lang: String) = phrases(lang).from(outletName(source))
    /** "As reported by CNN." in [lang]. */
    fun via(outlet: String, lang: String) = phrases(lang).via(outletName(outlet))

    /**
     * An outlet's name as a presenter says it: a page title's tagline goes ("ABC News - Breaking
     * News, Latest News and Videos" → "ABC News").
     */
    fun outletName(name: String): String = name.trim().split(RX_TAGLINE, limit = 2).first().trim().ifEmpty { name.trim() }
    fun excerptNotice(lang: String) = phrases(lang).excerpt
    fun excerptEnd(lang: String) = phrases(lang).excerptEnd

    private fun sentence(t: String) = if (t.isEmpty() || t.last() in ".?!。؟”\"…") t else "$t."

    /** Strips leftovers that read badly aloud (URLs, bracketed credits, repeated whitespace). */
    fun clean(text: String): String = text
        .replace(RX_1, "")
        .replace(RX_2, "")
        .replace(RX_3, ". ")
        .replace(RX_4, " ")
        .trim()
}

// Compiled once: Android compiles regexes natively (ICU), so building them per call is costly.
private val RX_1 = Regex("https?://\\S+")
private val RX_2 = Regex("\\[[^]]{0,60}]")
private val RX_3 = Regex("\\s*[|•]\\s*")
private val RX_4 = Regex("\\s+")
private val RX_PARAGRAPH = Regex("\\n\\s*\\n")
private val RX_TAGLINE = Regex("\\s+[-–—|:]\\s+")
private val RX_ARABIC = Regex("[\\u0600-\\u06FF]")
private val RX_LATIN = Regex("[A-Za-z]")
private val RX_LABEL = Regex("^\\s*(breaking( news)?|developing( story)?|update[ds]?|live|watch|en direct|última hora|eilmeldung|عاجل|خبر عاجل|مباشر)\\s*[:|\\-–—.]\\s*", RegexOption.IGNORE_CASE)
private val RX_TRAILING_SOURCE = Regex("\\s+[-–—|]\\s+([^-–—|]{2,40})$")
