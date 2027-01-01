package com.digitaldetox.app.core

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.CharacterCodingException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.retry
import kotlinx.coroutines.flow.update
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

class WidgetStore(private val dataStore: DataStore<WidgetLayout>) {
    // DataStore 1.2.1은 쓰는 도중 수집을 시작하면 이전 값에서 멈출 수 있다.
    private val writes = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val layout: Flow<WidgetLayout> = writes.flatMapLatest { dataStore.data }.retry { cause ->
        if (cause !is IOException) return@retry false
        delay(500)
        true
    }

    suspend fun update(change: (WidgetLayout) -> WidgetLayout) {
        try {
            dataStore.updateData { change(it) }
        } finally {
            writes.update { it + 1 }
        }
    }
}

internal fun createWidgetLayoutDataStore(file: File, scope: CoroutineScope): DataStore<WidgetLayout> =
    DataStoreFactory.create(
        serializer = WidgetLayoutSerializer,
        corruptionHandler = ReplaceFileCorruptionHandler { WidgetLayoutSerializer.defaultValue },
        scope = scope,
        produceFile = { file },
    )

private object WidgetLayoutSerializer : Serializer<WidgetLayout> {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    override val defaultValue = WidgetLayout()

    override suspend fun readFrom(input: InputStream): WidgetLayout {
        val bytes = input.readBytes()
        val layout = try {
            json.decodeFromString<WidgetLayout>(bytes.decodeToString(throwOnInvalidSequence = true))
        } catch (e: CharacterCodingException) {
            throw CorruptionException("위젯 배치 파일의 인코딩이 잘못되었습니다.", e)
        } catch (e: SerializationException) {
            throw CorruptionException("위젯 배치 파일의 형식이 잘못되었습니다.", e)
        }
        return layout.sanitized()
    }

    override suspend fun writeTo(t: WidgetLayout, output: OutputStream) {
        output.write(json.encodeToString(t).encodeToByteArray())
    }
}
