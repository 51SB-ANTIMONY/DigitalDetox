package com.digitaldetox.app.launcher

import com.digitaldetox.app.core.CellRect
import com.digitaldetox.app.core.CellSpan
import com.digitaldetox.app.core.Corner
import com.digitaldetox.app.core.PlacedWidget
import com.digitaldetox.app.core.WidgetSizing
import com.digitaldetox.app.core.cellDelta
import com.digitaldetox.app.core.limits
import com.digitaldetox.app.core.movedBy
import com.digitaldetox.app.core.resizedBy

// 끄는 동안의 상태. corner가 null이면 옮기기, 아니면 그 모서리로 크기 바꾸기.
internal data class WidgetDrag(
    val widget: PlacedWidget,
    val corner: Corner?,
    val x: Float = 0f,
    val y: Float = 0f,
)

// 놓으면 들어갈 칸. 겹치는지는 WidgetLayout.canPlace로 따로 확인한다.
internal fun WidgetDrag.target(cellWidth: Float, cellHeight: Float, sizing: WidgetSizing?): CellRect {
    val rect = widget.rect
    val cols = cellDelta(x, cellWidth)
    val rows = cellDelta(y, cellHeight)
    if (corner == null) return rect.movedBy(cols, rows)
    if (sizing == null) return rect
    val limits = sizing.limits(CellSpan(rect.cols, rect.rows), cellWidth, cellHeight)
    return rect.resizedBy(corner, cols, rows, limits)
}
