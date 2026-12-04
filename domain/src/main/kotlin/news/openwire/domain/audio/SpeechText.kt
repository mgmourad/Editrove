// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.domain.audio

/**
 * Text prepared for the ear. Display text is never changed: this works on a copy, just
 * before it is handed to the speech engine.
 *
 * - Page leftovers that make no sense aloud go (links, e-mail addresses, bracketed credits,
 *   bullets, "Advertisement").
 * - Abbreviations with full stops ("U.S.", "Mr.") lose them, so a sentence isn't cut in two
 *   and the voice doesn't stop mid-name.
 * - Percentages and amounts of money are said in the listener's order: "$2.4 billion" →
 *   "2.4 billion dollars"; in Arabic, written out with the counted noun in agreement
 *   («مليارا دولار» is avoided in favour of «اثنان فاصل أربعة مليار دولار», «ثلاثة مليارات دولار»).
 * - In Arabic, a few names a voice tends to spell out letter by letter are given in Arabic
 *   letters (Editrove → إيديتروف, NATO → الناتو). Nothing is translated or explained.
 */
object SpeechText {

    /** Text for [lang]'s voice. */
    fun prepare(text: String, lang: String): String {
        var t = common(text)
        t = if (lang == "ar") arabic(t) else if (lang == "en") english(t) else other(t)
        return t.replace(RX_SPACES, " ").trim()
    }

    /** Splits text into sentences, respecting the abbreviations [prepare] has already merged. */
    fun sentences(text: String): List<String> {
        val parts = text.split(RX_SENTENCE).map { it.trim() }.filter { it.isNotEmpty() }
        // "… over Republican R. Brad Finstad": a lone initial doesn't end a sentence.
        val out = ArrayList<String>(parts.size)
        for (p in parts) if (out.isNotEmpty() && RX_ENDS_WITH_INITIAL.containsMatchIn(out.last())) out[out.lastIndex] = out.last() + " " + p else out += p
        return out
    }

    private fun common(text: String): String = text
        .replace(RX_DATELINE, "")
        .replace(RX_URL, "")
        .replace(RX_EMAIL, "")
        .replace(RX_CREDIT, "")
        .replace(RX_AD, " ")
        .replace(RX_BULLET, ". ")
        .replace(' ', ' ')
        .replace("…", "...")
        .replace(RX_ELLIPSIS, "… ")
        .replace(RX_DASH_PAIR, ", ")

    // ---- English ------------------------------------------------------------------------

    private fun english(text: String): String {
        var t = text
        ABBREVIATIONS_EN.forEach { (from, to) -> t = t.replace(from, to) }
        t = t.replace(RX_INITIALS) { it.value.replace(".", "") }
        // "3.05am" (British/Asian style) is a time, not three point oh five.
        t = t.replace(RX_TIME_DOT) { "${it.groupValues[1]}:${it.groupValues[2]} ${it.groupValues[3].uppercase()}" }
        t = t.replace(RX_MONEY_EN) { m ->
            val sym = m.groupValues[1]; val num = m.groupValues[2]; val scale = m.groupValues[3].lowercase()
            val unit = CURRENCY_EN[sym] ?: return@replace m.value
            // "$2.4 billion transit plan": the amount describes a noun ("dollar", not "dollars"),
            // which the engine's own reading gets right; reorder only where it ends the phrase.
            val next = RX_NEXT_WORD.find(t, m.range.last + 1)?.groupValues?.get(1)
            if (next != null && next.first().isLowerCase() && next.lowercase() !in FUNCTION_WORDS_EN) return@replace m.value
            val plural = if (num == "1" && scale.isEmpty()) unit.first else unit.second
            listOf(num, scaleWord(scale), plural).filter { it.isNotEmpty() }.joinToString(" ")
        }
        t = t.replace(RX_PERCENT) { "${it.groupValues[1]} percent" }
        return t
    }

    private fun scaleWord(s: String) = when (s) { "k" -> "thousand"; "m", "mn" -> "million"; "bn", "b" -> "billion"; "tn", "t" -> "trillion"; else -> s }

    // ---- French, Spanish, German: only the shared clean-up and percent ---------------------

    private fun other(text: String): String = text.replace(RX_INITIALS) { it.value.replace(".", "") }

    // ---- Arabic -------------------------------------------------------------------------

