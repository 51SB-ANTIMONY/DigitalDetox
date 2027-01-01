package com.digitaldetox.app.launcher

import android.widget.Button
import android.widget.ListView
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.core.view.descendants
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.digitaldetox.app.core.Corner
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetEditFlowTest : WidgetTestBase() {
    private val frame get() = rule.onNodeWithTag("widgetFrame")
    private val delete get() = rule.onNodeWithTag("widgetDelete")

    private fun addList(): Int {
        pickAt(0, 0)
        select("테스트 목록 · 4×3")
        val id = placed().id
        taps(id, 0)
        return id
    }

    private fun taps(id: Int, count: Int) {
        awaitSystem("버튼 횟수", {
            inspect(id) { it.descendants.filterIsInstance<Button>().firstOrNull()?.text?.toString() }
        }) { it == "Taps $count" }
    }

    private fun buttonY(id: Int) = requireNotNull(inspect(id) { view ->
        view.paddingTop + view.descendants.filterIsInstance<Button>().first().height / 2f
    })

    private fun editing() {
        awaitCompose { frame.isDisplayed() }
        delete.assertIsDisplayed()
        for (corner in Corner.entries) rule.onNodeWithTag("handle:$corner").assertIsDisplayed()
    }

    @Test
    fun u5_1_2_longPressOnButtonAndListDoesNotTapOrReplaceView() {
        val id = addList()
        val widget = rule.onNodeWithTag("widget:$id")
        val view = requireNotNull(inspect(id) { it })
        val y = buttonY(id)
        widget.performTouchInput { click(Offset(center.x, y)) }
        taps(id, 1)
        frame.assertDoesNotExist()
        widget.performTouchInput { longClick(Offset(center.x, y)) }
        editing()
        widget.performTouchInput { click(Offset(center.x, y)) }
        editing()
        assertSame(view, inspect(id) { it })
        back()
        awaitCompose { !frame.isDisplayed() }
        taps(id, 1)
        fun position() = inspect(id) { it.descendants.filterIsInstance<ListView>().first().firstVisiblePosition }
        widget.performTouchInput { swipe(Offset(center.x, height * 0.9f), center, 600) }
        awaitSystem("목록 스크롤", ::position) { it != null && it > 0 }
        automation.waitForIdle(500, 15_000)
        frame.assertDoesNotExist()
        val scrolled = position()
        widget.performTouchInput { longClick(center) }
        editing()
        widget.performTouchInput { swipe(center, Offset(center.x, height * 0.95f)) }
        assertEquals(scrolled, position())
        assertSame(view, inspect(id) { it })
        taps(id, 1)
    }

    @Test
    fun u5_3_4_outsideBackAndHomeEndEditingAndUnlockPaging() {
        val id = addList()
        val widget = rule.onNodeWithTag("widget:$id")
        pickAt(0, 5)
        select("테스트 가로세로 · 2×2")
        val second = placed(2)
        widget.performTouchInput { longClick() }
        editing()
        // 격자 가운데 높이의 왼쪽 끝은 크기 손잡이라서 빈칸에서 민다.
        grid.performTouchInput { swipe(Offset(width * 0.9f, height * 0.6f), Offset(width * 0.1f, height * 0.6f)) }
        grid.performTouchInput { swipe(Offset(width * 0.1f, height * 0.6f), Offset(width * 0.9f, height * 0.6f)) }
        editing()
        rule.onNodeWithTag("widget:${second.id}").performTouchInput { click() }
        frame.assertDoesNotExist()
        grid.assertIsDisplayed()
        widget.performTouchInput { longClick() }
        editing()
        grid.performTouchInput { click(Offset(width * 0.9f, height * 0.9f)) }
        frame.assertDoesNotExist()
        widget.performTouchInput { longClick() }
        editing()
        back()
        awaitCompose { !frame.isDisplayed() && grid.isDisplayed() }
        widget.performTouchInput { swipeLeft() }
        folder(0)
        openWidgets()
        frame.assertDoesNotExist()
        widget.performTouchInput { longClick() }
        editing()
        home()
        openWidgets()
        frame.assertDoesNotExist()
        widget.assertIsDisplayed()
        taps(id, 0)
    }

    @Test
    fun u5_5_failedDeleteKeepsWidgetAndIdUntilSuccessfulRetry() {
        val before = ids()
        val id = addList()
        val saved = layout()
        val widget = rule.onNodeWithTag("widget:$id")
        widget.performTouchInput { longClick() }
        editing()
        val scratch = File(app.filesDir, "widget_layout.json.tmp")
        assertTrue(scratch.mkdir())
        try {
            delete.performTouchInput { click() }
            awaitCompose { rule.onNodeWithText("저장하지 못했습니다. 다시 시도해 주세요.").isDisplayed() }
            assertEquals(saved, layout())
            assertEquals(before + id, ids())
            editing()
            widget.assertIsDisplayed()
        } finally {
            if (scratch.isDirectory) assertTrue(scratch.delete())
        }
        delete.performTouchInput { click() }
        awaitSystem("위젯 ID 삭제", ::ids) { it == before }
        awaitCompose { rule.onNodeWithText("길게 눌러 위젯 추가").isDisplayed() }
        assertTrue(layout().widgets.isEmpty())
        frame.assertDoesNotExist()
        widget.assertDoesNotExist()
    }
}
