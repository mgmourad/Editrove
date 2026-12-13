// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Liquid Glass design tokens that have no Material 3 equivalent. Values mirror the
 * CSS custom properties in the reference prototype (`:root` / `html.light-theme`).
 */
@Immutable
data class GlassTokens(
    val isDark: Boolean,
    val canvas: Color,
    val deviceBg: Color,
    val glassSurface: Color,
    val glassElevated: Color,
    val glassPill: Color,
    val specularHighlight: Color,
    val specularBorder: Color,
    val innerBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentSoft: Color,
    val indigo: Color,
    /** Hairline used for dividers and pill borders (white/10 in dark). */
    val hairline: Color,
    /** Fill for neutral chips (white/10 in dark). */
    val chipFill: Color,
    val shadow: Color,
    /** Ambient mesh glows: indigo top-left, rose top-right, emerald bottom. */
    val meshIndigo: Color,
    val meshRose: Color,
    val meshEmerald: Color,
    /** The Newspaper theme: flat newsprint, ruled boxes, square corners. */
    val paper: Boolean = false,
    /** Column and box rules (Newspaper); the hairline elsewhere. */
    val rule: Color = hairline,
    /** Text and icons set on the accent colour. */
    val onAccent: Color = Color.White,
)

private val DarkTokens = GlassTokens(
    isDark = true,
    canvas = ObsidianCanvas,
    deviceBg = Obsidian,
    glassSurface = GlassSurfaceDark,
    glassElevated = GlassElevatedDark,
    glassPill = GlassPillDark,
    specularHighlight = SpecularHighlight,
    specularBorder = SpecularBorder,
    innerBorder = InnerBorder,
    textPrimary = TextPrimaryDark,
    textSecondary = TextSecondaryDark,
    textMuted = TextMutedDark,
    accent = Rose,
    accentSoft = Rose400,
    indigo = Indigo400,
    hairline = Color.White.copy(alpha = 0.10f),
    chipFill = Color.White.copy(alpha = 0.10f),
    shadow = Color.Black.copy(alpha = 0.65f),
    meshIndigo = Indigo.copy(alpha = 0.16f),
    meshRose = Rose.copy(alpha = 0.12f),
    meshEmerald = Color(0xFF10B981).copy(alpha = 0.08f),
)

/**
 * Editorial Paper, with something to look at.
 *
 * The first version was white cards on a white page with a hairline you had to look for, and
 * it read as a document rather than as a paper: nothing stood in front of anything else. The
 * dark scheme never had that problem, because a lit surface on an unlit ground separates
 * itself.
 *
 * So the ground is taken down to a warm newsprint and the cards left white, which is the one
 * move that gives every card an edge without drawing one; the rule, the shadow and the
 * chips are each brought up to where they can be seen; and the mesh behind it all — three
 * soft washes that were all but invisible — is given enough strength to tint the corners of
 * the page, which is what stops a pale screen reading as blank paper.
 */
private val LightTokens = GlassTokens(
    isDark = false,
    canvas = PaperCanvas,
    // A warm ground a clear step below the cards: the separation the scheme was missing.
    deviceBg = Color(0xFFEDEAE1),
    glassSurface = Color(0xF2FFFFFF),
    glassElevated = Color(0xFFFFFFFF),
    glassPill = GlassPillLight,
    specularHighlight = SpecularHighlightLight,
    specularBorder = SpecularBorderLight,
    innerBorder = Color(0x1F0F172A),
    textPrimary = TextPrimaryLight,
    // Dark enough to be read on white at eleven points, which the old slate was not.
    textSecondary = Color(0xFF3F4A5C),
    textMuted = Color(0xFF5B6675),
    accent = RoseLight,
    accentSoft = Color(0xFFBE123C),
    indigo = IndigoLight,
    hairline = Slate900.copy(alpha = 0.14f),
    chipFill = Slate900.copy(alpha = 0.07f),
    shadow = Color(0xFF1E293B).copy(alpha = 0.26f),
    meshIndigo = Indigo.copy(alpha = 0.16f),
    meshRose = RoseLight.copy(alpha = 0.10f),
    meshEmerald = Color(0xFF10B981).copy(alpha = 0.09f),
)

// "Newspaper" — the Analysis & Opinion pages' newsprint, across the whole app.
private fun paperTokens(dark: Boolean): GlassTokens {
    val bg = if (dark) NewsprintNight else NewsprintDay
    val surface = if (dark) NewsprintNightSurface else NewsprintDaySurface
    val text = if (dark) NewsprintNightInk else NewsprintDayInk
    val dim = if (dark) NewsprintNightDim else NewsprintDayDim
    val accent = if (dark) NewsprintNightAccent else NewsprintDayAccent
    val rule = if (dark) NewsprintNightRule else NewsprintDayRule
    return GlassTokens(
        isDark = dark,
        canvas = bg, deviceBg = bg,
        glassSurface = surface, glassElevated = surface, glassPill = bg,
        specularHighlight = rule, specularBorder = rule, innerBorder = rule,
        textPrimary = text, textSecondary = dim, textMuted = dim.copy(alpha = 0.8f),
        accent = accent, accentSoft = accent, indigo = accent,
        hairline = rule, chipFill = rule.copy(alpha = 0.45f),
        shadow = Color.Transparent,
        meshIndigo = Color.Transparent, meshRose = Color.Transparent, meshEmerald = Color.Transparent,
        paper = true, rule = rule,
        onAccent = if (dark) NewsprintNightOnAccent else NewsprintDayOnAccent,
    )
}

