// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Dark or light (in whichever theme), or following the system. Defaults to the system. */
enum class ThemeMode { SYSTEM, DARK, LIGHT }

/**
 * The app's look. Editrove: Black Glass (dark) / Editorial Paper (light). Newspaper: the
 * Analysis & Opinion pages' ruled, square newsprint look across the whole app.
 */
enum class ThemeStyle { EDITROVE, NEWSPAPER }

interface Appearance {
    val mode: StateFlow<ThemeMode>
    fun set(mode: ThemeMode)
    val style: StateFlow<ThemeStyle>
    fun setStyle(style: ThemeStyle)
    /** Font ids (see the app's font lists); "" = Editrove's own. */
    val primaryFont: StateFlow<String>
    val secondaryFont: StateFlow<String>
    fun setFonts(primary: String, secondary: String)
    /** Arabic (right-to-left) font ids for headlines and article text; "" = the phone's own Arabic font. */
    val arabicHeadlineFont: StateFlow<String>
    val arabicBodyFont: StateFlow<String>
    fun setArabicFonts(headline: String, body: String)
    /** Bolder text: 0 = off, 1–3 = how much heavier every font is set (both fonts alike). */
    val boldLevel: StateFlow<Int>
    fun setBoldLevel(level: Int)
    /** Launcher icon choice ("" = the default rose; "black", "cream", "auto" = follow the phone). */
    val appIcon: StateFlow<String>
    fun setAppIcon(id: String)
}

class InMemoryAppearance(initial: ThemeMode = ThemeMode.SYSTEM) : Appearance {
    private val _mode = MutableStateFlow(initial)
    override val mode: StateFlow<ThemeMode> = _mode.asStateFlow()
    override fun set(mode: ThemeMode) { _mode.value = mode }
    private val _style = MutableStateFlow(ThemeStyle.EDITROVE)
    override val style: StateFlow<ThemeStyle> = _style.asStateFlow()
    override fun setStyle(style: ThemeStyle) { _style.value = style }
    private val _primary = MutableStateFlow("")
    private val _secondary = MutableStateFlow("")
    override val primaryFont: StateFlow<String> = _primary.asStateFlow()
    override val secondaryFont: StateFlow<String> = _secondary.asStateFlow()
    override fun setFonts(primary: String, secondary: String) { _primary.value = primary; _secondary.value = secondary }
    private val _arHead = MutableStateFlow("")
    private val _arBody = MutableStateFlow("")
    override val arabicHeadlineFont: StateFlow<String> = _arHead.asStateFlow()
    override val arabicBodyFont: StateFlow<String> = _arBody.asStateFlow()
    override fun setArabicFonts(headline: String, body: String) { _arHead.value = headline; _arBody.value = body }
    private val _bold = MutableStateFlow(0)
    override val boldLevel: StateFlow<Int> = _bold.asStateFlow()
    override fun setBoldLevel(level: Int) { _bold.value = level.coerceIn(0, 3) }
    private val _icon = MutableStateFlow("")
    override val appIcon: StateFlow<String> = _icon.asStateFlow()
    override fun setAppIcon(id: String) { _icon.value = id }
}

/** Kept in plain preferences (read before the first frame, so the app never flashes the wrong look). */
class AppearanceStore(context: Context) : Appearance {
    private val prefs = context.getSharedPreferences("openwire_appearance", Context.MODE_PRIVATE)

    private val _mode = MutableStateFlow(
        runCatching { ThemeMode.valueOf(prefs.getString(KEY, null) ?: "") }.getOrDefault(ThemeMode.SYSTEM),
    )
    override val mode: StateFlow<ThemeMode> = _mode.asStateFlow()

    override fun set(mode: ThemeMode) {
        _mode.value = mode
        prefs.edit().putString(KEY, mode.name).apply()
    }

    private val _style = MutableStateFlow(
        runCatching { ThemeStyle.valueOf(prefs.getString(KEY_STYLE, null) ?: "") }.getOrDefault(ThemeStyle.EDITROVE),
    )
    override val style: StateFlow<ThemeStyle> = _style.asStateFlow()

    override fun setStyle(style: ThemeStyle) {
        _style.value = style
        prefs.edit().putString(KEY_STYLE, style.name).apply()
    }

    private val _primary = MutableStateFlow(prefs.getString(KEY_PRIMARY, null).orEmpty())
    private val _secondary = MutableStateFlow(prefs.getString(KEY_SECONDARY, null).orEmpty())
    override val primaryFont: StateFlow<String> = _primary.asStateFlow()
    override val secondaryFont: StateFlow<String> = _secondary.asStateFlow()

    override fun setFonts(primary: String, secondary: String) {
        _primary.value = primary; _secondary.value = secondary
        prefs.edit().putString(KEY_PRIMARY, primary).putString(KEY_SECONDARY, secondary).apply()
    }

    private val _arHead = MutableStateFlow(prefs.getString(KEY_AR_HEAD, null).orEmpty())
    private val _arBody = MutableStateFlow(prefs.getString(KEY_AR_BODY, null).orEmpty())
    override val arabicHeadlineFont: StateFlow<String> = _arHead.asStateFlow()
    override val arabicBodyFont: StateFlow<String> = _arBody.asStateFlow()

    override fun setArabicFonts(headline: String, body: String) {
        _arHead.value = headline; _arBody.value = body
        prefs.edit().putString(KEY_AR_HEAD, headline).putString(KEY_AR_BODY, body).apply()
    }

    private val _bold = MutableStateFlow(prefs.getInt(KEY_BOLD, 0).coerceIn(0, 3))
    override val boldLevel: StateFlow<Int> = _bold.asStateFlow()

    override fun setBoldLevel(level: Int) {
        _bold.value = level.coerceIn(0, 3)
        prefs.edit().putInt(KEY_BOLD, _bold.value).apply()
    }

    private val _icon = MutableStateFlow(prefs.getString(KEY_ICON, null).orEmpty())
    override val appIcon: StateFlow<String> = _icon.asStateFlow()

    override fun setAppIcon(id: String) {
        _icon.value = id
        prefs.edit().putString(KEY_ICON, id).apply()
    }

    private companion object {
        const val KEY_ICON = "app_icon"
        const val KEY_BOLD = "font_bold"
        const val KEY = "theme_mode"
        const val KEY_STYLE = "theme_style"
        const val KEY_PRIMARY = "font_primary"
        const val KEY_SECONDARY = "font_secondary"
        const val KEY_AR_HEAD = "font_arabic_headline"
        const val KEY_AR_BODY = "font_arabic_body"
    }
}
