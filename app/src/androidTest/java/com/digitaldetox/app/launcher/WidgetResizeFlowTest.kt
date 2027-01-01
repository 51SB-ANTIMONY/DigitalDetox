package com.digitaldetox.app.launcher

import android.appwidget.AppWidgetManager
import android.util.SizeF
import android.widget.TextView
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.core.view.descendants
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.digitaldetox.app.core.CellRect
import com.digitaldetox.app.core.Corner
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetResizeFlowTest : WidgetTestBase() {
    private val manager get() = AppWidgetManager.getInstance(app)
    private val frame get() = rule.onNodeWithTag("widgetFrame")
    private fun widget(id: Int) = rule.onNodeWithTag("widget:$id")

    private fun size(id: Int) = manager.getAppWidgetOptions(id)
        .getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)?.singleOrNull()

    private fun report(id: Int) = inspect(id) { view ->
        view.descendants.filterIsInstance<TextView>().firstOrNull()?.contentDescription?.toString()
    }

    private fun waitForReport(id: Int, expected: SizeF) {
        awaitSystem("제공자가 받은 크기", { report(id) }) { it == "sizes:[$expected]" }
    }

    private fun edit(): Int {
        pickAt(1, 2)
        select("테스트 가로세로 · 2×2")
        val id = placed().id
        awaitSystem("초기 위젯 크기", { size(id) }) { it != null }
        waitForReport(id, requireNotNull(size(id)))
        widget(id).performTouchInput { longClick() }
        awaitCompose { frame.isDisplayed() }
        return id
    }

    private fun resize(id: Int, corner: Corner, dx: Int, dy: Int, expected: CellRect) {
        val area = grid.fetchSemanticsNode().boundsInRoot
        val before = widget(id).fetchSemanticsNode().boundsInRoot
        val oldSize = requireNotNull(size(id))
        val delta = Offset(dx * area.width / 5, dy * area.height / 6)
        rule.onNodeWithTag("handle:$corner").performTouchInput {
            down(center)
            moveBy(delta * 0.65f)
        }
        val preview = rule.onNodeWithTag("widgetPreview")
        preview.assertIsDisplayed()
        assertEquals(oldSize, size(id))
        rule.onRoot().performTouchInput { moveBy(delta * 0.35f) }
        val target = preview.fetchSemanticsNode().boundsInRoot
        assertEquals(before, widget(id).fetchSemanticsNode().boundsInRoot)
        assertEquals(oldSize, size(id))
        assertEquals("sizes:[$oldSize]", report(id))
        rule.onRoot().performTouchInput { up() }
        awaitSystem("크기 저장", ::layout) { it.widgets.singleOrNull()?.rect == expected }
        awaitCompose { rule.onNodeWithTag("widgetDelete").isDisplayed() }
        assertEquals(target, widget(id).fetchSemanticsNode().boundsInRoot)
        assertEquals(target, frame.fetchSemanticsNode().boundsInRoot)
        val density = app.resources.displayMetrics.density
        awaitSystem("위젯 크기 갱신", { size(id) }) { it != null && it != oldSize }
        val updated = requireNotNull(size(id))
        assertEquals((target.width - before.width) / density, updated.width - oldSize.width, 0.1f)
        assertEquals((target.height - before.height) / density, updated.height - oldSize.height, 0.1f)
        waitForReport(id, updated)
    }

    @Test
    fun u7_1_5_eachDropChangesTheProviderSizeAndKeepsTheView() {
        val id = edit()
        val view = requireNotNull(inspect(id) { it })
        resize(id, Corner.TopLeft, -1, -1, CellRect(0, 1, 3, 3))
        resize(id, Corner.TopRight, 1, -1, CellRect(0, 0, 4, 4))
        resize(id, Corner.BottomLeft, 1, 1, CellRect(1, 0, 3, 5))
        resize(id, Corner.BottomRight, 1, 1, CellRect(1, 0, 4, 6))
        assertSame(view, inspect(id) { it })
        val bounds = frame.fetchSemanticsNode().boundsInRoot
        home()
        openWidgets()
        assertEquals(bounds, widget(id).fetchSemanticsNode().boundsInRoot)
        assertEquals(CellRect(1, 0, 4, 6), layout().widgets.single().rect)
    }

    @Test
    fun u7_5_failedResizeRestoresDisplayedAndReportedSizes() {
        val id = edit()
        val original = requireNotNull(size(id))
        val before = frame.fetchSemanticsNode().boundsInRoot
        val area = grid.fetchSemanticsNode().boundsInRoot
        val scratch = File(app.filesDir, "widget_layout.json.tmp")
        assertTrue(scratch.mkdir())
        try {
            rule.onNodeWithTag("handle:BottomRight").performTouchInput {
                down(center)
                moveBy(Offset(area.width / 5, area.height / 6))
                up()
            }
            awaitCompose { rule.onNodeWithText("저장하지 못했습니다. 다시 시도해 주세요.").isDisplayed() }
            awaitCompose { rule.onNodeWithTag("widgetDelete").isDisplayed() }
            assertEquals(before, widget(id).fetchSemanticsNode().boundsInRoot)
            assertEquals(before, frame.fetchSemanticsNode().boundsInRoot)
            assertEquals(CellRect(1, 2, 2, 2), layout().widgets.single().rect)
            assertEquals(original, size(id))
            waitForReport(id, original)
        } finally {
            if (scratch.isDirectory) assertTrue(scratch.delete())
        }
    }
}
