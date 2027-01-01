package com.digitaldetox.app.launcher

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.digitaldetox.app.core.CellRect
import com.digitaldetox.app.core.Corner
import com.digitaldetox.app.core.PlacedWidget
import com.digitaldetox.app.core.WidgetLayout
import com.digitaldetox.app.core.WidgetSizing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetEditTest {
    @get:Rule
    val rule = createComposeRule()

    private val grid get() = rule.onNodeWithTag("widgetGrid")
    private val frame get() = rule.onNodeWithTag("widgetFrame")
    private val delete get() = rule.onNodeWithTag("widgetDelete")
    private val child get() = rule.onNodeWithTag("child")
    private val calls = mutableListOf<String>()
    private var visible by mutableStateOf(true)
    private var editing by mutableStateOf<Int?>(null)
    private var rect by mutableStateOf(CellRect(0, 0, 2, 2))

    private fun consumingChild() {
        rule.setContent {
            if (visible) {
                Box(Modifier.fillMaxSize().testTag("child").widgetLongPressDrag(
                    onLongPress = { calls.add("start") },
                    onDrag = { dx, _ -> if (dx != 0f) calls.add("drag") },
                    onDrop = { calls.add("drop") },
                    onCancel = { calls.add("cancel") },
                )) {
                    Box(Modifier.fillMaxSize().pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                for (change in awaitPointerEvent().changes) {
                                    if (!change.isConsumed && !change.pressed) calls.add("up")
                                    change.consume()
                                }
                            }
                        }
                    })
                }
            }
        }
    }

    @Test
    fun u5_1_consumingChildGetsShortTapButNotLongPressRelease() {
        consumingChild()
        child.performTouchInput { click() }
        child.performTouchInput { longClick() }
        rule.runOnIdle { assertEquals(listOf("up", "start", "drop"), calls) }
    }

    @Test
    fun u5_1_dragContinuesUntilCancelledOrRemoved() {
        consumingChild()
        child.performTouchInput {
            down(center)
            advanceEventTime(1500)
            moveBy(Offset(1f, 0f))
            moveBy(Offset(50f, 0f))
            cancel()
        }
        rule.runOnIdle {
            assertTrue("drag" in calls)
            assertEquals(listOf("start", "cancel"), calls.filterNot { it == "drag" })
            calls.clear()
        }
        child.performTouchInput {
            down(center)
            advanceEventTime(1500)
            move()
        }
        rule.runOnIdle { visible = false }
        rule.runOnIdle { assertEquals(listOf("start", "cancel"), calls) }
        rule.onRoot().performTouchInput { cancel() }
    }

    @Test
    fun u5_2_slopSecondFingerAndEarlyCancelAbandonLongPress() {
        consumingChild()
        child.performTouchInput {
            down(center)
            moveBy(Offset(width / 3f, 0f))
            advanceEventTime(1500)
            up()
            down(0, center)
            down(1, center + Offset(20f, 0f))
            up(1)
            advanceEventTime(1500)
            up(0)
            down(center)
            cancel()
        }
        rule.runOnIdle {
            assertEquals(3, calls.count { it == "up" })
            assertTrue("start" !in calls)
        }
    }

    @Test
    fun u5_2_secondFingerOnAnotherWidgetCancelsBothTimers() {
        show(other = true)
        grid.performTouchInput {
            down(0, Offset(width * 0.2f, height * 0.15f))
            down(1, Offset(width * 0.8f, height * 0.65f))
            advanceEventTime(1500)
            up(1)
            up(0)
        }
        frame.assertDoesNotExist()
    }

    private fun show(other: Boolean = false, available: Boolean = true) {
        rule.setContent {
            val widgets = buildList {
                add(PlacedWidget(1, rect))
                if (other) add(PlacedWidget(2, CellRect(3, 3, 2, 2)))
            }
            DetoxTheme {
                WidgetScreen(
                    WidgetLayout(widgets), null, null, editing,
                    onPickingChange = { error("빈칸 선택") },
                    onEditingChange = { editing = it },
                    onAdd = { _, _ -> },
                    onNoRoom = {},
                    onPlace = { _, _ -> error("저장") },
                    onRemove = { calls.add("delete:$it") },
                    sizingOf = { if (available) WidgetSizing(1, 1) else null },
                ) { widget ->
                    Box(Modifier.fillMaxSize().clickable { calls.add("click:${widget.id}") })
                }
            }
        }
    }

    @Test
    fun u5_3_4_overlayBlocksOtherWidgetAndDistinguishesTapFromSwipe() {
        show(other = true)
        val first = rule.onNodeWithTag("widget:1")
        val second = rule.onNodeWithTag("widget:2")
        first.performTouchInput { longClick() }
        frame.assertIsDisplayed()
        first.performTouchInput { click() }
        second.performTouchInput { swipe(center, Offset(0f, center.y)) }
        frame.assertIsDisplayed()
        second.performTouchInput { click() }
        frame.assertDoesNotExist()
        rule.runOnIdle { assertTrue(calls.isEmpty()) }
        second.performTouchInput { click() }
        rule.runOnIdle { assertEquals(listOf("click:2"), calls) }
    }

    @Test
    fun u5_5_unavailableWidgetCanBeEditedAndRemoved() {
        show(available = false)
        rule.onNodeWithText("사용할 수 없는 위젯").performTouchInput { longClick() }
        delete.performTouchInput { click() }
        rule.runOnIdle { assertEquals(listOf("delete:1"), calls) }
    }

    @Test
    fun u5_6_controlsFitAtAllCornersAndOnFullGrid() {
        editing = 1
        show()
        val area = grid.fetchSemanticsNode().boundsInRoot
        val cases = listOf(
            CellRect(0, 0, 1, 1), CellRect(4, 0, 1, 1), CellRect(0, 5, 1, 1),
            CellRect(4, 5, 1, 1), CellRect(2, 2, 1, 1), CellRect(0, 0, 5, 6),
        )
        for ((index, cell) in cases.withIndex()) {
            rule.runOnIdle { rect = cell }
            val bounds = frame.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertEquals(rule.onNodeWithTag("widget:1").fetchSemanticsNode().boundsInRoot, bounds)
            for (corner in Corner.entries) rule.onNodeWithTag("handle:$corner").checkTarget()
            delete.checkTarget()
            val button = delete.fetchSemanticsNode().boundsInRoot
            assertTrue(button.left >= area.left && button.right <= area.right)
            assertTrue(button.top >= area.top && button.bottom <= area.bottom)
            when {
                cell.rows == 6 -> assertTrue((button.center - area.center).getDistance() <= 1f)
                cell.row == 5 -> assertTrue(button.bottom <= bounds.top)
                else -> assertTrue(button.top >= bounds.bottom)
            }
            delete.performTouchInput { click() }
            rule.runOnIdle { assertEquals(List(index + 1) { "delete:1" }, calls) }
        }
    }
}
