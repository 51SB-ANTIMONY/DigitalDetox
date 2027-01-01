package com.digitaldetox.app.launcher

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.digitaldetox.app.core.CellRect
import com.digitaldetox.app.core.PlacedWidget
import com.digitaldetox.app.core.WidgetLayout
import com.digitaldetox.app.core.placeWidget
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetMoveTest {
    @get:Rule
    val rule = createComposeRule()

    private val original = CellRect(0, 0, 2, 2)
    private val other = PlacedWidget(2, CellRect(3, 0, 2, 2))
    private var layout by mutableStateOf(WidgetLayout(listOf(PlacedWidget(1, original), other)))
    private var editing by mutableStateOf<Int?>(1)
    private val saves = mutableListOf<CellRect>()
    private val widget get() = rule.onNodeWithTag("widget:1")
    private val frame get() = rule.onNodeWithTag("widgetFrame")
    private val preview get() = rule.onNodeWithTag("widgetPreview")
    private val area get() = rule.onNodeWithTag("widgetGrid").fetchSemanticsNode().boundsInRoot

    private fun show(save: suspend (CellRect) -> Unit = { layout = layout.placeWidget(1, it) }) {
        rule.setContent {
            DetoxTheme {
                WidgetScreen(
                    layout, null, null, editing,
                    onPickingChange = { error("빈칸 선택") },
                    onEditingChange = { editing = it },
                    onAdd = { _, _ -> },
                    onNoRoom = {},
                    onPlace = { id, rect ->
                        assertEquals(1, id)
                        saves.add(rect)
                        save(rect)
                    },
                    onRemove = {},
                    sizingOf = { null },
                ) { Text("Fake") }
            }
        }
    }

    private fun drag(x: Float, y: Float, longPress: Boolean = false) {
        val delta = Offset(x * area.width / 5, y * area.height / 6)
        widget.performTouchInput {
            down(center)
            if (longPress) {
                advanceEventTime(1500)
                move()
            }
            moveBy(delta)
        }
    }

    private fun release() {
        rule.onRoot().performTouchInput { up() }
    }

    @Test
    fun u6_1_2_5_firstFingerAndOverlayUseTheSamePreviewAndDrop() {
        editing = null
        show()
        val start = widget.fetchSemanticsNode().boundsInRoot
        drag(0.7f, 1.3f, longPress = true)
        val moving = widget.fetchSemanticsNode().boundsInRoot
        assertEquals(start.left + area.width * 0.7f / 5, moving.left, 1f)
        assertEquals(start.top + area.height * 1.3f / 6, moving.top, 1f)
        val target = preview.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(area.left + area.width / 5, target.left, 1f)
        assertEquals(area.top + area.height / 6, target.top, 1f)
        release()
        assertEquals(target, frame.fetchSemanticsNode().boundsInRoot)
        assertEquals(target, widget.fetchSemanticsNode().boundsInRoot)
        drag(-1f, 0f)
        preview.assertIsDisplayed()
        release()
        frame.assertIsDisplayed()
        rule.runOnIdle {
            assertEquals(listOf(CellRect(1, 1, 2, 2), CellRect(0, 1, 2, 2)), saves)
            assertEquals(1, editing)
        }
    }

    @Test
    fun u6_3_invalidAndUnchangedDropsNeverSave() {
        show()
        val start = widget.fetchSemanticsNode().boundsInRoot
        val second = rule.onNodeWithTag("widget:2")
        val fixed = second.fetchSemanticsNode().boundsInRoot
        for (dx in listOf(2f, 0.2f)) {
            drag(dx, 0f)
            preview.assertIsDisplayed()
            release()
            preview.assertDoesNotExist()
            assertEquals(start, frame.fetchSemanticsNode().boundsInRoot)
            assertEquals(start, widget.fetchSemanticsNode().boundsInRoot)
            assertEquals(fixed, second.fetchSemanticsNode().boundsInRoot)
        }
        assertTrue(saves.isEmpty())
    }

    @Test
    fun u6_4_clampsFingerAndTargetToEdges() {
        show()
        drag(8f, 8f)
        for (node in listOf(widget, preview)) {
            val bounds = node.fetchSemanticsNode().boundsInRoot
            assertEquals(area.right, bounds.right, 1f)
            assertEquals(area.bottom, bounds.bottom, 1f)
        }
        release()
        rule.runOnIdle { assertEquals(CellRect(3, 4, 2, 2), saves.single()) }
    }

    @Test
    fun u6_6_cancelExitAndRemovalDiscardUnfinishedDrags() {
        show()
        val start = widget.fetchSemanticsNode().boundsInRoot
        drag(0f, 2f)
        rule.onRoot().performTouchInput { cancel() }
        preview.assertDoesNotExist()
        assertEquals(start, widget.fetchSemanticsNode().boundsInRoot)
        drag(0f, 2f)
        rule.runOnIdle { editing = null }
        frame.assertDoesNotExist()
        release()
        assertEquals(start, widget.fetchSemanticsNode().boundsInRoot)
        rule.runOnIdle { editing = 1 }
        drag(0f, 2f)
        rule.runOnIdle { layout = WidgetLayout(listOf(other)) }
        widget.assertDoesNotExist()
        release()
        preview.assertDoesNotExist()
        assertTrue(saves.isEmpty())
    }

    @Test
    fun u6_2_holdsTargetDuringWriteAndUntilCollection() {
        val pending = CompletableDeferred<Unit>()
        show { pending.await() }
        drag(0f, 2f)
        val target = preview.fetchSemanticsNode().boundsInRoot
        release()
        assertEquals(target, widget.fetchSemanticsNode().boundsInRoot)
        drag(1f, 0f)
        preview.assertDoesNotExist()
        release()
        rule.runOnIdle { pending.complete(Unit) }
        rule.mainClock.advanceTimeBy(64)
        assertEquals(target, widget.fetchSemanticsNode().boundsInRoot)
        rule.runOnIdle { layout = layout.placeWidget(1, saves.single()) }
        assertEquals(target, frame.fetchSemanticsNode().boundsInRoot)
        rule.onNodeWithTag("widgetDelete").assertIsDisplayed()
    }

    @Test
    fun u6_7_failureAndUnchangedStoreBothReleaseOverride() {
        show { if (saves.size == 1) throw IOException() }
        val start = widget.fetchSemanticsNode().boundsInRoot
        repeat(2) {
            drag(0f, 2f)
            release()
            rule.mainClock.advanceTimeBy(1200)
            assertEquals(start, widget.fetchSemanticsNode().boundsInRoot)
            assertEquals(start, frame.fetchSemanticsNode().boundsInRoot)
        }
        assertEquals(2, saves.size)
    }
}
