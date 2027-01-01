package com.digitaldetox.app.launcher

import android.appwidget.AppWidgetProviderInfo
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.digitaldetox.app.core.Cell
import com.digitaldetox.app.core.CellRect
import com.digitaldetox.app.core.PlacedWidget
import com.digitaldetox.app.core.WidgetLayout
import com.digitaldetox.app.core.WidgetSizing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val grid get() = rule.onNodeWithTag("widgetGrid")
    private val picking = mutableStateOf<Cell?>(null)
    private val sizing = mutableStateOf(WidgetSizing(1, 1, targetCols = 4, targetRows = 2))
    private var added: CellRect? = null
    private var noRoom = 0

    private fun show(rect: CellRect) {
        val layout = WidgetLayout(listOf(PlacedWidget(7, rect)))
        val info = AppWidgetProviderInfo()
        rule.setContent {
            DetoxTheme {
                WidgetScreen(
                    layout, listOf(WidgetChoice(info, "앱", "달력", sizing.value)), picking.value, null,
                    onPickingChange = { picking.value = it },
                    onEditingChange = {},
                    onAdd = { _, place -> added = place },
                    onNoRoom = { noRoom++ },
                    onPlace = { _, _ -> },
                    onRemove = {},
                    sizingOf = { sizing.value },
                ) { Text("Fake") }
            }
        }
    }

    @Test
    fun u3_1_2_occupiedCellIsIgnoredAndPickerUsesGridPixels() {
        show(CellRect(0, 2, 2, 2))
        rule.onNodeWithTag("widget:7").performTouchInput { longClick() }
        rule.runOnIdle { assertNull(picking.value) }
        val bounds = grid.fetchSemanticsNode().boundsInRoot
        rule.runOnIdle { sizing.value = WidgetSizing((bounds.width * 0.7f).toInt(), (bounds.height * 0.25f).toInt()) }
        grid.performTouchInput { longClick(Offset(width * 0.9f, height / 12f)) }
        rule.runOnIdle { assertEquals(Cell(4, 0), picking.value) }
        rule.onNodeWithText("앱").assertIsDisplayed()
        rule.onNodeWithText("달력 · 4×2").performClick()
        rule.runOnIdle { assertEquals(CellRect(1, 0, 4, 2), added) }
    }

    @Test
    fun u3_3_noRoomKeepsPickerOpenWithoutAdding() {
        show(CellRect(1, 0, 1, 2))
        grid.performTouchInput { longClick(Offset(width / 10f, height / 12f)) }
        rule.onNodeWithText("달력 · 4×2").performClick()
        rule.onNodeWithText("취소").assertIsDisplayed().performClick()
        rule.runOnIdle {
            assertEquals(1, noRoom)
            assertNull(added)
            assertNull(picking.value)
        }
        rule.onNodeWithText("Fake").assertIsDisplayed()
    }
}
