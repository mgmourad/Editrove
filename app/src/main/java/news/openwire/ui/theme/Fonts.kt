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
 *
 * It is condensed, so matching x-heights alone still reads small next to the other headline
 * faces: the whole family is normalized to 0.539 rather than the shared 0.431, a quarter larger.
 */
private val InstrumentBold = listOf(
    R.font.instrument_serif_b1 to R.font.instrument_serif_italic_b1,
    R.font.instrument_serif_b2 to R.font.instrument_serif_italic_b2,
    R.font.instrument_serif_b3 to R.font.instrument_serif_italic_b3,
)

/** Zilla Slab's four cuts, lightest first. */
private val ZillaCuts = listOf(
    400 to R.font.zilla_slab_regular,
    500 to R.font.zilla_slab_medium,
    600 to R.font.zilla_slab_semibold,
    700 to R.font.zilla_slab_bold,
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

/**
 * The primary font: headlines. [id] is what's saved ("" = Editrove's own).
 *
 * Anton holds the empty id, so it is what a reader gets who has never chosen — the paper's
 * own voice. Newsreader keeps its place in the list and keeps the wordmark, which is drawn
 * from it by name and never follows this choice.
 */
enum class PrimaryFont(
    val id: String,
    val label: String,
    @FontRes val res: Int,
    val minWeight: Int,
    val maxWeight: Int,
    val opsz: IntRange?,
    /**
     * A display face: one weight, no italic, and letterforms drawn for six words at thirty
     * points. It sets headlines and nothing else — see [AppFonts.editorial].
     */
    val display: Boolean = false,
) {
    ANTON("", "Anton", R.font.anton, 400, 400, null, display = true),
    NEWSREADER("newsreader", "Newsreader", R.font.newsreader, 200, 800, 6..72),
    INSTRUMENT_SERIF("instrument_serif", "Instrument Serif", R.font.instrument_serif, 400, 400, null),
    FRAUNCES("fraunces", "Fraunces", R.font.fraunces, 100, 900, 9..144),
    PLAYFAIR("playfair_display", "Playfair Display", R.font.playfair_display, 400, 900, null),
    EB_GARAMOND("eb_garamond", "EB Garamond", R.font.eb_garamond, 400, 800, null),
    ZILLA_SLAB("zilla_slab", "Zilla Slab", R.font.zilla_slab_regular, 400, 700, null),
    LIBRE_FRANKLIN("libre_franklin", "Libre Franklin", R.font.libre_franklin, 100, 900, null),
    BEBAS_NEUE("bebas_neue", "Bebas Neue", R.font.bebas_neue, 400, 400, null, display = true),
    ;

    /**
     * How much larger than the size asked for a headline is set in this face. Every face is
     * normalised to one x-height, but width is not height: a condensed face fits more letters
     * into a line and so reads smaller beside the text next to it. The condensed ones are given
     * the room back; the rest get the small lift the paper wanted anyway.
     */
    val headroom: Float get() = if (display) 1.34f else 1.12f

    /** Capital height as a share of the em, after the normaliser: how much of the size shows. */
    val capShare: Float get() = if (display) 0.549f else 0.62f

    /**
     * The most a headline's lines may be set apart, as a share of its size. A display face is
     * all capitals with nothing below the baseline, so the leading drawn for a serif with
     * descenders opens a gutter between its lines; it is set solid, and the rest nearly so.
     * Styles that ask for less than this keep what they asked for.
     */
    val leading: Float get() = if (display) 0.86f else 1.06f

    val family: FontFamily get() = family(AppFonts.boost)

    private val families = arrayOfNulls<FontFamily>(4)

    /** This font with every weight [boost] heavier (0, 100, 200 or 300). */
    fun family(boost: Int): FontFamily = families[(boost / 100).coerceIn(0, 3)] ?: synchronized(families) {
        val k = (boost / 100).coerceIn(0, 3)
        families[k] ?: when (this) {
            NEWSREADER -> if (k == 0) NewsreaderFamily else variable(res, minWeight, maxWeight, boost)
            INSTRUMENT_SERIF -> if (k == 0) singleWeight(R.font.instrument_serif, R.font.instrument_serif_italic)
            else InstrumentBold[k - 1].let { (up, it) -> singleWeight(up, it) }
            // One cut, every weight: a display face has no bold, and a faked one is a smear.
            ANTON, BEBAS_NEUE -> singleWeight(res)
            ZILLA_SLAB -> cuts(ZillaCuts, boost)
            else -> variable(res, maxOf(100, minWeight / 100 * 100), maxWeight, boost)
        }.also { families[k] = it }
    }

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: ANTON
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

/** Where a font answers one weight: its file, and the 'wght' to set when the file is variable. */
class Cut(@FontRes val res: Int, val wght: Int?)

/** Which [Cut] answers each weight, with Bolder Text ([boost]) applied. */
private fun variableCut(@FontRes res: Int, from: Int, to: Int, w: Int, boost: Int) = Cut(res, (maxOf(w, from) + boost).coerceIn(from, to))

private fun fixedCut(cuts: List<Pair<Int, Int>>, w: Int, boost: Int): Cut {
    val want = w + boost
    return Cut(cuts.minByOrNull { (cw, _) -> kotlin.math.abs(cw - want) + (if (cw < want) 1 else 0) }!!.second, null)
}

/** The primary font's file for weight [w] (the same choice its own family makes). */
fun PrimaryFont.cut(w: Int, boost: Int, italic: Boolean = false): Cut = when (this) {
    PrimaryFont.INSTRUMENT_SERIF -> {
        val k = (boost / 100).coerceIn(0, 3)
        val (up, it) = if (k == 0) R.font.instrument_serif to R.font.instrument_serif_italic else InstrumentBold[k - 1]
        Cut(if (italic) it else up, null)
    }
    PrimaryFont.NEWSREADER -> variableCut(res, minWeight, maxWeight, w, boost)
    PrimaryFont.ANTON, PrimaryFont.BEBAS_NEUE -> Cut(res, null)
    PrimaryFont.ZILLA_SLAB -> fixedCut(ZillaCuts, w, boost)
    else -> variableCut(res, maxOf(100, minWeight / 100 * 100), maxWeight, w, boost)
}

/** The secondary font's file for weight [w]. */
fun SecondaryFont.cut(w: Int, boost: Int): Cut = when (this) {
    SecondaryFont.INTER -> variableCut(R.font.inter, 100, 900, w, boost)
    SecondaryFont.LITERATA -> variableCut(R.font.literata, 200, 900, w, boost)
    SecondaryFont.DOMINE -> variableCut(R.font.domine, 400, 700, w, boost)
    SecondaryFont.MERRIWEATHER -> variableCut(R.font.merriweather, 300, 900, w, boost)
    SecondaryFont.LATO -> fixedCut(listOf(400 to R.font.lato_regular, 500 to R.font.lato_medium, 600 to R.font.lato_semibold, 700 to R.font.lato_bold), w, boost)
    SecondaryFont.ALEO -> variableCut(R.font.aleo, 100, 900, w, boost)
    SecondaryFont.GEIST -> variableCut(R.font.geist, 100, 900, w, boost)
}

/**
 * Arabic (right-to-left) headline fonts. "" is the phone's own Arabic font. Every file is cut
 * down to Arabic and sized to one optical body height (`tools/fonts/normalize.py`), so each
 * reads at the same size as the others and alongside the headline font.
 *
 * Aref Ruqaa is the one exception: a Ruqaa hand draws small bodies under tall strokes, so at the
 * shared 0.420 it reads smaller than the rest. It is normalized to 0.525, a quarter larger.
 */
enum class ArabicHeadlineFont(val id: String, val label: String) {
    ALEXANDRIA("", "Alexandria"),
    PHONE("phone", ""),
    CAIRO("cairo", "Cairo"),
    AMIRI("amiri", "Amiri"),
    READEX_PRO("readex_pro", "Readex Pro"),
    LALEZAR("lalezar", "Lalezar"),
    AREF_RUQAA("aref_ruqaa", "Aref Ruqaa"),
    ;

    fun cut(w: Int, boost: Int): Cut? = when (this) {
        PHONE -> null
        ALEXANDRIA -> variableCut(R.font.ar_alexandria, 100, 900, w, boost)
        CAIRO -> variableCut(R.font.ar_cairo, 200, 1000, w, boost)
        AMIRI -> fixedCut(listOf(400 to R.font.ar_amiri_regular, 700 to R.font.ar_amiri_bold), w, boost)
        READEX_PRO -> variableCut(R.font.ar_readex_pro, 160, 700, w, boost)
        LALEZAR -> Cut(R.font.ar_lalezar, null)
        AREF_RUQAA -> fixedCut(listOf(400 to R.font.ar_aref_ruqaa_regular, 700 to R.font.ar_aref_ruqaa_bold), w, boost)
    }

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: ALEXANDRIA
    }
}

/** Arabic (right-to-left) fonts for article text and the rest of the interface. */
enum class ArabicBodyFont(val id: String, val label: String) {
    RUBIK("", "Rubik"),
    PHONE("phone", ""),
    IBM_PLEX("ibm_plex_sans_arabic", "IBM Plex Sans Arabic"),
    LATEEF("lateef", "Lateef"),
    MARKAZI("markazi_text", "Markazi Text"),
    NOTO_NASKH("noto_naskh_arabic", "Noto Naskh Arabic"),
    ;

    fun cut(w: Int, boost: Int): Cut? = when (this) {
        PHONE -> null
        IBM_PLEX -> fixedCut(listOf(300 to R.font.ar_plex_light, 400 to R.font.ar_plex_regular, 500 to R.font.ar_plex_medium, 600 to R.font.ar_plex_semibold, 700 to R.font.ar_plex_bold), w, boost)
        LATEEF -> fixedCut(listOf(300 to R.font.ar_lateef_light, 400 to R.font.ar_lateef_regular, 500 to R.font.ar_lateef_medium, 600 to R.font.ar_lateef_semibold, 700 to R.font.ar_lateef_bold, 800 to R.font.ar_lateef_extrabold), w, boost)
        MARKAZI -> variableCut(R.font.ar_markazi, 400, 700, w, boost)
        RUBIK -> variableCut(R.font.ar_rubik, 300, 900, w, boost)
        NOTO_NASKH -> variableCut(R.font.ar_noto_naskh, 400, 700, w, boost)
    }

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: RUBIK
    }
}

