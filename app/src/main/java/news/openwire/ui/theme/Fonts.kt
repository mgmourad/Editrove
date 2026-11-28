// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.ui.theme

import androidx.annotation.FontRes
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import news.openwire.R

/** One variable font file, at each weight from [from] to [to] (in hundreds). */
private fun variable(@FontRes res: Int, from: Int = 400, to: Int = 900) = FontFamily(
    (from..to step 100).map { w -> Font(res, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w))) },
)

/** A single-weight display face: the one cut answers every weight, so nothing is faked bold. */
private fun singleWeight(@FontRes res: Int, @FontRes italic: Int? = null) = FontFamily(
    (100..900 step 100).flatMap { w ->
        listOfNotNull(Font(res, FontWeight(w)), italic?.let { Font(it, FontWeight(w), FontStyle.Italic) })
    },
)

/** Newsreader — Editrove's editorial serif for headlines (variable font, weight axis). */
val NewsreaderFamily = variable(R.font.newsreader, 400, 800)

/** Inter — Editrove's geometric sans for body text. */
val InterFamily = variable(R.font.inter, 400, 800)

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

    val family: FontFamily by lazy {
        when (this) {
            NEWSREADER -> NewsreaderFamily
            INSTRUMENT_SERIF -> singleWeight(R.font.instrument_serif, R.font.instrument_serif_italic)
            else -> variable(res, maxOf(100, minWeight / 100 * 100), maxWeight)
        }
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

    val family: FontFamily by lazy {
        when (this) {
            INTER -> InterFamily
            LITERATA -> variable(R.font.literata, 200, 900)
            DOMINE -> variable(R.font.domine, 400, 700)
            MERRIWEATHER -> variable(R.font.merriweather, 300, 900)
            LATO -> FontFamily(
                Font(R.font.lato_regular, FontWeight.Normal), Font(R.font.lato_medium, FontWeight.Medium),
                Font(R.font.lato_semibold, FontWeight.SemiBold), Font(R.font.lato_bold, FontWeight.Bold),
            )
            ALEO -> variable(R.font.aleo, 100, 900)
            GEIST -> variable(R.font.geist, 100, 900)
        }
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

    /** Headlines. */
    val headline: FontFamily get() = primary.family

    /** Article text and interface. */
    val body: FontFamily get() = secondary.family
}
