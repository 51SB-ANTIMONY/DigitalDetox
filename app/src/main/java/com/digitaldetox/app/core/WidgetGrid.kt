package com.digitaldetox.app.core

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

const val WIDGET_COLUMNS = 5
const val WIDGET_ROWS = 6

data class Cell(val col: Int, val row: Int)

data class CellSpan(val cols: Int, val rows: Int)

// 파일에서 읽는 값이다. init에서 require로 검사하면 잘못된 파일에서 앱이 죽으므로 sanitized()로 거른다.
@Serializable
data class CellRect(val col: Int, val row: Int, val cols: Int, val rows: Int)

@Serializable
data class PlacedWidget(val id: Int, val rect: CellRect)

@Serializable
data class WidgetLayout(val widgets: List<PlacedWidget> = emptyList())

enum class Corner { TopLeft, TopRight, BottomLeft, BottomRight }

data class SpanLimits(val cols: IntRange, val rows: IntRange)

// AppWidgetProviderInfo에서 크기 계산에 쓰는 값만 옮긴 것. 길이는 모두 px, 0은 지정 안 함.
data class WidgetSizing(
    val minWidth: Int,
    val minHeight: Int,
    val minResizeWidth: Int = minWidth,
    val minResizeHeight: Int = minHeight,
    val maxResizeWidth: Int = 0,
    val maxResizeHeight: Int = 0,
    val targetCols: Int = 0,
    val targetRows: Int = 0,
    val resizableWidth: Boolean = false,
    val resizableHeight: Boolean = false,
)

// 격자 안에 완전히 들어가는지. 큰 값에서 col + cols가 넘치지 않게 비교한다.
fun CellRect.inGrid(): Boolean =
    col in 0 until WIDGET_COLUMNS && row in 0 until WIDGET_ROWS &&
        cols in 1..(WIDGET_COLUMNS - col) && rows in 1..(WIDGET_ROWS - row)

fun CellRect.overlaps(other: CellRect): Boolean =
    col < other.col.toLong() + other.cols && other.col < col.toLong() + cols &&
        row < other.row.toLong() + other.rows && other.row < row.toLong() + rows

fun WidgetLayout.canPlace(rect: CellRect, ignoreId: Int? = null): Boolean =
    rect.inGrid() && widgets.none { it.id != ignoreId && it.rect.overlaps(rect) }

fun WidgetLayout.findPlace(cell: Cell, span: CellSpan): CellRect? {
    if (cell.col !in 0 until WIDGET_COLUMNS || cell.row !in 0 until WIDGET_ROWS) return null
    if (span.cols !in 1..WIDGET_COLUMNS || span.rows !in 1..WIDGET_ROWS) return null

    // 누른 칸을 포함하려면 왼쪽과 위로만 밀 수 있다. 같은 거리면 열을 덜 민 쪽이 먼저다.
    for (distance in 0..(span.cols + span.rows - 2)) {
        for (dx in 0 until span.cols) {
            val dy = distance - dx
            if (dy !in 0 until span.rows) continue
            val rect = CellRect(cell.col - dx, cell.row - dy, span.cols, span.rows)
            if (canPlace(rect)) return rect
        }
    }
    return null
}

fun WidgetLayout.addWidget(widget: PlacedWidget): WidgetLayout {
    if (widgets.any { it.id == widget.id } || !canPlace(widget.rect)) return this
    return copy(widgets = widgets + widget)
}

fun WidgetLayout.placeWidget(id: Int, rect: CellRect): WidgetLayout {
    if (widgets.none { it.id == id } || !canPlace(rect, id)) return this
    return copy(widgets = widgets.map { if (it.id == id) it.copy(rect = rect) else it })
}

fun WidgetLayout.removeWidget(id: Int): WidgetLayout {
    val widget = widgets.find { it.id == id } ?: return this
    return copy(widgets = widgets - widget)
}

fun WidgetLayout.sanitized(): WidgetLayout = widgets.fold(WidgetLayout()) { layout, widget ->
    layout.addWidget(widget)
}

fun WidgetLayout.retainWidgets(liveIds: Set<Int>): WidgetLayout =
    copy(widgets = widgets.filter { it.id in liveIds })

fun WidgetLayout.orphanIds(liveIds: Set<Int>, pendingId: Int?): Set<Int> =
    liveIds.filterTo(mutableSetOf()) { id -> id != pendingId && widgets.none { it.id == id } }

private fun minimumSpan(pixels: Int, cell: Float, count: Int): Int {
    if (!cell.isFinite() || cell <= 0f) return 1
    return ceil(pixels / cell).toInt().coerceIn(1, count)
}

fun WidgetSizing.initialSpan(cellWidth: Float, cellHeight: Float): CellSpan {
    if (targetCols > 0 && targetRows > 0) {
        return CellSpan(targetCols.coerceAtMost(WIDGET_COLUMNS), targetRows.coerceAtMost(WIDGET_ROWS))
    }
    return CellSpan(
        minimumSpan(minWidth, cellWidth, WIDGET_COLUMNS),
        minimumSpan(minHeight, cellHeight, WIDGET_ROWS),
    )
}

fun WidgetSizing.limits(current: CellSpan, cellWidth: Float, cellHeight: Float): SpanLimits {
    fun range(resizable: Boolean, size: Int, cell: Float, count: Int, min: Int, low: Int, high: Int): IntRange {
        if (!resizable || !cell.isFinite() || cell <= 0f) return size..size
        val first = minimumSpan(minOf(min, low), cell, count)
        val last = if (high <= 0 || high < min) count else floor(high / cell).toInt()
        return first..last.coerceIn(first, count)
    }
    return SpanLimits(
        range(resizableWidth, current.cols, cellWidth, WIDGET_COLUMNS, minWidth, minResizeWidth, maxResizeWidth),
        range(resizableHeight, current.rows, cellHeight, WIDGET_ROWS, minHeight, minResizeHeight, maxResizeHeight),
    )
}

fun cellDelta(distance: Float, cellSize: Float): Int {
    if (!distance.isFinite() || !cellSize.isFinite() || cellSize <= 0f) return 0
    return (distance / cellSize).roundToInt()
}

fun CellRect.movedBy(cols: Int, rows: Int): CellRect {
    if (!inGrid()) return this
    return copy(
        col = col + cols.coerceIn(-col, WIDGET_COLUMNS - this.cols - col),
        row = row + rows.coerceIn(-row, WIDGET_ROWS - this.rows - row),
    )
}

fun CellRect.resizedBy(corner: Corner, cols: Int, rows: Int, limits: SpanLimits): CellRect {
    if (!inGrid()) return this
    fun resize(size: Int, delta: Int, reverse: Boolean, range: IntRange, room: Int): Int {
        if (delta == 0) return size
        val requested = if (reverse) size.toLong() - delta else size.toLong() + delta
        return requested.coerceIn(range.first.toLong(), range.last.toLong()).toInt().coerceIn(1, room)
    }

    val left = corner == Corner.TopLeft || corner == Corner.BottomLeft
    val top = corner == Corner.TopLeft || corner == Corner.TopRight
    val width = resize(this.cols, cols, left, limits.cols, if (left) col + this.cols else WIDGET_COLUMNS - col)
    val height = resize(this.rows, rows, top, limits.rows, if (top) row + this.rows else WIDGET_ROWS - row)
    return CellRect(
        if (left) col + this.cols - width else col,
        if (top) row + this.rows - height else row,
        width,
        height,
    )
}