    private fun arabic(text: String): String {
        var t = text
        NAMES_AR.forEach { (from, to) -> t = t.replace(Regex("\\b${Regex.escape(from)}\\b"), to) }
        // Money: "$2.4 billion", "2.4 مليار دولار", "$500".
        t = t.replace(RX_MONEY_EN) { m ->
            val noun = when (m.groupValues[1]) { "$", "US$" -> ArabicNumbers.DOLLAR; "€" -> ArabicNumbers.EURO; "£" -> ArabicNumbers.POUND; else -> return@replace m.value }
            arabicAmountAt(t, m.range.first, m.groupValues[2], m.groupValues[3].lowercase(), noun)
        }
        t = t.replace(RX_PERCENT_AR) { m -> oblique(t, m.range.first, ArabicNumbers.percent(m.groupValues[1])) }
        // Decimals in Arabic text ("3.5 مليار") are read as «ثلاثة فاصل خمسة».
        t = t.replace(RX_DECIMAL_AR) { m -> oblique(t, m.range.first, ArabicNumbers.decimal(m.value)) }
        return t
    }

    /**
     * A written-out number after a preposition or as the second term of an iḍāfa («بنسبة»،
     * «بقيمة»، «إلى») is genitive: «بنسبة عشرين في المئة»، «بقيمة اثنين فاصل أربعة مليار».
     * Elsewhere the nominative stays.
     */
    private fun oblique(text: String, at: Int, words: String): String {
        val before = RX_LAST_WORD.find(text.substring(0, at).trimEnd())?.value ?: return words
        if (before !in GENITIVE_BEFORE_AR) return words
        return ArabicNumbers.genitive(words)
    }

    private fun arabicAmountAt(text: String, at: Int, number: String, scale: String, noun: ArabicNumbers.Noun) = oblique(text, at, arabicAmount(number, scale, noun))

    private fun arabicAmount(number: String, scale: String, noun: ArabicNumbers.Noun): String {
        val scaleNoun = when (scale) {
            "k", "thousand" -> ArabicNumbers.THOUSAND
            "m", "mn", "million" -> ArabicNumbers.MILLION
            "b", "bn", "billion" -> ArabicNumbers.BILLION
            "t", "tn", "trillion" -> ArabicNumbers.TRILLION
            else -> null
        }
        val clean = number.replace(",", "")
        val whole = clean.toLongOrNull()
        // A decimal amount keeps the noun in the singular ("2.4 billion dollars" → «اثنان فاصل أربعة مليار دولار»).
        if (whole == null) return listOfNotNull(ArabicNumbers.decimal(clean), scaleNoun?.singular, noun.singular).joinToString(" ")
        return if (scaleNoun != null) "${ArabicNumbers.counted(whole, scaleNoun)} ${noun.singular}" else ArabicNumbers.counted(whole, noun)
    }

    /** Organisations and products Arabic newsrooms name in Arabic letters; the voices read the Latin spelling letter by letter. */
    private val NAMES_AR = listOf(
        "Editrove" to "إيديتروف",
        // Outlets as Arabic newsrooms name them (longest first, so "BBC News" isn't left half-done).
        "BBC News" to "بي بي سي نيوز", "Sky News" to "سكاي نيوز", "Fox News" to "فوكس نيوز", "CBS News" to "سي بي إس نيوز",
        "NBC News" to "إن بي سي نيوز", "ABC News" to "إيه بي سي نيوز", "AP News" to "أسوشيتد برس", "Associated Press" to "أسوشيتد برس",
        "Al Jazeera" to "الجزيرة", "The New York Times" to "نيويورك تايمز", "New York Times" to "نيويورك تايمز",
        "The Washington Post" to "واشنطن بوست", "Washington Post" to "واشنطن بوست", "The Guardian" to "الغارديان",
        "Financial Times" to "فايننشال تايمز", "The Wall Street Journal" to "وول ستريت جورنال", "Wall Street Journal" to "وول ستريت جورنال",
        "Bloomberg" to "بلومبرغ", "CNBC" to "سي إن بي سي", "AFP" to "فرانس برس", "France 24" to "فرانس 24", "Axios" to "أكسيوس", "Politico" to "بوليتيكو",
        "NATO" to "الناتو",
        "OPEC" to "أوبك",
        "UNESCO" to "اليونسكو",
        "UNICEF" to "اليونيسف",
        "FIFA" to "فيفا",
        "UEFA" to "يويفا",
        "OpenAI" to "أوبن إيه آي",
        "ChatGPT" to "تشات جي بي تي",
        "Google" to "غوغل",
        "Apple" to "آبل",
        "Microsoft" to "مايكروسوفت",
        "Amazon" to "أمازون",
        "Meta" to "ميتا",
        "Tesla" to "تسلا",
        "Nvidia" to "إنفيديا",
        "Netflix" to "نتفليكس",
        "BBC" to "بي بي سي",
        "CNN" to "سي إن إن",
        "Reuters" to "رويترز",
    )

