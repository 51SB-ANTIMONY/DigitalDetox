package com.digitaldetox.app.core

import androidx.datastore.core.DataStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetStoreRaceTest {
    @Test
    fun collectorStartedDuringWriteReceivesCommittedLayout() = runTest {
        val writing = CompletableDeferred<Unit>()
        val reading = CompletableDeferred<Unit>()
        val initial = WidgetLayout()
        val saved = initial.addWidget(PlacedWidget(1, CellRect(0, 0, 1, 1)))
        val store = WidgetStore(object : DataStore<WidgetLayout> {
            private var value = initial

            override val data = flow {
                emit(value)
                reading.complete(Unit)
                // 쓰기 중 시작된 수집기가 변경 알림을 놓친 경우
                awaitCancellation()
            }

            override suspend fun updateData(transform: suspend (WidgetLayout) -> WidgetLayout): WidgetLayout {
                val next = transform(value)
                writing.complete(Unit)
                reading.await()
                value = next
                return next
            }
        })
        launch { store.update { saved } }
        writing.await()
        assertEquals(listOf(initial, saved), store.layout.take(2).toList())
    }
}
