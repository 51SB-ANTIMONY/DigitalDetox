package com.digitaldetox.app.launcher

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.digitaldetox.app.core.CellRect
import com.digitaldetox.app.core.Corner
import com.digitaldetox.app.core.PlacedWidget
import com.digitaldetox.app.core.WidgetLayout
import com.digitaldetox.app.core.WidgetSizing
import com.digitaldetox.app.core.placeWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetResizeScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val original = CellRect(1, 2, 2, 2)
    private val both = WidgetSizing(1, 1, resizableWidth = true, resizableHeight = true)
    private var sizing by mutableStateOf<WidgetSizing?>(both)
    private var layout by mutableStateOf(WidgetLayout(listOf(PlacedWidget(1, original))))
    private var editing by mutableStateOf<Int?>(1)
    private val saves = mutableListOf<CellRect>()
    private val area get() = rule.onNodeWithTag("widgetGrid").fetchSemanticsNode().boundsInRoot
    private val widget get() = rule.onNodeWithTag("widget:1")
    private val frame get() = rule.onNodeWithTag("widgetFrame")
    private val preview get() = rule.onNodeWithTag("widgetPreview")

    private fun show() {
        rule.setContent {
            DetoxTheme {
                WidgetScreen(
                    layout, null, null, editing,
                    onPickingChange = { error("빈칸 선택") },
                    onEditingChange = { editing = it },
                    onAdd = { _, _ -> },
                    onNoRoom = {},
                    onPlace = { id, rect ->
                        saves.add(rect)
                        layout = layout.placeWidget(id, rect)
                    },
                    onRemove = {},
                    sizingOf = { sizing },
                ) { Text("Fake") }
            }
        }
    }

    private fun drag(corner: Corner, cols: Float, rows: Float, expected: CellRect, valid: Boolean = true) {
        val before = widget.fetchSemanticsNode().boundsInRoot
        val count = saves.size
        val grid = area
        val dx = grid.width / 5
        val dy = grid.height / 6
        rule.onNodeWithTag("handle:$corner").assertIsDisplayed().performTouchInput {
            down(center)
            moveBy(Offset(cols * dx, rows * dy))
        }
        val target = preview.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(before, widget.fetchSemanticsNode().boundsInRoot)
        assertEquals(grid.left + expected.col * dx, target.left, 1f)
        assertEquals(grid.top + expected.row * dy, target.top, 1f)
        assertEquals(grid.left + (expected.col + expected.cols) * dx, target.right, 1f)
        assertEquals(grid.top + (expected.row + expected.rows) * dy, target.bottom, 1f)
        assertEquals(count, saves.size)
        rule.onRoot().performTouchInput { up() }
        rule.waitUntil(5000) { rule.onNodeWithTag("widgetDelete").isDisplayed() }
        preview.assertDoesNotExist()
        val finalBounds = if (valid) target else before
        assertEquals(finalBounds, frame.fetchSemanticsNode().boundsInRoot)
        assertEquals(finalBounds, widget.fetchSemanticsNode().boundsInRoot)
        if (valid && before != target) {
            assertEquals(count + 1, saves.size)
            assertEquals(expected, saves.last())
        } else {
            assertEquals(count, saves.size)
        }
    }

    @Test
    fun u7_1_3_allCornersReachGridEdgesAndCanShrinkFromThere() {
        show()
        val edges = mapOf(
            Corner.TopLeft to CellRect(0, 0, 3, 4),
            Corner.TopRight to CellRect(1, 0, 4, 4),
            Corner.BottomLeft to CellRect(0, 2, 3, 4),
            Corner.BottomRight to CellRect(1, 2, 4, 4),
        )
        for ((corner, edge) in edges) {
            val x = if (edge.col == 0) -1f else 2f
            val y = if (edge.row == 0) -2f else 2f
            drag(corner, x * 2, y * 2, edge)
            drag(corner, -x, -y, original)
        }
    }

    @Test
    fun u7_2_horizontalOnlyFixedAndUnavailable() {
        sizing = both.copy(resizableHeight = false)
        show()
        val expanded = CellRect(1, 2, 3, 2)
        drag(Corner.TopRight, 1f, -2f, expanded)
        rule.runOnIdle { sizing = WidgetSizing(1, 1) }
        drag(Corner.BottomRight, -2f, -1f, expanded)
        rule.runOnIdle { sizing = null }
        drag(Corner.TopLeft, -1f, -1f, expanded)
    }

    @Test
    fun u7_3_providerLimitsUseMeasuredPixels() {
        show()
        val grid = area
        rule.runOnIdle {
            sizing = WidgetSizing(
                (grid.width * 0.3f).toInt(), (grid.height * 0.25f).toInt(),
                maxResizeWidth = (grid.width * 0.7f).toInt(),
                maxResizeHeight = (grid.height * 0.55f).toInt(),
                resizableWidth = true, resizableHeight = true,
            )
        }
        drag(Corner.BottomRight, 4f, 4f, CellRect(1, 2, 3, 3))
        drag(Corner.BottomRight, -4f, -4f, original)
    }

    @Test
    fun u7_4_collisionRestoresOriginalWithoutSaving() {
        val other = PlacedWidget(2, CellRect(3, 3, 1, 1))
        layout = WidgetLayout(layout.widgets + other)
        val before = layout
        show()
        drag(Corner.BottomRight, 1f, 1f, CellRect(1, 2, 3, 3), valid = false)
        assertEquals(before, layout)
        assertTrue(saves.isEmpty())
    }

    @Test
    fun u7_6_singleCellCentreMovesAndCornerGrows() {
        layout = WidgetLayout(listOf(PlacedWidget(1, CellRect(1, 1, 1, 1))))
        show()
        val delta = Offset(area.width / 5, area.height / 6)
        widget.performTouchInput {
            down(center)
            moveBy(delta)
            up()
        }
        rule.waitUntil(5000) { rule.onNodeWithTag("widgetDelete").isDisplayed() }
        assertEquals(CellRect(2, 2, 1, 1), saves.single())
        drag(Corner.BottomRight, 1f, 1f, CellRect(2, 2, 2, 2))
    }

    @Test
    fun u7_firstLongPressNearCornerStillMoves() {
        editing = null
        show()
        val delta = Offset(area.width / 5, area.height / 6)
        widget.performTouchInput {
            down(Offset(3f, 3f))
            advanceEventTime(1500)
            move()
            moveBy(delta)
            up()
        }
        rule.runOnIdle { assertEquals(CellRect(2, 3, 2, 2), saves.single()) }
    }
}
