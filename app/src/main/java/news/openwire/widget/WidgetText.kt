// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import androidx.core.content.res.ResourcesCompat
import kotlin.math.ceil
import news.openwire.R

/**
 * Draws widget text in the app's own fonts. Launchers can't load an app's fonts in a
 * widget, so text is rendered here (the reader's headline and text fonts from Settings ›
 * Appearance, with Bolder Text, and JetBrains Mono) into glyph masks (ALPHA_8 — a quarter of the memory of colour bitmaps) that
 * the layout tints, so light/dark theming still follows the system.
 */
object WidgetText {

    enum class Face(val font: Int, val weight: Int) {
        SERIF_BOLD(R.font.newsreader, 700),
        SANS(R.font.inter, 400),
        SANS_MEDIUM(R.font.inter, 500),
        SANS_SEMIBOLD(R.font.inter, 600),
        MONO_MEDIUM(R.font.jetbrains_mono, 500),
        MONO_SEMIBOLD(R.font.jetbrains_mono, 600),
    }

    private val faces = HashMap<Int, Typeface?>()

    private fun typeface(context: Context, font: Int): Typeface? =
        faces.getOrPut(font) { runCatching { ResourcesCompat.getFont(context, font) }.getOrNull() }

    /**
     * The font file and weight for [face] under the reader's choices: headlines in the primary
     * font, the rest in the secondary, both heavier with Bolder Text; mono never changes.
     */
    private fun resolve(context: Context, face: Face): Pair<Int, Int> {
        if (face == Face.MONO_MEDIUM || face == Face.MONO_SEMIBOLD) return face.font to face.weight
        val prefs = context.getSharedPreferences("openwire_appearance", Context.MODE_PRIVATE)
        val boost = prefs.getInt("font_bold", 0).coerceIn(0, 3) * 100
        if (face == Face.SERIF_BOLD) {
            val p = news.openwire.ui.theme.PrimaryFont.of(prefs.getString("font_primary", null))
            if (p == news.openwire.ui.theme.PrimaryFont.INSTRUMENT_SERIF) {
                val k = boost / 100
                return listOf(R.font.instrument_serif, R.font.instrument_serif_b1, R.font.instrument_serif_b2, R.font.instrument_serif_b3)[k] to 400
            }
            return p.res to (face.weight + boost).coerceIn(p.minWeight, p.maxWeight)
        }
        val w = face.weight + boost
        return when (news.openwire.ui.theme.SecondaryFont.of(prefs.getString("font_secondary", null))) {
            news.openwire.ui.theme.SecondaryFont.INTER -> R.font.inter to w.coerceAtMost(900)
            news.openwire.ui.theme.SecondaryFont.LITERATA -> R.font.literata to w.coerceIn(200, 900)
            news.openwire.ui.theme.SecondaryFont.DOMINE -> R.font.domine to w.coerceIn(400, 700)
            news.openwire.ui.theme.SecondaryFont.MERRIWEATHER -> R.font.merriweather to w.coerceIn(300, 900)
            news.openwire.ui.theme.SecondaryFont.LATO -> when {
                w >= 700 -> R.font.lato_bold; w >= 600 -> R.font.lato_semibold; w >= 500 -> R.font.lato_medium; else -> R.font.lato_regular
            } to 400
            news.openwire.ui.theme.SecondaryFont.ALEO -> R.font.aleo to w.coerceAtMost(900)
            news.openwire.ui.theme.SecondaryFont.GEIST -> R.font.geist to w.coerceAtMost(900)
        }
    }

    private fun paint(context: Context, face: Face, sizeSp: Float, letterSpacingEm: Float): TextPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            val (font, weight) = resolve(context, face)
            typeface = typeface(context, font)
            fontVariationSettings = "'wght' $weight"
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, context.resources.displayMetrics)
            letterSpacing = letterSpacingEm
            color = android.graphics.Color.BLACK
        }

    /**
     * [text] laid out within [maxWidthPx] on at most [maxLines] lines (ellipsized), as a
     * tight glyph mask. [lineHeightSp] sets the line pitch like Compose's lineHeight.
     */
    fun render(
        context: Context, text: String, face: Face, sizeSp: Float, maxWidthPx: Int,
        maxLines: Int = 1, lineHeightSp: Float? = null, letterSpacingEm: Float = 0f,
    ): Bitmap {
        val p = paint(context, face, sizeSp, letterSpacingEm)
        val width = maxWidthPx.coerceAtLeast(1)
        if (maxLines == 1) {
            val line = TextUtils.ellipsize(text, p, width.toFloat(), TextUtils.TruncateAt.END).toString()
            val fm = p.fontMetrics
            val w = ceil(p.measureText(line)).toInt().coerceAtLeast(1)
            val h = ceil(fm.descent - fm.ascent).toInt().coerceAtLeast(1)
            return Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8).also { Canvas(it).drawText(line, 0f, -fm.ascent, p) }
        }
        val extra = lineHeightSp?.let {
            TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, it, context.resources.displayMetrics) - (p.fontMetrics.descent - p.fontMetrics.ascent)
        } ?: 0f
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, p, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setLineSpacing(extra, 1f)
            .setIncludePad(false)
            .build()
        val w = (0 until layout.lineCount).maxOfOrNull { ceil(layout.getLineWidth(it)).toInt() }?.coerceIn(1, width) ?: 1
        val h = layout.height.coerceAtLeast(1)
        return Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8).also { layout.draw(Canvas(it)) }
    }
}
