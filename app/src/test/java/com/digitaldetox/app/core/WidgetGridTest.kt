package com.digitaldetox.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetGridTest {
    private val empty = WidgetLayout()
    private val first = PlacedWidget(1, CellRect(0, 0, 2, 2))
    private val second = PlacedWidget(2, CellRect(3, 0, 2, 2))
    private val layout = WidgetLayout(listOf(first, second))
    private val free = SpanLimits(1..5, 1..6)

    @Test
    fun u1_1_checksEveryEdgeWithoutOverflow() {
        assertTrue(empty.canPlace(CellRect(0, 0, 5, 6)))
        val rect = CellRect(1, 1, 4, 5)
        for (bad in listOf(-1, Int.MIN_VALUE, Int.MAX_VALUE, 2)) {
            assertFalse(empty.canPlace(rect.copy(col = bad)))
            assertFalse(empty.canPlace(rect.copy(row = bad)))
        }
        for (bad in listOf(0, -1, Int.MIN_VALUE, Int.MAX_VALUE)) {
            assertFalse(empty.canPlace(rect.copy(cols = bad)))
            assertFalse(empty.canPlace(rect.copy(rows = bad)))
        }
    }

    @Test
    fun u1_2_allowsTouchingEdgesAndIgnoresOnlySelf() {
        assertTrue(layout.canPlace(CellRect(2, 0, 1, 2)))
        assertTrue(layout.canPlace(CellRect(0, 2, 5, 1)))
        val overlap = CellRect(1, 1, 2, 2)
        assertFalse(layout.canPlace(overlap))
        assertTrue(layout.canPlace(overlap, 1))
        assertFalse(layout.canPlace(overlap.copy(cols = 3), 1))
    }

    @Test
    fun u1_3_findsNearestPlaceContainingPressedCell() {
        val span = CellSpan(4, 2)
        assertEquals(CellRect(1, 0, 4, 2), empty.findPlace(Cell(4, 0), span))
        assertEquals(CellRect(0, 3, 4, 2), layout.findPlace(Cell(0, 3), span))
        assertNull(layout.findPlace(Cell(2, 0), span))
        assertNull(empty.findPlace(Cell(0, 0), CellSpan(Int.MAX_VALUE, 2)))
        assertNull(empty.findPlace(Cell(Int.MIN_VALUE, 0), span))

        val blocked = empty.addWidget(PlacedWidget(3, CellRect(3, 3, 1, 1)))
        assertEquals(CellRect(2, 1, 2, 2), blocked.findPlace(Cell(2, 2), CellSpan(2, 2)))
    }

    @Test
    fun u1_4_changesOnlyValidWidgetsAndPreservesOrder() {
        assertEquals(layout, empty.addWidget(first).addWidget(second))
        val moved = first.copy(rect = CellRect(1, 0, 2, 2))
        assertEquals(listOf(moved, second), layout.placeWidget(1, moved.rect).widgets)
        assertEquals(listOf(second), layout.removeWidget(1).widgets)
        val open = CellRect(0, 2, 1, 1)
        assertSame(layout, layout.addWidget(first.copy(rect = open)))
        assertSame(layout, layout.placeWidget(3, open))
        assertSame(layout, layout.removeWidget(3))
        for (bad in listOf(second.rect, open.copy(row = 6))) {
            assertSame(layout, layout.addWidget(PlacedWidget(3, bad)))
            assertSame(layout, layout.placeWidget(1, bad))
        }
    }

    @Test
    fun u1_5_usesTargetsOnlyAsAPairAndClampsBothAxes() {
        val size = WidgetSizing(110, 110)
        fun span(s: WidgetSizing) = s.initialSpan(75f, 110f)
        assertEquals(CellSpan(2, 1), span(size))
        assertEquals(CellSpan(4, 2), span(size.copy(targetCols = 4, targetRows = 2)))
        assertEquals(CellSpan(2, 1), span(size.copy(targetCols = 4)))
        assertEquals(CellSpan(2, 1), span(size.copy(targetRows = 2)))
        assertEquals(CellSpan(5, 6), span(size.copy(targetCols = 9, targetRows = 9)))
        assertEquals(CellSpan(1, 6), span(WidgetSizing(0, Int.MAX_VALUE)))
    }

    @Test
    fun u1_6_roundsLimitsInwardAndHandlesMissingOrConflictingBounds() {
        val size = WidgetSizing(210, 310, 101, 120, 499, 599, resizableWidth = true, resizableHeight = true)
        fun limits(s: WidgetSizing) = s.limits(CellSpan(1, 6), 100f, 100f)
        assertEquals(SpanLimits(2..4, 2..5), limits(size))
        assertEquals(SpanLimits(1..1, 2..5), limits(size.copy(resizableWidth = false)))
        assertEquals(SpanLimits(2..4, 6..6), limits(size.copy(resizableHeight = false)))
        assertEquals(SpanLimits(3..5, 4..6), limits(size.copy(
            minResizeWidth = 500, minResizeHeight = 500, maxResizeWidth = 0, maxResizeHeight = 300,
        )))
        assertEquals(SpanLimits(2..2, 1..6), limits(size.copy(
            minWidth = 150, maxResizeWidth = 150, minResizeHeight = 0, maxResizeHeight = 900,
        )))
        assertEquals(SpanLimits(5..5, 6..6), size.limits(CellSpan(1, 1), 1f, 1f))
    }

    @Test
    fun u1_7_keepsOppositeCornerFixedAtEveryEdge() {
        val rect = CellRect(1, 2, 2, 2)
        val low = Int.MIN_VALUE
        val high = Int.MAX_VALUE
        assertEquals(CellRect(0, 0, 3, 4), rect.resizedBy(Corner.TopLeft, low, low, free))
        assertEquals(CellRect(1, 0, 4, 4), rect.resizedBy(Corner.TopRight, high, low, free))
        assertEquals(CellRect(0, 2, 3, 4), rect.resizedBy(Corner.BottomLeft, low, high, free))
        assertEquals(CellRect(1, 2, 4, 4), rect.resizedBy(Corner.BottomRight, high, high, free))
        assertEquals(CellRect(2, 3, 1, 1), rect.resizedBy(Corner.TopLeft, high, high, free))
        assertEquals(CellRect(1, 2, 1, 1), rect.resizedBy(Corner.BottomRight, low, low, free))
    }

    @Test
    fun u1_7_clampsOnlyDraggedAxesEvenWhenMinimumExceedsRoom() {
        val rect = CellRect(1, 1, 2, 2)
        val limits = SpanLimits(2..3, 3..4)
        assertEquals(CellRect(1, 1, 3, 2), rect.resizedBy(Corner.BottomRight, 8, 0, limits))
        assertEquals(CellRect(1, 1, 2, 3), rect.resizedBy(Corner.BottomRight, -8, -8, limits))
        assertEquals(CellRect(0, 0, 3, 3), rect.resizedBy(Corner.TopLeft, -1, -1, SpanLimits(5..5, 6..6)))
    }

    @Test
    fun u1_8_movesWithoutResizingAndRoundsSignedDistances() {
        val rect = CellRect(1, 1, 2, 3)
        assertEquals(CellRect(2, 0, 2, 3), rect.movedBy(1, -1))
        assertEquals(CellRect(0, 3, 2, 3), rect.movedBy(Int.MIN_VALUE, Int.MAX_VALUE))
        assertEquals(CellRect(3, 0, 2, 3), rect.movedBy(Int.MAX_VALUE, Int.MIN_VALUE))
        for (sign in listOf(-1, 1)) {
            assertEquals(0, cellDelta(sign * 40f, 100f))
            assertEquals(sign, cellDelta(sign * 60f, 100f))
        }
    }

    @Test
    fun u1_8_invalidCellSizesDoNotMoveOrResize() {
        val size = WidgetSizing(100, 200, resizableWidth = true, resizableHeight = true)
        for (bad in listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY)) {
            assertEquals(0, cellDelta(100f, bad))
            assertEquals(CellSpan(1, 1), size.initialSpan(bad, bad))
            assertEquals(SpanLimits(2..2, 3..3), size.limits(CellSpan(2, 3), bad, bad))
        }
        assertEquals(0, cellDelta(Float.NaN, 100f))
    }

    @Test
    fun u1_12_protectsPlacedAndPendingIdsAndRetainsOnlyLiveWidgets() {
        val live = setOf(2, 3, 4)
        assertEquals(setOf(4), layout.orphanIds(live, 3))
        assertEquals(setOf(3, 4), layout.orphanIds(live, null))
        assertEquals(listOf(second), layout.retainWidgets(live).widgets)
        assertEquals(empty, layout.retainWidgets(emptySet()))
        assertEquals(layout, layout.retainWidgets(setOf(2, 1, 3)))
    }
}
