// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.domain.motion

import news.openwire.domain.motion.SplashChoice.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SplashChoiceTest {

    private fun choose(
        fromLauncher: Boolean = true,
        coldStart: Boolean = true,
        otherScreen: Boolean = false,
        animations: Boolean = true,
        today: String = "2026-12-06",
        lastPress: String? = null,
    ) = SplashChoice.choose(fromLauncher, coldStart, otherScreen, animations, today, lastPress)

    @Test fun `the press plays on the first cold start of the day`() {
        assertEquals(Kind.PRESS, choose(lastPress = "2026-12-05"))
        assertEquals(Kind.PRESS, choose(lastPress = null))
    }

    @Test fun `later the same day the fold plays`() {
        assertEquals(Kind.FOLD, choose(lastPress = "2026-12-06"))
    }

    @Test fun `a warm start plays nothing`() {
        assertEquals(Kind.NONE, choose(coldStart = false))
        assertEquals(Kind.NONE, choose(coldStart = false, lastPress = "2026-12-06"))
    }

    @Test fun `opened at something in particular plays nothing`() {
        assertEquals(Kind.NONE, choose(fromLauncher = false))
    }

    @Test fun `setup or the tour plays nothing`() {
        assertEquals(Kind.NONE, choose(otherScreen = true))
    }

    @Test fun `animations off plays nothing`() {
        assertEquals(Kind.NONE, choose(animations = false))
        assertEquals(Kind.NONE, choose(animations = false, lastPress = "2026-12-06"))
    }

    @Test fun `new since counts only what arrived`() {
        val before = listOf("a", "b", "c")
        assertEquals(1, SplashChoice.newSince(before, listOf("d", "a", "b")))
        assertEquals(0, SplashChoice.newSince(before, listOf("a", "b")))
    }

    @Test fun `new since is unknown rather than guessed`() {
        assertNull(SplashChoice.newSince(emptyList(), listOf("a", "b")))
        assertNull(SplashChoice.newSince(listOf("a"), emptyList()))
        // Every story different: a new topic or edition, not news that arrived.
        assertEquals(0, SplashChoice.newSince(listOf("a", "b"), listOf("x", "y")))
    }
}