    private val ABBREVIATIONS_EN = listOf(
        "U.S.A." to "USA", "U.S." to "US", "U.K." to "UK", "U.N." to "UN", "E.U." to "EU",
        "Mr." to "Mr", "Mrs." to "Mrs", "Ms." to "Ms", "Dr." to "Dr", "Prof." to "Prof", "Sen." to "Senator", "Rep." to "Representative",
        "Gov." to "Governor", "Gen." to "General", "Lt." to "Lieutenant", "Sgt." to "Sergeant", "St." to "St", "Jr." to "Junior", "Sr." to "Senior",
        "vs." to "versus", "approx." to "approximately", "Inc." to "Inc", "Corp." to "Corp", "Ltd." to "Ltd", "Co." to "Co",
        "a.m." to "AM", "p.m." to "PM", "e.g." to "for example", "i.e." to "that is", "etc." to "etcetera",
    )

    private val FUNCTION_WORDS_EN = setOf(
        "in", "to", "for", "of", "and", "or", "on", "from", "by", "a", "an", "the", "this", "that", "last", "per", "after", "over", "with",
        "at", "as", "is", "was", "were", "are", "will", "would", "has", "have", "had", "than", "into", "since", "but", "while", "a year", "each",
    )

    /** Words after which a number is genitive: prepositions and the nouns news copy puts before amounts. */
    private val GENITIVE_BEFORE_AR = setOf(
        "بنسبة", "نسبة", "بقيمة", "قيمة", "بمقدار", "مقدار", "بمعدل", "معدل", "بحوالي", "حوالي", "نحو", "قرابة", "بنحو", "إلى", "عند", "من", "عن",
        "على", "حتى", "بأكثر", "أكثر", "أقل", "مستوى", "بواقع", "ب",
    )

    private val CURRENCY_EN = mapOf("$" to ("dollar" to "dollars"), "US$" to ("dollar" to "dollars"), "€" to ("euro" to "euros"), "£" to ("pound" to "pounds"))
}

// Compiled once: Android compiles regexes natively (ICU), so building them per call is costly.
private val RX_URL = Regex("(https?://|www\\.)\\S+")
private val RX_EMAIL = Regex("\\b[\\w.+-]+@[\\w-]+\\.[\\w.]+\\b")
private val RX_CREDIT = Regex("\\[[^]]{0,60}]|\\((?:Photo|Image|Getty|AP Photo|Reuters)[^)]{0,60}\\)", RegexOption.IGNORE_CASE)
private val RX_AD = Regex("(?m)^\\s*(Advertisement|ADVERTISEMENT|Story continues below advertisement|إعلان)\\s*$")
private val RX_BULLET = Regex("\\s*[|•·▪►]\\s+")
private val RX_ELLIPSIS = Regex("\\.{3,}\\s*")
private val RX_DASH_PAIR = Regex("\\s+[—–]\\s+")
private val RX_SPACES = Regex("[ \\t]+")
/** Single capitals with full stops ("J. K.", "D.C.") lose the stops; a sentence end needs a word before it. */
private val RX_INITIALS = Regex("\\b(?:[A-Z]\\.){2,}(?=\\s|,|$)")
private val RX_MONEY_EN = Regex("(US\\$|\\$|€|£)\\s?(\\d+(?:,\\d{3})*(?:\\.\\d+)?)(?:\\s?(k|m|mn|bn|b|tn|t|thousand|million|billion|trillion)\\b)?", RegexOption.IGNORE_CASE)
private val RX_PERCENT = Regex("(\\d+(?:\\.\\d+)?)\\s?%")
private val RX_PERCENT_AR = Regex("([\\d٠-٩]+(?:[.٫][\\d٠-٩]+)?)\\s?[%٪]")
private val RX_DECIMAL_AR = Regex("(?<![\\d٠-٩.٫])[\\d٠-٩]+[.٫][\\d٠-٩]+(?![\\d٠-٩.٫])")
private val RX_NEXT_WORD = Regex("\\G\\s+([A-Za-z]+)")
private val RX_LAST_WORD = Regex("[\\p{L}]+$")
private val RX_ENDS_WITH_INITIAL = Regex("(^|\\s)[A-Z]\\.$")
/** "SEOUL:", "WASHINGTON (Reuters) -" at the start of a report. */
private val RX_DATELINE = Regex("(?m)^[A-Z][A-Z .,'’-]{2,40}(\\s*\\([^)]{2,30}\\))?\\s*[:—–-]\\s+(?=[A-Z\"“])")
private val RX_TIME_DOT = Regex("\\b(\\d{1,2})\\.(\\d{2})\\s?(am|pm)\\b", RegexOption.IGNORE_CASE)
private val RX_SENTENCE = Regex("(?<=[.!?؟][\"”’»)]?)\\s+")
