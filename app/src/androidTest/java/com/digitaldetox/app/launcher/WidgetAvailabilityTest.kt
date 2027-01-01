package com.digitaldetox.app.launcher

import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.digitaldetox.app.core.CellRect
import com.digitaldetox.app.core.PlacedWidget
import com.digitaldetox.app.core.WidgetLayout
import com.digitaldetox.app.core.WidgetSizing
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetAvailabilityTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun u4_7_unavailableWidgetKeepsItsCellsUntilProviderReturns() {
        val sizing = mutableStateOf<WidgetSizing?>(null)
        val layout = WidgetLayout(listOf(PlacedWidget(7, CellRect(1, 2, 3, 2))))
        rule.setContent {
            DetoxTheme {
                WidgetScreen(
                    layout, null, null, null,
                    onPickingChange = { error("위젯이 있는 칸입니다.") },
                    onEditingChange = {},
                    onAdd = { _, _ -> },
                    onNoRoom = {},
                    onPlace = { _, _ -> },
                    onRemove = {},
                    sizingOf = { sizing.value },
                ) { Text("Fake") }
            }
        }
        val widget = rule.onNodeWithTag("widget:7")
        val bounds = widget.fetchSemanticsNode().boundsInRoot
        val unavailable = rule.onNodeWithText("사용할 수 없는 위젯")
        unavailable.assertIsDisplayed()
        rule.onNodeWithText("Fake").assertDoesNotExist()
        widget.performTouchInput { longClick() }
        rule.runOnIdle { sizing.value = WidgetSizing(1, 1) }
        rule.onNodeWithText("Fake").assertIsDisplayed()
        unavailable.assertDoesNotExist()
        assertEquals(bounds, widget.fetchSemanticsNode().boundsInRoot)
    }
}
