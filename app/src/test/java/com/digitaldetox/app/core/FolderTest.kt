package com.digitaldetox.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class FolderTest {
    private val a = LaunchTarget(AppId("app.a", 0L), "Main")
    private val b = a.copy(activity = "Other")
    private val c = a.copy(app = AppId("app.a", 12L))
    private val first = Folder("first", listOf(a))
    private val second = Folder("second", listOf(a, b, c))
    private val third = Folder("third")
    private val layout = HomeLayout(listOf(first, second, third))

    @Test
    fun u3_1_acceptsSixAppsAndRefusesSeventh() {
        val targets = List(7) { LaunchTarget(AppId("app.$it", 0L), "Main") }
        val full = targets.take(6).fold(HomeLayout(listOf(third))) { current, target ->
            current.addApp("third", target)
        }
        assertSame(full, full.addApp("third", targets.last()))
        assertEquals(HomeLayout(listOf(Folder("third", targets.take(6)))), full)
    }

    @Test
    fun u3_1_refusesDuplicateOnlyInTheSameFolder() {
        val original = HomeLayout(listOf(first, third))
        assertSame(original, original.addApp("first", a.copy()))
        assertEquals(HomeLayout(listOf(first, Folder("third", listOf(a)))), original.addApp("third", a))
        assertEquals(HomeLayout(listOf(Folder("first", listOf(a)), third)), original)
    }

    @Test
    fun u3_1_acceptsTenFoldersAndRefusesEleventh() {
        val full = (2..10).fold(HomeLayout(listOf(Folder("1")))) { current, id ->
            current.addFolder(id.toString())
        }
        assertSame(full, full.addFolder("11"))
        assertEquals(HomeLayout((1..10).map { Folder(it.toString()) }), full)
    }

    @Test
    fun u3_2_appendsMovesAndRemovesFolders() {
        val start = HomeLayout(listOf(first, second))
        val added = start.addFolder("third")
        assertEquals(layout, added)
        val moved = added.moveFolder("first", 2)
        assertEquals(HomeLayout(listOf(second, third, first)), moved)
        assertEquals(layout, moved.moveFolder("first", 0))
        assertEquals(HomeLayout(listOf(first, third)), added.removeFolder("second", "first"))
        assertEquals(layout, added)
    }

    @Test
    fun u3_2_appendsMovesAndRemovesAppsInTheSelectedFolder() {
        val start = HomeLayout(listOf(first, Folder("second"), third))
        val added = start.addApp("second", a).addApp("second", b).addApp("second", c)
        assertEquals(layout, added)
        val moved = added.moveApp("second", a, 2)
        assertEquals(HomeLayout(listOf(first, Folder("second", listOf(b, c, a)), third)), moved)
        assertEquals(layout, moved.moveApp("second", a, 0))
        assertEquals(
            HomeLayout(listOf(first, Folder("second", listOf(b, c)), third)),
            added.removeApp("second", a),
        )
        assertEquals(layout, added)
    }

    @Test
    fun u3_2_refusesInvalidIndexesIdsAndTargets() {
        for (index in listOf(-1, 3)) {
            assertSame(layout, layout.moveFolder("first", index))
            assertSame(layout, layout.moveApp("second", a, index))
        }
        assertSame(layout, layout.addFolder("second"))
        assertSame(layout, layout.removeFolder("missing", "new"))
        assertSame(layout, layout.moveFolder("missing", 1))
        assertSame(layout, layout.addApp("missing", a))
        assertSame(layout, layout.removeApp("missing", a))
        assertSame(layout, layout.moveApp("missing", a, 0))
        assertSame(layout, layout.removeApp("first", b))
        assertSame(layout, layout.moveApp("first", b, 0))
        assertEquals(HomeLayout(listOf(first, second, third)), layout)
    }

    @Test
    fun u3_3_replacesLastFolderWithOneEmptyFolder() {
        val original = HomeLayout(listOf(second))
        assertSame(original, original.removeFolder("missing", "new"))
        assertEquals(HomeLayout(listOf(Folder("new"))), original.removeFolder("second", "new"))
    }
}
