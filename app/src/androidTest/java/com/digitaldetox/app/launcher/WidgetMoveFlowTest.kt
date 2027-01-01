package com.digitaldetox.app.launcher

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.digitaldetox.app.core.CellRect
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetMoveFlowTest : WidgetTestBase() {
    private val preview get() = rule.onNodeWithTag("widgetPreview")
    private val frame get() = rule.onNodeWithTag("widgetFrame")
    private fun widget(id: Int) = rule.onNodeWithTag("widget:$id")

    private fun add(): Int {
        pickAt(0, 0)
        select("테스트 가로세로 · 2×2")
        val id = placed().id
        awaitSystem("위젯 표시", { inspect(id) { it.isShown } }) { it == true }
        return id
    }

    private fun move(id: Int, x: Float, y: Float, hold: Boolean = true) {
        val area = grid.fetchSemanticsNode().boundsInRoot
        widget(id).performTouchInput {
            down(center)
            if (hold) {
                advanceEventTime(1500)
                move()
            }
            moveBy(Offset(area.width * x / 5, area.height * y / 6))
        }
        awaitCompose { preview.isDisplayed() }
    }

    private fun release() {
        rule.onRoot().performTouchInput { up() }
    }

    private fun saved(rect: CellRect) {
        awaitSystem("옮긴 자리 저장", ::layout) { it.widgets.singleOrNull()?.rect == rect }
        awaitCompose { rule.onNodeWithTag("widgetDelete").isDisplayed() }
    }

    @Test
    fun u6_1_2_5_sidewaysLongPressDragThenOverlayDragKeepsViewAndPage() {
        val id = add()
        val original = requireNotNull(inspect(id) { it })
        val area = grid.fetchSemanticsNode().boundsInRoot
        move(id, 2.7f, 0f)
        val target = preview.fetchSemanticsNode().boundsInRoot
        assertEquals(area.right, target.right, 1f)
        assertEquals(area.top, target.top, 1f)
        assertSame(original, inspect(id) { it })
        release()
        saved(CellRect(3, 0, 2, 2))
        assertEquals(target, widget(id).fetchSemanticsNode().boundsInRoot)
        assertEquals(target, frame.fetchSemanticsNode().boundsInRoot)
        move(id, -1f, 2f, hold = false)
        val next = preview.fetchSemanticsNode().boundsInRoot
        release()
        saved(CellRect(2, 2, 2, 2))
        assertEquals(next, frame.fetchSemanticsNode().boundsInRoot)
        assertSame(original, inspect(id) { it })
        grid.assertIsDisplayed()
    }

    @Test
    fun u6_6_homeDuringFirstDragIgnoresLaterRelease() {
        val id = add()
        val before = layout()
        val bounds = widget(id).fetchSemanticsNode().boundsInRoot
        move(id, 2f, 1f)
        home()
        release()
        openWidgets()
        preview.assertDoesNotExist()
        frame.assertDoesNotExist()
        assertEquals(bounds, widget(id).fetchSemanticsNode().boundsInRoot)
        assertEquals(before, layout())
    }

    @Test
    fun u6_7_writeFailureRestoresPositionAndAllowsRetry() {
        val id = add()
        val before = layout()
        val bounds = widget(id).fetchSemanticsNode().boundsInRoot
        val scratch = File(app.filesDir, "widget_layout.json.tmp")
        assertTrue(scratch.mkdir())
        try {
            move(id, 1f, 2f)
            release()
            awaitCompose { rule.onNodeWithText("저장하지 못했습니다. 다시 시도해 주세요.").isDisplayed() }
            awaitCompose { rule.onNodeWithTag("widgetDelete").isDisplayed() }
            assertEquals(bounds, widget(id).fetchSemanticsNode().boundsInRoot)
            assertEquals(bounds, frame.fetchSemanticsNode().boundsInRoot)
            assertEquals(before, layout())
            assertTrue(id in ids())
        } finally {
            if (scratch.isDirectory) assertTrue(scratch.delete())
        }
        move(id, 1f, 2f, hold = false)
        release()
        saved(CellRect(1, 2, 2, 2))
    }
}
