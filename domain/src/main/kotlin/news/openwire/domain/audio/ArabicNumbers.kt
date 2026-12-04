// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.domain.audio

/**
 * Numbers written out the way an Arabic newsreader says them, with the counted noun in the
 * right form: خبر واحد، خبران، ثلاثة أخبار … عشرة أخبار، أحد عشر خبراً، مئة خبر.
 *
 * Forms are nominative (the case a number takes as the subject of a sentence, «وفيها ثمانية
 * أخبار»), so the briefing's sentences are written to put counts in that position. Gender
 * polarity for 3–10 and 13–19 follows the noun's gender; 11 and 12 agree with it.
 */
object ArabicNumbers {

    /**
     * A countable noun: singular (with 1, and after hundreds/thousands), dual, plural (3–10)
     * and accusative singular (11–99, «خبراً»).
     */
    data class Noun(val singular: String, val dual: String, val plural: String, val accusative: String, val feminine: Boolean = false)

    val NEWS = Noun("خبر", "خبران", "أخبار", "خبراً")
    val HEADLINE = Noun("عنوان", "عنوانان", "عناوين", "عنواناً")
    val STORY = Noun("قصة", "قصتان", "قصص", "قصةً", feminine = true)
    val MINUTE = Noun("دقيقة", "دقيقتان", "دقائق", "دقيقةً", feminine = true)
    val DOLLAR = Noun("دولار", "دولاران", "دولارات", "دولاراً")
    val EURO = Noun("يورو", "يورو", "يورو", "يورو")
    val POUND = Noun("جنيه إسترليني", "جنيهان إسترلينيان", "جنيهات إسترلينية", "جنيهاً إسترلينياً")
    val THOUSAND = Noun("ألف", "ألفان", "آلاف", "ألفاً")
    val MILLION = Noun("مليون", "مليونان", "ملايين", "مليوناً")
    val BILLION = Noun("مليار", "ملياران", "مليارات", "ملياراً")
    val TRILLION = Noun("تريليون", "تريليونان", "تريليونات", "تريليوناً")

    private val ONES_M = listOf("", "واحد", "اثنان", "ثلاثة", "أربعة", "خمسة", "ستة", "سبعة", "ثمانية", "تسعة", "عشرة")
    private val ONES_F = listOf("", "واحدة", "اثنتان", "ثلاث", "أربع", "خمس", "ست", "سبع", "ثماني", "تسع", "عشر")
    private val TENS = listOf("", "عشرة", "عشرون", "ثلاثون", "أربعون", "خمسون", "ستون", "سبعون", "ثمانون", "تسعون")
    private val HUNDREDS = listOf("", "مئة", "مئتان", "ثلاثمئة", "أربعمئة", "خمسمئة", "ستمئة", "سبعمئة", "ثمانمئة", "تسعمئة")

    /** 1–99 as a number standing before (or without) a counted noun; [feminine] = the noun's gender. */
    private fun below100(n: Int, feminine: Boolean): String {
        require(n in 1..99)
        // The number's own form takes the opposite gender to the noun for 3–10 (polarity);
        // a feminine noun takes the "masculine-looking" form.
        val polar = if (feminine) ONES_F else ONES_M
        return when {
            n <= 10 -> if (n <= 2) (if (feminine) ONES_F[n] else ONES_M[n]) else polar[n]
            n == 11 -> if (feminine) "إحدى عشرة" else "أحد عشر"
            n == 12 -> if (feminine) "اثنتا عشرة" else "اثنا عشر"
            n < 20 -> "${polar[n - 10]} ${if (feminine) "عشرة" else "عشر"}"
            n % 10 == 0 -> TENS[n / 10]
            else -> {
                val unit = n % 10
                val u = when (unit) {
                    1 -> if (feminine) "إحدى" else "واحد"
                    2 -> if (feminine) "اثنتان" else "اثنان"
                    else -> polar[unit]
                }
                "$u و${TENS[n / 10]}"
            }
        }
    }

    /** 1–999 as a plain number. */
    private fun below1000(n: Int, feminine: Boolean): String {
        require(n in 1..999)
        val h = n / 100
        val rest = n % 100
        val parts = mutableListOf<String>()
        if (h > 0) parts += HUNDREDS[h]
        if (rest > 0) parts += below100(rest, feminine)
        return parts.joinToString(" و")
    }

    /**
     * A plain cardinal ("ألفان وستة وعشرون"), any size up to the trillions, for numbers read
     * on their own (years, totals). Zero is «صفر».
     */
    fun cardinal(n: Long, feminine: Boolean = false): String {
        if (n == 0L) return "صفر"
        if (n < 0) return "سالب " + cardinal(-n, feminine)
        val scales = listOf(1_000_000_000_000L to TRILLION, 1_000_000_000L to BILLION, 1_000_000L to MILLION, 1_000L to THOUSAND)
        var left = n
        val parts = mutableListOf<String>()
        for ((size, noun) in scales) {
            val k = left / size
            if (k > 0) {
                // «ألف», not «ألف واحد»: a single thousand/million is the noun alone.
                parts += if (k == 1L) noun.singular else counted(k, noun)
                left %= size
            }
        }
        if (left > 0) parts += below1000(left.toInt(), feminine)
        return parts.joinToString(" و")
    }

