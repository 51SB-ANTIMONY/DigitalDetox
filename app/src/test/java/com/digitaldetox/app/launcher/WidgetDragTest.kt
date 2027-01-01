package com.digitaldetox.app.launcher

import com.digitaldetox.app.core.CellRect
import com.digitaldetox.app.core.Corner
import com.digitaldetox.app.core.PlacedWidget
import com.digitaldetox.app.core.WidgetSizing
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetDragTest {
    private val widget = PlacedWidget(1, CellRect(1, 1, 2, 3))

    @Test
    fun u6_2_roundsEachAxisAndAllowsUnavailableWidgets() {
        val drag = WidgetDrag(widget, null, -60f, 80f)
        assertEquals(CellRect(0, 1, 2, 3), drag.target(100f, 200f, null))
        assertEquals(CellRect(0, 2, 2, 3), drag.target(100f, 100f, WidgetSizing(1, 1)))
        assertEquals(widget.rect, drag.target(Float.NaN, 0f, null))
    }

    @Test
    fun u6_4_clampsAtEdgesAndKeepsSpan() {
        val drag = WidgetDrag(widget, null, Float.MAX_VALUE, -Float.MAX_VALUE)
        assertEquals(CellRect(3, 0, 2, 3), drag.target(80f, 99f, null))
        assertEquals(CellRect(0, 3, 2, 3), drag.copy(x = drag.y, y = drag.x).target(80f, 99f, null))
    }

    @Test
    fun u6_cornersDoNotMoveUnavailableWidgets() {
        for (corner in Corner.entries) {
            assertEquals(widget.rect, WidgetDrag(widget, corner, 300f, 200f).target(80f, 100f, null))
        }
    }
}
