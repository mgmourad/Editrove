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

    private companion object {
        const val KEY = "theme_mode"
        const val KEY_STYLE = "theme_style"
        const val KEY_PRIMARY = "font_primary"
        const val KEY_SECONDARY = "font_secondary"
    }
}
