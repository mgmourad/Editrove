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

    /**
     * The reader's own edition, for the dateline — the city the front page is printed for, the
     * same one the masthead names. Read in `onCreate` from settings already in memory, so the
     * dateline never waits on a repository.
     */
    @Volatile
    var city: String = ""

    private fun store(context: Context) = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)

    /** The system's animation scale; zero means the reader wants no animation at all. */
    private fun animationsOn(context: Context): Boolean =
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
        }.getOrDefault(true)

    /**
     * When the animation in flight began, on the elapsed-real-time clock. A rotation or a fold
     * rebuilds the activity in the middle of it; the overlay picks the clock up from here
     * rather than starting over, which is the difference between weathering the change and
     * playing the whole opening again.
     */
    @Volatile
    var startedAt: Long = 0L
        private set

    /** Called from `onCreate` before `setContent`. */
    fun decide(context: Context, fromLauncher: Boolean, coldStart: Boolean, otherScreenShowing: Boolean) {
        val p = store(context)
        val today = LocalDate.now().toString()
        lastOpenedAt = p.getLong(LAST_OPENED, 0L)
        // The activity was rebuilt under an animation that is still running — a rotation, or
        // the phone being opened or shut. It carries on from where it was.
        if (!coldStart && kind != SplashChoice.Kind.NONE && startedAt > 0L) return
        kind = SplashChoice.choose(
            fromLauncher = fromLauncher,
            coldStart = coldStart,
            otherScreenShowing = otherScreenShowing,
            animationsOn = animationsOn(context),
            today = today,
            lastPressDate = p.getString(LAST_PRESS, null),
        )
        if (kind == SplashChoice.Kind.PRESS) p.edit().putString(LAST_PRESS, today).apply()
        startedAt = if (kind == SplashChoice.Kind.NONE) 0L else android.os.SystemClock.elapsedRealtime()
    }

    /** How far into the animation we are; zero on a fresh start. */
    fun elapsed(): Int =
        if (startedAt <= 0L) 0 else (android.os.SystemClock.elapsedRealtime() - startedAt).toInt().coerceAtLeast(0)

    /** The overlay is finished: it does not play again until the next cold start. */
    fun finished() { kind = SplashChoice.Kind.NONE; startedAt = 0L }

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