/**
 * One weight (and slant) of a two-script font: the Latin font first, then the Arabic one, glyph
 * by glyph, so a headline that mixes the two takes each script from its own font. Built with
 * Android's custom fallback (Android 10 and later).
 */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private class PairedFont(
    override val weight: FontWeight,
    override val style: FontStyle,
    val latin: (Int) -> Cut,
    val latinItalic: ((Int) -> Cut)?,
    val arabic: (Int) -> Cut,
    val extraAxes: String = "",
) : androidx.compose.ui.text.font.AndroidFont(
    androidx.compose.ui.text.font.FontLoadingStrategy.Blocking, PairedLoader, FontVariation.Settings(),
)

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private object PairedLoader : androidx.compose.ui.text.font.AndroidFont.TypefaceLoader {
    override fun loadBlocking(context: android.content.Context, font: androidx.compose.ui.text.font.AndroidFont): android.graphics.Typeface? {
        if (android.os.Build.VERSION.SDK_INT < 29) return null
        val f = font as PairedFont
        return Paired.typeface(context.resources, f)
    }

    override suspend fun awaitLoad(context: android.content.Context, font: androidx.compose.ui.text.font.AndroidFont) = loadBlocking(context, font)
}

@androidx.annotation.RequiresApi(29)
private object Paired {
    private fun font(res: android.content.res.Resources, cut: Cut, weight: Int, italic: Boolean, extra: String): android.graphics.fonts.Font {
        val axes = listOfNotNull(cut.wght?.let { "'wght' $it" }, extra.takeIf { it.isNotBlank() && cut.wght != null }).joinToString(", ")
        return android.graphics.fonts.Font.Builder(res, cut.res)
            .setWeight(weight)
            .setSlant(if (italic) android.graphics.fonts.FontStyle.FONT_SLANT_ITALIC else android.graphics.fonts.FontStyle.FONT_SLANT_UPRIGHT)
            .apply { if (axes.isNotEmpty()) setFontVariationSettings(axes) }
            .build()
    }

