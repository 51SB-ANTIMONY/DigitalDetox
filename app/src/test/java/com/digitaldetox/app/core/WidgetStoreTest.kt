package com.digitaldetox.app.core

import androidx.datastore.core.DataStore
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WidgetStoreTest {
    @get:Rule
    val directory = TemporaryFolder()

    private val file get() = File(directory.root, "widget_layout.json")
    private val first = PlacedWidget(12, CellRect(0, 0, 2, 2))
    private val second = PlacedWidget(5, CellRect(2, 1, 3, 5))
    private val saved = WidgetLayout(listOf(first, second))

    private suspend fun withStore(block: suspend (WidgetStore) -> Unit) {
        val job = SupervisorJob()
        val scope = CoroutineScope(job + Dispatchers.IO)
        try {
            block(WidgetStore(createWidgetLayoutDataStore(file, scope)))
        } finally {
            job.cancelAndJoin()
        }
    }

    private suspend fun checkRecovery() {
        withStore { store ->
            assertEquals(WidgetLayout(), store.layout.first())
            store.update { it.addWidget(first).addWidget(second) }
        }
        withStore { store -> assertEquals(saved, store.layout.first()) }
    }

    @Test
    fun u1_9_missingFileStartsEmptyAndPreservesOrderOnReopen() = runTest {
        checkRecovery()
    }

    @Test
    fun u1_9_emptyFileAllowsLaterSaves() = runTest {
        file.writeText("")
        checkRecovery()
    }

    @Test
    fun u1_9_recoversFromMalformedJsonWrongShapeAndInvalidEncoding() = runTest {
        for (text in listOf("""{"widgets":[""", """{"widgets":[{"id":12}]}""")) {
            file.writeText(text)
            checkRecovery()
        }
        file.writeBytes(byteArrayOf(-1))
        checkRecovery()
    }

    @Test
    fun u1_9_ignoresUnknownKeysAtEveryLevel() = runTest {
        file.writeText(
            """
            {"version":2,"widgets":[
              {"id":12,"extra":true,"rect":{"col":0,"row":0,"cols":2,"rows":2,"other":0}}
            ]}
            """.trimIndent(),
        )
        withStore { store -> assertEquals(WidgetLayout(listOf(first)), store.layout.first()) }
    }

    @Test
    fun u1_9_retriesReadAfterIOException() = runTest {
        var reads = 0
        val store = WidgetStore(object : DataStore<WidgetLayout> {
            override val data = flow {
                if (++reads == 1) throw IOException()
                emit(saved)
            }

            override suspend fun updateData(transform: suspend (WidgetLayout) -> WidgetLayout): WidgetLayout =
                error("Unexpected write")
        })
        assertEquals(saved, store.layout.first())
        assertEquals(2, reads)
    }

    @Test
    fun u1_10_keepsFirstValidEntriesInFileOrder() = runTest {
        val widgets = listOf(
            first,
            PlacedWidget(2, CellRect(1, 1, 2, 2)),
            PlacedWidget(3, CellRect(1, 2, Int.MAX_VALUE, 1)),
            PlacedWidget(4, CellRect(4, 5, 1, 2)),
            first.copy(rect = second.rect),
            second,
        )
        file.writeText(Json.encodeToString(WidgetLayout(widgets)))
        withStore { store -> assertEquals(saved, store.layout.first()) }
    }

    @Test
    fun u1_11_widgetRecoveryLeavesHomeFileByteForByteIntact() = runTest {
        val home = File(directory.root, "home_layout.json")
        val original = """{ "folders": [ {"id":"saved"} ], "shortcuts": [null] }""".encodeToByteArray()
        home.writeBytes(original)
        file.writeText("{")
        checkRecovery()
        assertArrayEquals(original, home.readBytes())
    }
}
