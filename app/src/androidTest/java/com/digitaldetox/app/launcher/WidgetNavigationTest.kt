package com.digitaldetox.app.launcher

import android.view.WindowInsets
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.digitaldetox.app.core.WidgetLayout
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetNavigationTest : EmptyWidgetTestBase() {
    private val grid get() = rule.onNodeWithTag("widgetGrid")
    private val hint get() = rule.onNodeWithText("길게 눌러 위젯 추가")
    private var original: WidgetLayout? = null

    @Before
    fun emptyWidgets() = runBlocking {
        app.widgetStore.update {
            original = it.requireEmptyGrid()
            it
        }
    }

    @After
    fun restoreWidgets() {
        original?.let { saved -> runBlocking { app.widgetStore.update { if (it.widgets.isEmpty()) saved else it } } }
    }

    private fun widgets() {
        awaitCompose { grid.isDisplayed() && hint.isDisplayed() }
    }

    private fun swipeFrom(start: Offset) {
        rule.onRoot().performTouchInput {
            swipe(start, Offset(start.x + width * 0.8f, start.y))
        }
    }

    @Test
    fun u2_1_swipesBothWaysFromHomeContentAndGaps() {
        folder(0)
        val clock = rule.onNodeWithTag("clock").fetchSemanticsNode().boundsInRoot
        val folderBounds = box.fetchSemanticsNode().boundsInRoot
        val gap = Offset(clock.center.x, (clock.bottom + folderBounds.top) / 2)
        val shortcut = rule.onNodeWithTag("shortcut0").fetchSemanticsNode().boundsInRoot
        for (start in listOf(folderBounds.center, gap, clock.center, shortcut.center)) {
            swipeFrom(start)
            widgets()
            grid.performTouchInput { swipeLeft() }
            folder(0)
        }
    }

    @Test
    fun u2_2_fastFullWidthSwipeFromAppsStopsAtHome() {
        allApps()
        rule.onRoot().performTouchInput {
            swipe(Offset(1f, center.y), Offset(width - 1f, center.y), durationMillis = 100)
        }
        folder(0)
        // 페이저가 이웃 페이지를 미리 만들 수 있으므로 보이는지로 확인한다.
        rule.waitForIdle()
        grid.assertIsNotDisplayed()
        folder(0)
    }

    @Test
    fun u2_3_backKeepsFolderAndHomeResetsIt() {
        box.performTouchInput { swipeUp() }
        folder(1)
        box.performTouchInput { swipeRight() }
        widgets()
        back()
        folder(1)
        back()
        folder(1)
        box.performTouchInput { swipeRight() }
        widgets()
        home()
        folder(0)
    }

    @Test
    fun u2_4_emptyGridFitsInsetsAndCentersHint() {
        box.performTouchInput { swipeRight() }
        widgets()
        val bounds = grid.fetchSemanticsNode().boundsInRoot
        val center = hint.fetchSemanticsNode().boundsInRoot.center
        val activity = requireNotNull(launcher())
        rule.runOnUiThread {
            val view = activity.window.decorView
            val types = WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            val insets = view.rootWindowInsets.getInsets(types)
            val margin = 8f * view.resources.displayMetrics.density
            assertEquals(insets.left + margin, bounds.left, 1f)
            assertEquals(insets.top.toFloat(), bounds.top, 1f)
            assertEquals(view.width - insets.right - margin, bounds.right, 1f)
            assertEquals((view.height - insets.bottom).toFloat(), bounds.bottom, 1f)
        }
        assertEquals(bounds.center.x, center.x, 1f)
        assertEquals(bounds.center.y, center.y, 1f)
        grid.performTouchInput { longClick() }
        home()
    }

    @Test
    fun u2_5_searchKeyboardClosesOnHomeAndStaysClosedOnWidgets() {
        allApps()
        field.performClick()
        field.performTextInput("query")
        awaitSystem("키보드 표시", {
            val activity = launcher()
            rule.runOnUiThread {
                activity?.window?.decorView?.rootWindowInsets?.isVisible(WindowInsets.Type.ime())
            }
        }) { it == true }
        rule.onRoot().performTouchInput { swipeRight() }
        folder(0)
        awaitKeyboardHidden()
        box.performTouchInput { swipeRight() }
        widgets()
        awaitKeyboardHidden()
    }
}
