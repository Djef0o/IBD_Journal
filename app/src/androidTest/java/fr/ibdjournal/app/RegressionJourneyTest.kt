package fr.ibdjournal.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import fr.ibdjournal.app.security.AutoLock
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * End-to-end regression: one journey through the real UI, on a device or emulator.
 *
 * Covers what unit tests cannot: onboarding, PIN creation, logging a stool, auto-lock on
 * background, unlock, data survival, and the main tabs rendering. It expects a FIRST launch
 * (fresh install or wiped data), which is what a CI emulator gives; locally, uninstall the
 * debug app before running.
 *
 * Run: ./gradlew :app:connectedDebugAndroidTest
 */
class RegressionJourneyTest {

    // The v2 rule recomposes on the main thread, as the app does. The first one recomposes on the
    // thread that changes the state: opening the journal in the background crashed the test at random.
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private fun s(id: Int, vararg args: Any): String = ctx.getString(id, *args)

    @Before
    fun grantNotifications() {
        // The Settings tab asks for POST_NOTIFICATIONS; the system dialog would cover the
        // app and hide its compose hierarchy from the test.
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("pm grant ${ctx.packageName} android.permission.POST_NOTIFICATIONS")
    }

    private val pin = listOf("1", "2", "3", "4")

    /** Digits, then the submit key. On the PIN step the footer also reads "Next" but stays
     *  disabled until the pad submitted, so the enabled match is the pad's. */
    private fun enterPin(submitLabel: String) {
        pin.forEach { rule.onNodeWithText(it).performClick() }
        rule.onNode(hasText(submitLabel) and isEnabled()).performClick()
    }

    /** Today's count, and one bar of the week with a stool. Loading the journal takes a moment. */
    private fun assertOneStoolToday() {
        val todayCount = hasText("1") and hasText(ctx.resources.getQuantityString(R.plurals.stools_today, 1))
        rule.waitUntil(5_000) { rule.onAllNodes(todayCount).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(todayCount).assertIsDisplayed()
        val oneStool = ctx.resources.getQuantityString(R.plurals.stools_count, 1, 1)
        rule.onNodeWithContentDescription(oneStool, substring = true).assertIsDisplayed()
    }

    @Test
    fun journey() {
        // Onboarding: welcome, PIN set + confirm, profile and treatments skipped, tab tour,
        // notifications (permission pre-granted is not needed: this step only ends the flow).
        val next = s(R.string.onboarding_next)
        // The app stays blank until its settings are read.
        rule.waitUntil(15_000) { rule.onAllNodesWithText(next).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText(next).performClick()
        enterPin(next)
        enterPin(s(R.string.pin_validate))
        // Key derivation takes a second or two ("Encrypting your journal…"): the footer
        // button only exists once the PIN-set step is on screen.
        rule.waitUntil(15_000) { rule.onAllNodesWithText(next).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText(next).performClick()
        val skip = s(R.string.onboarding_skip)
        rule.onNodeWithText(skip).performClick()
        rule.onNodeWithText(skip).performClick()
        repeat(4) { rule.onNodeWithText(next).performClick() }
        rule.onNodeWithText(s(R.string.start)).performClick()

        // Home, once the end of the onboarding is written to storage, then log a stool in two
        // taps: choosing the type saves it.
        rule.waitUntil(5_000) {
            rule.onAllNodesWithText(s(R.string.home_action_stool)).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText(s(R.string.home_action_stool)).performClick()
        rule.onNodeWithText(s(R.string.stool_type_4)).performClick()
        // The sheet closes and Home shows the logged stool.
        rule.onNodeWithText(s(R.string.quick_stool_title)).assertDoesNotExist()
        assertOneStoolToday()

        // Background locks the journal; resuming asks for the PIN and the stool survived.
        // AutoLock waits 60 s off-screen (a grace period for the photo picker and friends),
        // so the test waits it out before coming back.
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        Thread.sleep(AutoLock.DELAY_MS + 1_000)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        enterPin(s(R.string.pin_unlock))
        // Opening the vault takes a moment; the home tiles come back once it is open.
        rule.waitUntil(15_000) {
            rule.onAllNodesWithText(s(R.string.home_action_stool)).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText(s(R.string.home_action_stool)).assertIsDisplayed()
        assertOneStoolToday()

        // Another tab renders, then the settings, opened from Home.
        // The tab label and the screen title share these strings: once the tab is open,
        // the title adds a second node with the same text.
        rule.onNodeWithText(s(R.string.nav_analysis)).performClick()
        rule.waitUntil { rule.onAllNodesWithText(s(R.string.analysis_title)).fetchSemanticsNodes().size > 1 }
        rule.onNodeWithText(s(R.string.nav_home)).performClick()
        rule.waitUntil {
            rule.onAllNodesWithContentDescription(s(R.string.settings)).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithContentDescription(s(R.string.settings)).performClick()
        rule.waitUntil { rule.onAllNodesWithText(s(R.string.settings)).fetchSemanticsNodes().isNotEmpty() }
    }
}
