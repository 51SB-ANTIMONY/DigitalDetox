package com.digitaldetox.app.launcher

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.digitaldetox.app.core.CellRect
import com.digitaldetox.app.core.PlacedWidget
import com.digitaldetox.app.core.WidgetLayout
import com.digitaldetox.app.core.WidgetSizing
import com.digitaldetox.app.core.placeWidget
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetReleaseTest {
    @get:Rule
    val rule = createComposeRule()

    private fun release(resize: Boolean) {
        var editing by mutableStateOf(if (resize) 1 else null)
        var layout by mutableStateOf(WidgetLayout(listOf(PlacedWidget(1, CellRect(1, 1, 2, 2)))))
        rule.setContent {
            DetoxTheme {
                WidgetScreen(
                    layout, null, null, editing,
                    onPickingChange = {},
                    onEditingChange = { editing = it },
                    onAdd = { _, _ -> },
                    onNoRoom = {},
                    onPlace = { id, rect -> layout = layout.placeWidget(id, rect) },
                    onRemove = {},
                    sizingOf = { WidgetSizing(1, 1, resizableWidth = true) },
                ) { Text("Fake") }
            }
        }
        val width = rule.onNodeWithTag("widgetGrid").fetchSemanticsNode().boundsInRoot.width / 5
        rule.onNodeWithTag(if (resize) "handle:BottomRight" else "widget:1").performTouchInput {
            down(center)
            if (!resize) {
                advanceEventTime(1500)
                move()
            }
            // 마지막 이동은 MOVE 없이 UP에만 실어 보낸다.
            updatePointerTo(0, center + Offset(width, 0f))
            up()
        }
        val expected = if (resize) CellRect(1, 1, 3, 2) else CellRect(2, 1, 2, 2)
        rule.runOnIdle { assertEquals(expected, layout.widgets.single().rect) }
    }

    @Test
    fun firstLongPressUsesUpPosition() = release(false)

    @Test
    fun overlayHandleUsesUpPosition() = release(true)
}
