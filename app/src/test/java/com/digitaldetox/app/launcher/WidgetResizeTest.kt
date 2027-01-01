package com.digitaldetox.app.launcher

import com.digitaldetox.app.core.CellRect
import com.digitaldetox.app.core.Corner
import com.digitaldetox.app.core.PlacedWidget
import com.digitaldetox.app.core.WidgetSizing
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetResizeTest {
    private val widget = PlacedWidget(1, CellRect(1, 2, 2, 2))
    private val both = WidgetSizing(1, 1, resizableWidth = true, resizableHeight = true)

    @Test
    fun u7_1_eachCornerKeepsTheOppositeCornerFixed() {
        fun resize(corner: Corner, x: Float, y: Float) = WidgetDrag(widget, corner, x, y).target(75f, 110f, both)
        assertEquals(CellRect(0, 1, 3, 3), resize(Corner.TopLeft, -60f, -100f))
        assertEquals(CellRect(1, 1, 3, 3), resize(Corner.TopRight, 60f, -100f))
        assertEquals(CellRect(0, 2, 3, 3), resize(Corner.BottomLeft, -60f, 100f))
        assertEquals(CellRect(1, 2, 3, 3), resize(Corner.BottomRight, 60f, 100f))
    }

    @Test
    fun u7_2_preservesLockedAxesAndUnavailableWidgets() {
        val drag = WidgetDrag(widget, Corner.TopLeft, -75f, -110f)
        assertEquals(CellRect(0, 2, 3, 2), drag.target(75f, 110f, both.copy(resizableHeight = false)))
        assertEquals(CellRect(1, 1, 2, 3), drag.target(75f, 110f, both.copy(resizableWidth = false)))
        assertEquals(widget.rect, drag.target(75f, 110f, WidgetSizing(1, 1)))
        assertEquals(widget.rect, drag.target(75f, 110f, null))
    }

    @Test
    fun u7_3_pixelLimitsOnlyApplyOnAxesWithNonzeroCellDelta() {
        val size = WidgetSizing(
            100, 225, maxResizeWidth = 299, maxResizeHeight = 500,
            resizableWidth = true, resizableHeight = true,
        )
        val drag = WidgetDrag(widget, Corner.BottomRight, 450f, 45f)
        assertEquals(CellRect(1, 2, 3, 2), drag.target(75f, 110f, size))
        assertEquals(CellRect(1, 2, 2, 3), drag.copy(x = -500f, y = -500f).target(75f, 110f, size))
        assertEquals(CellRect(1, 2, 4, 4), drag.copy(y = 900f).target(75f, 110f, both))
        assertEquals(widget.rect, drag.target(0f, Float.NaN, both))
    }

    @Test
    fun u7_6_singleCellCanGrowOrMove() {
        val single = PlacedWidget(1, CellRect(2, 2, 1, 1))
        val drag = WidgetDrag(single, Corner.BottomRight, 75f, 110f)
        assertEquals(CellRect(2, 2, 2, 2), drag.target(75f, 110f, both))
        assertEquals(CellRect(3, 3, 1, 1), drag.copy(corner = null).target(75f, 110f, both))
    }
}
