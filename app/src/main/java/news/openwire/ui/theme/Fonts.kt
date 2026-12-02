// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.ui.theme

import androidx.annotation.FontRes
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import news.openwire.R

/**
 * One variable font file, at each weight from [from] to [to] (in hundreds). [boost] sets every
 * weight that much heavier (bolder text), up to the font's heaviest.
 */
private fun variable(@FontRes res: Int, from: Int = 400, to: Int = 900, boost: Int = 0) = FontFamily(
    (100..900 step 100).map { w ->
        val actual = (maxOf(w, from) + boost).coerceIn(from, to)
        Font(res, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(actual)))
    },
)

/** A family built from fixed cuts ([cuts]: weight to file), each weight answered by the cut [boost] heavier. */
private fun cuts(cuts: List<Pair<Int, Int>>, boost: Int) = FontFamily(
    (100..900 step 100).map { w ->
        val want = w + boost
        val res = cuts.minByOrNull { (cw, _) -> kotlin.math.abs(cw - want) + (if (cw < want) 1 else 0) }!!.second
        Font(res, FontWeight(w))
    },
)

/** A single-weight display face: the one cut answers every weight, so nothing is faked bold. */
private fun singleWeight(@FontRes res: Int, @FontRes italic: Int? = null) = FontFamily(
    (100..900 step 100).flatMap { w ->
        listOfNotNull(Font(res, FontWeight(w)), italic?.let { Font(it, FontWeight(w), FontStyle.Italic) })
    },
)

/**
 * Instrument Serif comes in one weight. For Bolder Text it ships thickened at three strengths
 * (made with `tools/fonts/embolden.py`, renamed "Instrument Serif Editrove Bold 1–3" as the
 * OFL asks of modified fonts).
 */
private val InstrumentBold = listOf(
    R.font.instrument_serif_b1 to R.font.instrument_serif_italic_b1,
    R.font.instrument_serif_b2 to R.font.instrument_serif_italic_b2,
    R.font.instrument_serif_b3 to R.font.instrument_serif_italic_b3,
)

/** Newsreader — Editrove's editorial serif for headlines (variable font, weight axis). */
val NewsreaderFamily = variable(R.font.newsreader, 200, 800)

/** Inter — Editrove's geometric sans for body text. */
val InterFamily = variable(R.font.inter, 100, 900)

/** JetBrains Mono — tickers, timestamps, labels. Never changes with the reader's font choice. */
val JetBrainsMonoFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.jetbrains_mono, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.jetbrains_mono, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.jetbrains_mono, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)

/** The primary font: headlines. [id] is what's saved ("" = Editrove's own). */
enum class PrimaryFont(val id: String, val label: String, @FontRes val res: Int, val minWeight: Int, val maxWeight: Int, val opsz: IntRange?) {
    NEWSREADER("", "Newsreader", R.font.newsreader, 200, 800, 6..72),
    INSTRUMENT_SERIF("instrument_serif", "Instrument Serif", R.font.instrument_serif, 400, 400, null),
    FRAUNCES("fraunces", "Fraunces", R.font.fraunces, 100, 900, 9..144),
    PLAYFAIR("playfair_display", "Playfair Display", R.font.playfair_display, 400, 900, null),
    EB_GARAMOND("eb_garamond", "EB Garamond", R.font.eb_garamond, 400, 800, null),
    ;

    val family: FontFamily get() = family(AppFonts.boost)

    private val families = arrayOfNulls<FontFamily>(4)

    /** This font with every weight [boost] heavier (0, 100, 200 or 300). */
    fun family(boost: Int): FontFamily = families[(boost / 100).coerceIn(0, 3)] ?: synchronized(families) {
        val k = (boost / 100).coerceIn(0, 3)
        families[k] ?: when (this) {
            NEWSREADER -> if (k == 0) NewsreaderFamily else variable(res, minWeight, maxWeight, boost)
            INSTRUMENT_SERIF -> if (k == 0) singleWeight(R.font.instrument_serif, R.font.instrument_serif_italic)
            else InstrumentBold[k - 1].let { (up, it) -> singleWeight(up, it) }
            else -> variable(res, maxOf(100, minWeight / 100 * 100), maxWeight, boost)
        }.also { families[k] = it }
    }

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: NEWSREADER
    }
}

/** The secondary font: article text and the rest of the interface (never the mono labels). */
enum class SecondaryFont(val id: String, val label: String) {
    INTER("", "Inter"),
    LITERATA("literata", "Literata"),
    DOMINE("domine", "Domine"),
    MERRIWEATHER("merriweather", "Merriweather"),
    LATO("lato", "Lato"),
    ALEO("aleo", "Aleo"),
    GEIST("geist", "Geist"),
    ;

    val family: FontFamily get() = family(AppFonts.boost)

    private val families = arrayOfNulls<FontFamily>(4)

    /** This font with every weight [boost] heavier (0, 100, 200 or 300). */
    fun family(boost: Int): FontFamily = families[(boost / 100).coerceIn(0, 3)] ?: synchronized(families) {
        val k = (boost / 100).coerceIn(0, 3)
        families[k] ?: when (this) {
            INTER -> if (k == 0) InterFamily else variable(R.font.inter, 100, 900, boost)
            LITERATA -> variable(R.font.literata, 200, 900, boost)
            DOMINE -> variable(R.font.domine, 400, 700, boost)
            MERRIWEATHER -> variable(R.font.merriweather, 300, 900, boost)
            LATO -> cuts(listOf(400 to R.font.lato_regular, 500 to R.font.lato_medium, 600 to R.font.lato_semibold, 700 to R.font.lato_bold), boost)
            ALEO -> variable(R.font.aleo, 100, 900, boost)
            GEIST -> variable(R.font.geist, 100, 900, boost)
        }.also { families[k] = it }
    }

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: INTER
    }
}

/**
 * The reader's font choice for this run of the app. Set before the first frame (and the
 * activity is recreated when it changes), so every text style built anywhere picks it up.
 */
object AppFonts {
    @Volatile var primary: PrimaryFont = PrimaryFont.NEWSREADER
    @Volatile var secondary: SecondaryFont = SecondaryFont.INTER
    /** Bolder text: 0 (off) to 3; both fonts are set this many steps (×100 weight) heavier. */
    @Volatile var bold: Int = 0
    val boost: Int get() = bold.coerceIn(0, 3) * 100

    /** Headlines. */
    val headline: FontFamily get() = primary.family

    /** Article text and interface. */
    val body: FontFamily get() = secondary.family
}