    fun typeface(res: android.content.res.Resources, f: PairedFont): android.graphics.Typeface? = runCatching {
        val w = f.weight.weight.coerceIn(1, 1000)
        val italic = f.style == FontStyle.Italic && f.latinItalic != null
        val latinCut = if (italic) f.latinItalic!!(w) else f.latin(w)
        val latin = android.graphics.fonts.FontFamily.Builder(font(res, latinCut, w, italic, f.extraAxes)).build()
        val arabic = android.graphics.fonts.FontFamily.Builder(font(res, f.arabic(w), w, false, "")).build()
        android.graphics.Typeface.CustomFallbackBuilder(latin)
            .addCustomFallback(arabic)
            .setSystemFallback("sans-serif")
            .setStyle(android.graphics.fonts.FontStyle(w, if (italic) android.graphics.fonts.FontStyle.FONT_SLANT_ITALIC else android.graphics.fonts.FontStyle.FONT_SLANT_UPRIGHT))
            .build()
    }.onFailure { android.util.Log.w("EditroveFonts", "paired font ${f.weight.weight}: ${it.message}") }.getOrNull()
}

/** A whole family (every weight, and italics where the Latin font has them) pairing [latin] with [arabic]. */
private fun pairedFamily(latin: (Int) -> Cut, latinItalic: ((Int) -> Cut)?, arabic: (Int) -> Cut, extraAxes: String = ""): FontFamily = FontFamily(
    (100..900 step 100).flatMap { w ->
        listOfNotNull(
            PairedFont(FontWeight(w), FontStyle.Normal, latin, latinItalic, arabic, extraAxes),
            latinItalic?.let { PairedFont(FontWeight(w), FontStyle.Italic, latin, latinItalic, arabic, extraAxes) },
        )
    },
)

