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
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FolderStoreTest {
    @get:Rule
    val directory = TemporaryFolder()

    private val file get() = File(directory.root, "home_layout.json")
    private val target = LaunchTarget(AppId("app.z", 4_294_967_297L), "Main")

    private suspend fun withStore(block: suspend (FolderStore) -> Unit) {
        val job = SupervisorJob()
        val scope = CoroutineScope(job + Dispatchers.IO)
        try {
            block(FolderStore(createHomeLayoutDataStore(file, scope)))
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test
    fun u3_4_preservesFolderOrderAppOrderAndUserSerialAfterReopening() = runTest {
        val other = LaunchTarget(AppId("app.a", 0L), "Other")
        val expected = HomeLayout(listOf(Folder("z", listOf(target, other)), Folder("a", listOf(other))))
        withStore { store -> store.update { expected } }
        withStore { store -> assertEquals(expected, store.layout.first()) }
    }

    @Test
    fun u3_4_readsKnownFieldsDespiteUnknownKeys() = runTest {
        file.writeText("""{"folders":[{"id":"saved","extra":true}],"version":2}""")
        withStore { store ->
            assertEquals(HomeLayout(listOf(Folder("saved"))), store.layout.first())
        }
    }

    private suspend fun checkRecovery(contents: String?) {
        lateinit var initial: HomeLayout
        withStore { store -> initial = store.layout.first() }
        val id = initial.folders.single().id
        assertEquals(HomeLayout(listOf(Folder(id))), initial)

        if (contents != null) file.writeText(contents)
        val expected = HomeLayout(listOf(Folder(id, listOf(target))))
        withStore { store ->
            assertEquals(initial, store.layout.first())
            if (contents != null) {
                assertEquals(initial, Json.decodeFromString<HomeLayout>(file.readText()))
            }
            store.update { it.addApp(id, target) }
            assertEquals(expected, store.layout.first())
        }
        withStore { store -> assertEquals(expected, store.layout.first()) }
    }

    @Test
    fun u3_5_missingFileKeepsTheSameFolderIdUntilFirstSave() = runTest {
        checkRecovery(null)
    }

    @Test
    fun u3_5_recoversFromInvalidJson() = runTest {
        checkRecovery("""{"folders":[""")
    }

    @Test
    fun u3_5_recoversFromWrongShape() = runTest {
        checkRecovery("""{"folders":[{"items":[]}]}""")
    }

    @Test
    fun u3_5_recoversFromEmptyFile() = runTest {
        checkRecovery("")
    }

    @Test
    fun u3_5_recoversFromZeroFolders() = runTest {
        checkRecovery("""{"folders":[]}""")
    }

    @Test
    fun u4_retriesReadAfterIOExceptionWithoutWriting() = runTest {
        val saved = HomeLayout(listOf(Folder("saved", listOf(target))))
        var reads = 0
        var writes = 0
        val store = FolderStore(object : DataStore<HomeLayout> {
            override val data = flow {
                if (++reads == 1) throw IOException()
                emit(saved)
            }

            override suspend fun updateData(transform: suspend (HomeLayout) -> HomeLayout): HomeLayout {
                writes++
                return transform(saved)
            }
        })

        assertEquals(saved, store.layout.first())
        assertEquals(2, reads)
        assertEquals(0, writes)
    }
}
