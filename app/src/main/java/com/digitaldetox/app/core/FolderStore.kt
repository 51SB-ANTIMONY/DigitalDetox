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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.retry
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

class FolderStore(private val dataStore: DataStore<HomeLayout>) {
    val layout: Flow<HomeLayout> = dataStore.data.retry { cause ->
        if (cause !is IOException) return@retry false
        delay(500)
        true
    }

    suspend fun update(change: (HomeLayout) -> HomeLayout) {
        dataStore.updateData { change(it) }
    }
}

internal fun createHomeLayoutDataStore(file: File, scope: CoroutineScope): DataStore<HomeLayout> =
    DataStoreFactory.create(
        serializer = HomeLayoutSerializer,
        corruptionHandler = ReplaceFileCorruptionHandler { HomeLayoutSerializer.defaultValue },
        scope = scope,
        produceFile = { file },
    )

// 첫 저장 전 기본값을 다시 읽어도 편집 중인 폴더를 같은 ID로 찾을 수 있어야 한다.
private const val DEFAULT_FOLDER_ID = "default"

private object HomeLayoutSerializer : Serializer<HomeLayout> {
    private val json = Json { ignoreUnknownKeys = true }
    override val defaultValue = HomeLayout(listOf(Folder(DEFAULT_FOLDER_ID)))

    override suspend fun readFrom(input: InputStream): HomeLayout {
        val bytes = input.readBytes()
        val layout = try {
            json.decodeFromString<HomeLayout>(bytes.decodeToString(throwOnInvalidSequence = true))
        } catch (e: CharacterCodingException) {
            throw CorruptionException("홈 배치 파일의 인코딩이 잘못되었습니다.", e)
        } catch (e: SerializationException) {
            throw CorruptionException("홈 배치 파일의 형식이 잘못되었습니다.", e)
        }
        if (layout.folders.isEmpty()) throw CorruptionException("폴더가 없습니다.")
        return layout
    }

    override suspend fun writeTo(t: HomeLayout, output: OutputStream) {
        output.write(json.encodeToString(t).encodeToByteArray())
    }
}