/**
 * The reader's font choice for this run of the app. Set before the first frame (and the
 * activity is recreated when it changes), so every text style built anywhere picks it up.
 */
object AppFonts {
    @Volatile var primary: PrimaryFont = PrimaryFont.ANTON
    @Volatile var secondary: SecondaryFont = SecondaryFont.INTER
    /** Arabic text's fonts: Editrove's own two unless the reader picked others. */
    @Volatile var arabicHeadline: ArabicHeadlineFont = ArabicHeadlineFont.ALEXANDRIA
    @Volatile var arabicBody: ArabicBodyFont = ArabicBodyFont.RUBIK
    /** Bolder text: 0 (off) to 3; both fonts are set this many steps (×100 weight) heavier. */
    @Volatile var bold: Int = 0
    val boost: Int get() = bold.coerceIn(0, 3) * 100

    /** Arabic fonts need Android 10's custom fallback; earlier phones keep their own Arabic font. */
    private val pairing = android.os.Build.VERSION.SDK_INT >= 29

    private val paired = HashMap<String, FontFamily>()

    /**
     * The reading serif: a standfirst, a pull quote, a drop cap, the italic line under a
     * nameplate, an Opinion page's own voice. The reader's headline face sets these as well —
     * unless it is a display face, and then it does not. Anton has one weight and no italic,
     * and a pull quote set in it is not a style but a mistake; the headline stays theirs and
     * the reading text falls back to Editrove's own serif.
     */
    val editorial: FontFamily get() {
        if (!primary.display) return headline
        val ar = arabicHeadline
        val p = PrimaryFont.NEWSREADER
        if (!pairing || ar == ArabicHeadlineFont.PHONE) return p.family
        val b = boost
        return synchronized(paired) {
            paired.getOrPut("e:${p.name}:${ar.name}:$b") {
                pairedFamily(latin = { w -> p.cut(w, b) }, latinItalic = null, arabic = { w -> ar.cut(w, b)!! })
            }
        }
    }

    /** Headlines: the headline font, with the Arabic headline font for Arabic letters. */
    val headline: FontFamily get() {
        val ar = arabicHeadline
        if (!pairing || ar == ArabicHeadlineFont.PHONE) return primary.family
        val p = primary; val b = boost
        return synchronized(paired) {
            paired.getOrPut("h:${p.name}:${ar.name}:$b") {
                pairedFamily(
                    latin = { w -> p.cut(w, b) },
                    latinItalic = if (p == PrimaryFont.INSTRUMENT_SERIF) { w -> p.cut(w, b, italic = true) } else null,
                    arabic = { w -> ar.cut(w, b)!! },
                )
            }
        }
    }

    /** Article text and interface: the text font, with the Arabic text font for Arabic letters. */
    val body: FontFamily get() {
        val ar = arabicBody
        if (!pairing || ar == ArabicBodyFont.PHONE) return secondary.family
        val s = secondary; val b = boost
        return synchronized(paired) {
            paired.getOrPut("b:${s.name}:${ar.name}:$b") { pairedFamily(latin = { w -> s.cut(w, b) }, latinItalic = null, arabic = { w -> ar.cut(w, b)!! }) }
        }
    }

    /**
     * The headline font at one point on its axes ([VariableType]), still paired with the Arabic
     * headline font; null when no Arabic font is chosen (the plain font is used).
     */
    fun pairedHeadlineAt(font: PrimaryFont, weight: Int, opsz: Int?): FontFamily? {
        val ar = arabicHeadline
        if (!pairing || ar == ArabicHeadlineFont.PHONE) return null
        val b = boost
        return synchronized(paired) {
            paired.getOrPut("v:${font.name}:${ar.name}:$b:$weight:${opsz ?: 0}") {
                val opszAxis = opsz?.let { "'opsz' $it" }.orEmpty()
                // [weight] already carries the Bolder Text boost: the Arabic cut takes it as it is.
                FontFamily(PairedFont(FontWeight(weight), FontStyle.Normal, { Cut(font.res, weight) }, null, { w -> ar.cut(w, 0)!! }, opszAxis))
            }
        }
    }
}
