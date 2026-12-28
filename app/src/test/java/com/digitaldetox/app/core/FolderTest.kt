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
    fun v4_numbersFollowIdsUntilListCloses() {
        val initial = reconcile(emptyList(), layout.folders)
        val moved = layout.moveFolder(second.id, 0).folders
        val held = reconcile(initial, moved)
        assertEquals(listOf(2, 1, 3), moved.map { held.folderNumber(it.id) })
        assertEquals(listOf(1, 2, 3), moved.map { reconcile(emptyList(), moved).folderNumber(it.id) })
    }

    @Test
    fun v4_onlyTrailingNumbersAreReused() {
        val initial = reconcile(emptyList(), layout.folders)
        val gap = reconcile(initial, listOf(first, third))
        assertEquals(initial, gap)
        val added = reconcile(gap, listOf(third, first, Folder("new")))
        assertEquals(4, added.folderNumber("new"))
        assertEquals(listOf("first", "next"), reconcile(added, listOf(first, Folder("next"))))
        assertEquals(listOf("replacement"), reconcile(added, listOf(Folder("replacement"))))
    }

    @Test
    fun v1_1_acceptsTenAppsAndRefusesEleventh() {
        val targets = List(11) { LaunchTarget(AppId("app.$it", 0L), "Main") }
        val full = targets.take(10).fold(HomeLayout(listOf(third))) { current, target ->
            current.addApp("third", target)
        }
        assertSame(full, full.addApp("third", targets.last()))
        assertEquals(HomeLayout(listOf(Folder("third", targets.take(10)))), full)
    }

    @Test
    fun v1_4_setsReplacesAndClearsOnlyValidUniqueSlots() {
        val filled = layout.setShortcut(3, a).setShortcut(0, b)
        assertEquals(listOf(b, null, null, a), filled.shortcuts)
        assertSame(filled, filled.setShortcut(-1, c))
        assertSame(filled, filled.setShortcut(4, null))
        assertSame(filled, filled.setShortcut(1, a.copy()))
        val replaced = filled.setShortcut(3, c)
        assertEquals(listOf(b, null, null, c), replaced.shortcuts)
        assertEquals(listOf(b, null, null, null), replaced.setShortcut(3, null).shortcuts)
        val short = layout.copy(shortcuts = listOf(a))
        assertEquals(listOf(a, null, null, null), short.setShortcut(0, a).shortcuts)
        val long = filled.copy(shortcuts = filled.shortcuts + c)
        assertEquals(replaced, long.setShortcut(3, c))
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
