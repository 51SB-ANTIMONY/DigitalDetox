package com.digitaldetox.app.launcher

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.runner.lifecycle.Stage
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeNavigationTest : LauncherTestBase() {
    private fun assertEmptySearch() {
        allApps()
        assertEquals("", field.fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
    }

    @Test
    fun u4_4_swipesHorizontallyInsideAndOutsideBox() {
        allApps()
        rule.onRoot().performTouchInput { swipeRight() }
        folder(0)
        val y = rule.onNodeWithTag("clock").fetchSemanticsNode().boundsInRoot.center.y
        assertTrue(y < box.fetchSemanticsNode().boundsInRoot.top)
        rule.onRoot().performTouchInput {
            swipe(Offset(width * 0.9f, y), Offset(width * 0.1f, y))
        }
        awaitCompose { field.isDisplayed() }
        rule.onRoot().performTouchInput { swipeRight() }
        folder(0)
    }

    @Test
    fun u4_5_homeResetsFolderSearchAndStoppedLauncher() {
        box.performTouchInput { swipeUp() }
        folder(1)
        home()
        box.performTouchInput { swipeUp() }
        folder(1)
        allApps()
        field.performTextInput("query")
        assertEquals("query", field.fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        home()
        assertEmptySearch()
        rule.onRoot().performTouchInput { swipeRight() }
        folder(0)
        box.performTouchInput { swipeUp() }
        folder(1)
        allApps()
        field.performTextInput(settings.label)
        rule.onNode(hasClickAction() and hasText(settings.label) and !hasSetTextAction()).performClick()
        foreground(settings.target.app.packageName)
        awaitSystem("홈 액티비티 중지", { launcher(Stage.STOPPED) }) { it != null }
        home()
        assertEmptySearch()
    }

    @Test
    fun u4_6_backReturnsToSameFolderThenKeepsSameActivity() {
        box.performTouchInput { swipeUp() }
        folder(1)
        val activity = requireNotNull(launcher())
        allApps()
        back()
        folder(1)
        back()
        automation.waitForIdle(500, 15_000)
        foreground(app.packageName)
        assertSame(activity, launcher())
        folder(1)
    }

    @Test
    fun u4_7_clockFollowsSystemFormatAndMinuteBoundary() {
        previousFormat = shell("settings get system time_12_24")
        val clock = rule.onAllNodesWithTag("clock")
        fun displayed(): String? {
            val node = clock.fetchSemanticsNodes(atLeastOneRootRequired = false).singleOrNull() ?: return null
            return node.config[SemanticsProperties.Text].single().text
        }
        for (format in listOf("12", "24")) {
            shell("settings put system time_12_24 $format")
            awaitSystem("시간 형식 $format", { shell("settings get system time_12_24") }) { it == format }
            val pattern = DateTimeFormatter.ofPattern(if (format == "24") "H:mm" else "h:mm")
            awaitCompose { displayed() == LocalTime.now().format(pattern) }
        }
        val boundary = (System.currentTimeMillis() / 60_000 + 1) * 60_000
        val pattern = DateTimeFormatter.ofPattern("H:mm")
        rule.waitUntil(65_000) { System.currentTimeMillis() >= boundary }
        val expected = LocalTime.now().format(pattern)
        awaitCompose(2_000) { displayed() == expected }
        assertTrue(System.currentTimeMillis() - boundary <= 2_000)
    }

    @Test
    fun u4_8_onlyInstalledSettingsIsShownAndLaunches() {
        val text = SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)
        rule.onAllNodes(inBox and text, useUnmergedTree = true).assertCountEquals(1)
        rule.onAllNodes(inBox and hasClickAction()).assertCountEquals(1)
        rule.onNode(inBox and hasText(settings.label)).performClick()
        foreground(settings.target.app.packageName)
        home()
    }

    private val clockNode get() = rule.onNodeWithTag("clock")

    private fun clockText() = clockNode.fetchSemanticsNode().config[SemanticsProperties.Text].single().text

    @Test
    fun v2_1_toggleInBothTimeFormats() {
        previousFormat = shell("settings get system time_12_24")
        for (format in listOf("12", "24")) {
            shell("settings put system time_12_24 $format")
            awaitSystem("시간 형식 $format", { shell("settings get system time_12_24") }) { it == format }
            val pattern = if (format == "24") "H:mm" else "h:mm"
            val minutes = DateTimeFormatter.ofPattern(pattern)
            val seconds = DateTimeFormatter.ofPattern("$pattern:ss")
            awaitCompose { clockText() == LocalTime.now().format(minutes) }
            clockNode.performClick()
            awaitCompose(1_000) { clockText() == LocalTime.now().format(seconds) }
            clockNode.performClick()
            awaitCompose(1_000) { clockText() == LocalTime.now().format(minutes) }
        }
    }

    @Test
    fun v2_2_secondsTrackFiveRealSeconds() {
        previousFormat = shell("settings get system time_12_24")
        shell("settings put system time_12_24 24")
        val minutes = DateTimeFormatter.ofPattern("H:mm")
        awaitCompose { clockText() == LocalTime.now().format(minutes) }
        clockNode.performClick()
        val format = DateTimeFormatter.ofPattern("H:mm:ss")
        awaitCompose { clockText() == LocalTime.now().format(format) }
        val start = System.currentTimeMillis()
        repeat(10) { step ->
            rule.waitUntil(2_000) { System.currentTimeMillis() >= start + (step + 1) * 500L }
            val displayed = clockText()
            val now = LocalTime.now()
            assertTrue(displayed == now.format(format) || displayed == now.minusSeconds(1).format(format))
        }
        clockNode.performClick()
    }

    @Test
    fun v2_3_secondsSurviveEditorAllAppsAndHome() {
        clockNode.performClick()
        fun checkSeconds() = awaitCompose { clockText().count { it == ':' } == 2 }
        checkSeconds()
        box.performTouchInput { longClick() }
        awaitCompose { rule.onNodeWithText("폴더 목록").isDisplayed() }
        back()
        folder(0)
        checkSeconds()
        allApps()
        back()
        folder(0)
        checkSeconds()
        allApps()
        home()
        checkSeconds()
        clockNode.performClick()
    }
}