    /**
     * [n] of [noun], in the nominative: «خبر واحد»، «خبران»، «ثلاثة أخبار»، «أحد عشر خبراً»،
     * «مئة خبر»، «مئة وخمسة أخبار»، «ثلاثة آلاف دولار».
     */
    fun counted(n: Long, noun: Noun): String {
        require(n >= 0)
        if (n == 0L) return "لا ${noun.plural}"
        if (n == 1L) return "${noun.singular} ${if (noun.feminine) "واحدة" else "واحد"}"
        if (n == 2L) return noun.dual
        // Above 99 the noun follows the last two digits; a round hundred/thousand takes the singular.
        val last = (n % 100).toInt()
        val head = n - last
        val number = when {
            head == 0L -> below100(last, noun.feminine)
            last == 0 -> cardinal(head, noun.feminine)
            last <= 2 -> cardinal(n, noun.feminine)
            else -> cardinal(head, noun.feminine) + " و" + below100(last, noun.feminine)
        }
        val form = when {
            last == 0 -> noun.singular
            last in 1..2 && head > 0 -> noun.singular
            last in 3..10 -> noun.plural
            else -> noun.accusative
        }
        return "$number $form"
    }

    /** "3.5" → «ثلاثة فاصل خمسة»; whole numbers as [cardinal]. Digits after the point are read as a number (3.25 → «ثلاثة فاصل خمسة وعشرون»). */
    fun decimal(text: String): String {
        val clean = toAsciiDigits(text).replace(",", "").replace("٬", "")
        val parts = clean.split('.', '٫')
        val whole = parts[0].toLongOrNull() ?: return text
        if (parts.size < 2 || parts[1].isEmpty() || parts[1].all { it == '0' }) return cardinal(whole)
        val frac = parts[1]
        // A leading zero after the point is spoken ("3.05" → three point zero five).
        val fracWords = if (frac.startsWith("0")) frac.map { if (it == '0') "صفر" else cardinal(it.digitToInt().toLong()) }.joinToString(" ")
        else cardinal(frac.toLongOrNull() ?: return text)
        return "${cardinal(whole)} فاصل $fracWords"
    }

    /** "25" → «خمسة وعشرون في المئة»; "3.5" → «ثلاثة فاصل خمسة في المئة». */
    fun percent(number: String): String = "${decimal(number)} في المئة"

    private val ORD_M = listOf("", "الأول", "الثاني", "الثالث", "الرابع", "الخامس", "السادس", "السابع", "الثامن", "التاسع", "العاشر")
    private val ORD_UNIT = listOf("", "الحادي", "الثاني", "الثالث", "الرابع", "الخامس", "السادس", "السابع", "الثامن", "التاسع")
    private val ORD_F = listOf("", "الأولى", "الثانية", "الثالثة", "الرابعة", "الخامسة", "السادسة", "السابعة", "الثامنة", "التاسعة", "العاشرة")
    private val ORD_UNIT_F = listOf("", "الحادية", "الثانية", "الثالثة", "الرابعة", "الخامسة", "السادسة", "السابعة", "الثامنة", "التاسعة")

    /** The ordinal 1–99 with the article: الأول، الحادي عشر، العشرون، الحادي والثلاثون (feminine: الأولى، الحادية عشرة…). */
    fun ordinal(n: Int, feminine: Boolean = false): String {
        require(n in 1..99)
        return when {
            n <= 10 -> if (feminine) ORD_F[n] else ORD_M[n]
            n < 20 -> "${if (feminine) ORD_UNIT_F[n - 10] else ORD_UNIT[n - 10]} ${if (feminine) "عشرة" else "عشر"}"
            n % 10 == 0 -> "ال" + TENS[n / 10]
            else -> "${if (feminine) ORD_UNIT_F[n % 10] else ORD_UNIT[n % 10]} وال${TENS[n / 10]}"
        }
    }

    /**
     * The genitive/accusative of written-out numbers: the sound plural and dual endings change
     * (عشرون → عشرين، اثنان → اثنين، اثنا عشر → اثني عشر); every other word stays.
     */
    fun genitive(words: String): String = words.split(' ').joinToString(" ") { w ->
        val pre = if (w.startsWith("و") && w.length > 2 && w.drop(1) in OBLIQUE) "و" else ""
        val core = w.removePrefix(pre)
        pre + (OBLIQUE[core] ?: core)
    }

    private val OBLIQUE: Map<String, String> = buildMap {
        TENS.drop(2).forEach { put(it, it.dropLast(2) + "ين") }
        put("اثنان", "اثنين"); put("اثنتان", "اثنتين"); put("اثنا", "اثني"); put("اثنتا", "اثنتي")
        put("مئتان", "مئتين"); put("ألفان", "ألفين"); put("مليونان", "مليونين"); put("ملياران", "مليارين")
    }

    /** Eastern Arabic (٠–٩) and Persian (۰–۹) digits as ASCII digits. */
    fun toAsciiDigits(s: String): String = buildString(s.length) {
        for (c in s) append(
            when (c) {
                in '٠'..'٩' -> '0' + (c - '٠')
                in '۰'..'۹' -> '0' + (c - '۰')
                else -> c
            },
        )
    }
}