private val PaperDarkTokens = paperTokens(true)
private val PaperLightTokens = paperTokens(false)

val LocalGlass = staticCompositionLocalOf { DarkTokens }

/**
 * Which theme this run of the app is in (Editrove or Newspaper). Set before the first frame;
 * the activity is recreated when it changes, so shapes and styles built anywhere follow it.
 */
object UiStyle {
    @Volatile var newspaper: Boolean = false
}

/**
 * The app's corner: rounded in Editrove, square in Newspaper (a newspaper has no rounded
 * corners). Circles (avatars, round buttons) stay circles in both.
 */
fun Corner(radius: androidx.compose.ui.unit.Dp): androidx.compose.ui.graphics.Shape =
    if (UiStyle.newspaper) androidx.compose.ui.graphics.RectangleShape else androidx.compose.foundation.shape.RoundedCornerShape(radius)

/** A pill (chips, buttons, bars): fully round in Editrove, square in Newspaper. */
val PillShape: androidx.compose.ui.graphics.Shape
    get() = if (UiStyle.newspaper) androidx.compose.ui.graphics.RectangleShape else androidx.compose.foundation.shape.CircleShape

fun Corner(percent: Int): androidx.compose.ui.graphics.Shape =
    if (UiStyle.newspaper) androidx.compose.ui.graphics.RectangleShape else androidx.compose.foundation.shape.RoundedCornerShape(percent)

fun Corner(
    topStart: androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp(0f),
    topEnd: androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp(0f),
    bottomEnd: androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp(0f),
    bottomStart: androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp(0f),
): androidx.compose.ui.graphics.Shape =
    if (UiStyle.newspaper) androidx.compose.ui.graphics.RectangleShape
    else androidx.compose.foundation.shape.RoundedCornerShape(topStart, topEnd, bottomEnd, bottomStart)

/** Shorthand: `Glass.accent`, `Glass.hairline`, … */
val Glass: GlassTokens
    @Composable get() = LocalGlass.current

private val DarkColors = darkColorScheme(
    primary = Rose,
    onPrimary = Color.White,
    primaryContainer = Rose.copy(alpha = 0.18f),
    onPrimaryContainer = Rose400,
    secondary = Indigo,
    onSecondary = Color.White,
    secondaryContainer = Color.White.copy(alpha = 0.10f),
    onSecondaryContainer = TextPrimaryDark,
    background = Obsidian,
    onBackground = TextPrimaryDark,
    surface = Obsidian,
    onSurface = TextPrimaryDark,
    surfaceVariant = GlassSurfaceDark,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainer = ObsidianSurface,
    outline = SpecularBorder,
    outlineVariant = InnerBorder,
)

private val LightColors = lightColorScheme(
    primary = RoseLight,
    onPrimary = Color.White,
    primaryContainer = RoseLight.copy(alpha = 0.12f),
    onPrimaryContainer = RoseLight,
    secondary = IndigoLight,
    onSecondary = Color.White,
    secondaryContainer = Slate900.copy(alpha = 0.06f),
    onSecondaryContainer = TextPrimaryLight,
    background = Paper,
    onBackground = TextPrimaryLight,
    surface = Paper,
    onSurface = TextPrimaryLight,
    surfaceVariant = GlassSurfaceLight,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainer = PaperSurface,
    outline = InnerBorderLight,
    outlineVariant = InnerBorderLight,
)

private fun paperColors(t: GlassTokens) = (if (t.isDark) darkColorScheme() else lightColorScheme()).copy(
    primary = t.accent, onPrimary = t.onAccent,
    primaryContainer = t.accent.copy(alpha = 0.16f), onPrimaryContainer = t.accent,
    secondary = t.accent, onSecondary = t.onAccent,
    secondaryContainer = t.rule, onSecondaryContainer = t.textPrimary,
    background = t.deviceBg, onBackground = t.textPrimary,
    surface = t.deviceBg, onSurface = t.textPrimary,
    surfaceVariant = t.glassSurface, onSurfaceVariant = t.textSecondary,
    surfaceContainer = t.glassSurface, surfaceContainerHigh = t.glassSurface, surfaceContainerHighest = t.glassSurface,
    surfaceContainerLow = t.deviceBg, surfaceContainerLowest = t.deviceBg,
    outline = t.rule, outlineVariant = t.rule,
)

private val PaperDarkColors = paperColors(PaperDarkTokens)
private val PaperLightColors = paperColors(PaperLightTokens)

@Composable
fun OpenWireTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    newspaper: Boolean = UiStyle.newspaper,
    content: @Composable () -> Unit,
) {
    val tokens = when {
        newspaper && darkTheme -> PaperDarkTokens
        newspaper -> PaperLightTokens
        darkTheme -> DarkTokens
        else -> LightTokens
    }
    val colors = when {
        newspaper && darkTheme -> PaperDarkColors
        newspaper -> PaperLightColors
        darkTheme -> DarkColors
        else -> LightColors
    }
    val typography = androidx.compose.runtime.remember(AppFonts.primary, AppFonts.secondary, AppFonts.bold, AppFonts.arabicHeadline, AppFonts.arabicBody) { openWireTypography() }
    CompositionLocalProvider(LocalGlass provides tokens) {
        MaterialTheme(colorScheme = colors, typography = typography, content = content)
    }
}
