// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.splash

import android.content.Context
import android.provider.Settings
import androidx.compose.ui.geometry.Rect
import news.openwire.domain.motion.SplashChoice
import java.time.LocalDate

/**
 * What the opening animation needs to know before the first frame, and what it remembers
 * afterwards.
 *
 * All of it is decided in `onCreate`, before any Compose runs, so the overlay never has to
 * wait and never changes its mind halfway through.
 */
object SplashState {

    private const val STORE = "splash"
    private const val LAST_PRESS = "lastPressDate"
    private const val LAST_OPENED = "lastOpenedAt"
    private const val LAST_KEYS = "lastKeys"

    /** Decided once per launch; the overlay reads it and nothing else writes it. */
    @Volatile
    var kind: SplashChoice.Kind = SplashChoice.Kind.NONE
        private set

    /** Where the system splash left its icon, in window pixels. The animation starts there. */
    @Volatile
    var iconRect: Rect? = null

    /** When the app was last closed, for "N new since …". */
    @Volatile
    var lastOpenedAt: Long = 0L
        private set

    /** How many headlines arrived since then, or null when there is nothing honest to say. */
    @Volatile
    var newCount: Int? = null

    private fun store(context: Context) = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)

    /** The system's animation scale; zero means the reader wants no animation at all. */
    private fun animationsOn(context: Context): Boolean =
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
        }.getOrDefault(true)

    /** Called from `onCreate` before `setContent`. */
    fun decide(context: Context, fromLauncher: Boolean, coldStart: Boolean, otherScreenShowing: Boolean) {
        val p = store(context)
        val today = LocalDate.now().toString()
        lastOpenedAt = p.getLong(LAST_OPENED, 0L)
        kind = SplashChoice.choose(
            fromLauncher = fromLauncher,
            coldStart = coldStart,
            otherScreenShowing = otherScreenShowing,
            animationsOn = animationsOn(context),
            today = today,
            lastPressDate = p.getString(LAST_PRESS, null),
        )
        if (kind == SplashChoice.Kind.PRESS) p.edit().putString(LAST_PRESS, today).apply()
    }

    /** The overlay is finished: it does not play again until the next cold start. */
    fun finished() { kind = SplashChoice.Kind.NONE }

    /**
     * Counts what arrived since the last visit and remembers today's headlines for the next
     * one. Off the main thread; if it is not done by the time the line would appear, the
     * splash shows the dateline instead of a number.
     */
    fun measureNew(context: Context, headlineKeys: List<String>) {
        val p = store(context)
        val before = p.getStringSet(LAST_KEYS, emptySet()).orEmpty()
        newCount = SplashChoice.newSince(before, headlineKeys)
        p.edit()
            .putStringSet(LAST_KEYS, headlineKeys.take(60).toSet())
            .putLong(LAST_OPENED, System.currentTimeMillis())
            .apply()
    }
}
