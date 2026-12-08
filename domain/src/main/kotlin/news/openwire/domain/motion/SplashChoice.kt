// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.domain.motion

/**
 * Which opening animation plays, if any.
 *
 * The full press is for the first cold start of a local day — the paper being printed. Any
 * other cold start gets the quick fold. Nothing plays when the app is merely resumed, when it
 * was opened at something in particular (a notification, a widget, a link), when another first
 * screen is due (setup, the feature tour), or when the reader has animations switched off.
 *
 * Kept here, away from Android, because it is the one part of the splash worth testing on its
 * own: everything else is drawing.
 */
object SplashChoice {

    enum class Kind { NONE, PRESS, FOLD }

    fun choose(
        /** Started from the launcher, rather than a notification, a widget, a share or a link. */
        fromLauncher: Boolean,
        /** A cold start: no saved state, so not a rotation, a fold or a return from recents. */
        coldStart: Boolean,
        /** Setup or the feature tour is about to take the screen. */
        otherScreenShowing: Boolean,
        /** The system's animation scale is not zero. */
        animationsOn: Boolean,
        /** Today, as a local date. */
        today: String,
        /** The day the press last played, or null if it never has. */
        lastPressDate: String?,
    ): Kind = when {
        !coldStart -> Kind.NONE
        !fromLauncher -> Kind.NONE
        otherScreenShowing -> Kind.NONE
        !animationsOn -> Kind.NONE
        lastPressDate != today -> Kind.PRESS
        else -> Kind.FOLD
    }

    /**
     * How many of [now]'s headlines were not there when the app was last closed, or null when
     * there is nothing to compare against and so nothing honest to say. Never an estimate: the
     * splash shows the dateline instead of a number it had to guess.
     */
    fun newSince(before: Collection<String>, now: List<String>): Int? {
        if (before.isEmpty() || now.isEmpty()) return null
        return NewSince.newIds(before, now).size
    }
}
