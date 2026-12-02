// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.ui.theme

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.annotation.DrawableRes
import news.openwire.R

/**
 * The launcher icon (Settings › Appearance › App icon). Each choice is an `<activity-alias>`
 * in the manifest; exactly one is enabled. [AUTO] follows the phone: Black in dark mode, Cream
 * in light mode, checked whenever Editrove opens or the phone's mode changes.
 */
enum class AppIcon(val id: String, private val alias: String?, @DrawableRes val picture: Int) {
    /**
     * Swing (the default): magenta at one end, indigo at the other, purple between, for both
     * sides of the aisle and the purple middle where they meet, as in swing states.
     */
    SWING("", "news.openwire.MainActivity", R.drawable.app_icon_gradient),
    BLACK("black", "news.openwire.IconBlack", R.drawable.app_icon_black),
    CREAM("cream", "news.openwire.IconCream", R.drawable.app_icon_cream),
    AUTO("auto", null, R.drawable.app_icon_black),
    ;

    /** The icon actually shown for this choice, given the phone's mode. */
    fun resolve(phoneDark: Boolean): AppIcon = if (this == AUTO) (if (phoneDark) BLACK else CREAM) else this

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: SWING

        private val shown = listOf(SWING, BLACK, CREAM)

        fun phoneDark(context: Context): Boolean =
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

        /** Enables the alias for [choice] (and disables the rest) if it isn't already the one shown. */
        fun apply(context: Context, choice: AppIcon) {
            val target = choice.resolve(phoneDark(context))
            val pm = context.packageManager
            fun state(i: AppIcon) = pm.getComponentEnabledSetting(ComponentName(context.packageName, i.alias!!))
            fun enabled(i: AppIcon) = when (state(i)) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> false
                else -> i == SWING // the manifest's default
            }
            if (enabled(target) && shown.filter { it != target }.none(::enabled)) return
            // Turn the new one on first, so there's never a moment with no icon at all.
            runCatching {
                pm.setComponentEnabledSetting(ComponentName(context.packageName, target.alias!!), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
                shown.filter { it != target }.forEach {
                    pm.setComponentEnabledSetting(ComponentName(context.packageName, it.alias!!), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
                }
            }
        }
    }
}
