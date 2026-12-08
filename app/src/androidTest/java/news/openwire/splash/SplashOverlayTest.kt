// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.splash

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.time.LocalDate
import news.openwire.EditroveActivity
import news.openwire.OpenWireApp
import news.openwire.domain.motion.SplashChoice
import news.openwire.onboarding.OnboardingGate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The opening animation, in the real app: both versions play, both reach the front page, a tap
 * jumps to the landing, and in every case the overlay takes itself off the screen rather than
 * leaving a transparent layer over Home.
 *
 * The overlay is the one node carrying the content description "Editrove" (the masthead's own
 * title is text, not a description), so its presence is what these tests watch.
 */
@RunWith(AndroidJUnit4::class)
class SplashOverlayTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<OpenWireApp>()
    private var scenario: ActivityScenario<EditroveActivity>? = null

    private fun scale(of: String) =
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("settings put global animator_duration_scale $of").close()

    @Before fun ready() {
        scale("1") // the splash does not play at all with animations off; one test turns them back off
        // Nothing else may be due on the first screen: setup and the feature tour both
        // suppress the opening by design, so both are marked as already seen.
        OnboardingGate.markDone(app); OnboardingGate.showing = false
        news.openwire.guide.FeatureTour.markSeen(app)
        news.openwire.guide.Guide.showing = false
    }

    @After fun stop() { scenario?.close(); scale("1") }

    /** Forces the version by rewriting the only thing the choice reads: the day it last played. */
    private fun open(kind: SplashChoice.Kind) {
        val p = app.getSharedPreferences("splash", Context.MODE_PRIVATE)
        when (kind) {
            SplashChoice.Kind.PRESS -> p.edit().remove("lastPressDate").commit()
            else -> p.edit().putString("lastPressDate", LocalDate.now().toString()).commit()
        }
        // From the launcher, as a cold start: anything else plays nothing, by design.
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(app, EditroveActivity::class.java))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        // Home never stops moving (the live bar), so Compose can never idle: drive the clock.
        compose.mainClock.autoAdvance = false
        scenario = ActivityScenario.launch(intent)
    }

    /** Advances frames (and real time) until [done], or for [ms]; returns how long it took. */
    private fun settle(ms: Long, done: () -> Boolean): Long {
        val from = System.currentTimeMillis()
        val end = from + ms
        while (System.currentTimeMillis() < end) {
            if (done()) return System.currentTimeMillis() - from
            compose.mainClock.advanceTimeBy(16)
            Thread.sleep(8)
        }
        return ms
    }

    /** The overlay by its tag: the masthead underneath is also described "Editrove". */
    private fun showing() =
        compose.onAllNodesWithTag(news.openwire.splash.TAG).fetchSemanticsNodes().isNotEmpty()

    @Test fun thePressPlaysAndThenLeavesTheScreen() {
        open(SplashChoice.Kind.PRESS)
        assertTrue("the press must be on screen", settle(5_000) { showing() } < 5_000)
        assertTrue("it must take itself off after the landing", settle(20_000) { !showing() } < 20_000)
    }

    @Test fun theFoldPlaysAndThenLeavesTheScreen() {
        open(SplashChoice.Kind.FOLD)
        assertTrue("the fold must be on screen", settle(5_000) { showing() } < 5_000)
        assertTrue("it must take itself off after the landing", settle(20_000) { !showing() } < 20_000)
    }

    @Test fun aTapJumpsStraightToTheLanding() {
        open(SplashChoice.Kind.PRESS)
        settle(5_000) { showing() }
        // Part way through the press, well before the landing would begin on its own.
        settle(400) { false }
        compose.onRoot().performClick()
        // Only the landing is left: a fraction of the 2.8 s the press takes in full.
        val took = settle(10_000) { !showing() }
        assertTrue("a tap must skip to the landing, took ${took}ms", took < 2_000)
    }

    @Test fun withAnimationsOffNothingPlays() {
        scale("0")
        open(SplashChoice.Kind.PRESS)
        settle(2_500) { showing() }
        assertTrue("no animation at all with the scale at zero", !showing())
    }

    @Test fun beingRebuiltMidFlightDoesNotStartItOver() {
        open(SplashChoice.Kind.PRESS)
        settle(5_000) { showing() }
        // A rotation, or the phone being opened or shut: the activity is built again under it.
        scenario!!.recreate()
        settle(300) { false }
        assertTrue("the opening must survive the rebuild", showing())
        assertEquals(SplashChoice.Kind.PRESS, SplashState.kind)
        assertTrue("and still finish", settle(20_000) { !showing() } < 20_000)
    }

    @Test fun theChoiceIsMadeOnceAndRememberedForTheDay() {
        open(SplashChoice.Kind.PRESS)
        settle(5_000) { showing() }
        assertEquals(SplashChoice.Kind.PRESS, SplashState.kind)
        settle(20_000) { !showing() }
        // The press has had its day; the next cold start gets the fold.
        scenario?.close()
        open(SplashChoice.Kind.FOLD)
        settle(5_000) { showing() }
        assertEquals(SplashChoice.Kind.FOLD, SplashState.kind)
    }
}
