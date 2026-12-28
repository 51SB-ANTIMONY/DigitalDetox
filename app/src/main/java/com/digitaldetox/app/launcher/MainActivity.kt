package com.digitaldetox.app.launcher

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.core.util.Consumer
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.digitaldetox.app.DetoxApp
import com.digitaldetox.app.R
import com.digitaldetox.app.core.Folder
import com.digitaldetox.app.core.HomeLayout
import com.digitaldetox.app.core.MAX_APPS_PER_FOLDER
import com.digitaldetox.app.core.addApp
import com.digitaldetox.app.core.addFolder
import com.digitaldetox.app.core.moveApp
import com.digitaldetox.app.core.moveFolder
import com.digitaldetox.app.core.removeApp
import com.digitaldetox.app.core.removeFolder
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val repository get() = (application as DetoxApp).appRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val transparentBars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = transparentBars, navigationBarStyle = transparentBars)
        setContent {
            DetoxTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Launcher()
                }
            }
        }
    }

    @Composable
    private fun Launcher() {
        val apps by repository.apps.collectAsStateWithLifecycle()
        val store = (application as DetoxApp).folderStore
        val layout by store.layout.collectAsStateWithLifecycle(initialValue = null)
        val folders = layout?.folders.orEmpty()
        val screens = rememberPagerState { 2 }
        val pages = rememberPagerState { folders.size }
        var query by rememberSaveable { mutableStateOf("") }
        var menuGeneration by rememberSaveable { mutableStateOf(0) }
        var editing by rememberSaveable { mutableStateOf<String?>(null) }
        var confirming by rememberSaveable { mutableStateOf(false) }
        var picking by rememberSaveable { mutableStateOf(false) }
        var pickerQuery by rememberSaveable { mutableStateOf("") }
        val focus = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current
        val messages = remember { SnackbarHostState() }

        fun dismissSearch() {
            focus.clearFocus(force = true)
            keyboard?.hide()
        }

        fun closePicker() {
            dismissSearch()
            picking = false
            pickerQuery = ""
        }

        fun save(change: (HomeLayout) -> HomeLayout, saved: (HomeLayout) -> Unit = {}) {
            lifecycleScope.launch {
                lateinit var result: HomeLayout
                try {
                    store.update { current -> change(current).also { result = it } }
                } catch (_: IOException) {
                    messages.showSnackbar(getString(R.string.save_failed))
                    return@launch
                }
                saved(result)
            }
        }

        DisposableEffect(screens, pages, focus, keyboard) {
            val listener = Consumer<Intent> { intent ->
                if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
                    closePicker()
                    editing = null
                    confirming = false
                    query = ""
                    menuGeneration++
                    screens.requestScrollToPage(0)
                    pages.requestScrollToPage(0)
                }
            }
            addOnNewIntentListener(listener)
            onDispose { removeOnNewIntentListener(listener) }
        }
        LifecycleResumeEffect(Unit) {
            onPauseOrDispose { dismissSearch() }
        }
        LaunchedEffect(screens.currentPage) {
            if (screens.currentPage == 0) dismissSearch()
        }

        val id = editing
        val index = folders.indexOfFirst { it.id == id }
        fun finishEditing() {
            if (index >= 0) pages.requestScrollToPage(index)
            editing = null
        }

        BackHandler {
            when {
                confirming -> confirming = false
                picking -> closePicker()
                id != null -> finishEditing()
                screens.currentPage != 0 -> screens.requestScrollToPage(0)
            }
        }

        @Composable
        fun AppList(destination: Folder? = null) {
            AllAppsScreen(
                apps = apps,
                query = if (destination == null) query else pickerQuery,
                onQueryChange = { if (destination == null) query = it else pickerQuery = it },
                onLaunch = { repository.launch(it) },
                folders = folders,
                onAdd = { folderId, target ->
                    save({ it.addApp(folderId, target) }) { result ->
                        if (destination != null && editing == folderId && picking) {
                            val count = result.folders.find { it.id == folderId }?.items?.size
                            if (count == MAX_APPS_PER_FOLDER) closePicker()
                        }
                    }
                },
                onInfo = { repository.openAppInfo(it) },
                picking = destination,
                onDone = ::closePicker,
            )
        }

        Box(Modifier.fillMaxSize()) {
            if (id == null) {
                HorizontalPager(state = screens, modifier = Modifier.fillMaxSize()) { page ->
                    if (page == 0) {
                        HomeScreen(
                            folders = folders,
                            apps = apps,
                            folderPager = pages,
                            onEdit = { editing = it },
                            onLaunch = { repository.launch(it) },
                        )
                    } else {
                        key(menuGeneration) { AppList() }
                    }
                }
            } else if (index >= 0) {
                // 저장 직후 새 ID가 목록에 반영될 때까지 편집 상태를 유지한다.
                val folder = folders[index]
                if (picking) {
                    AppList(folder)
                } else key(id) {
                    FolderEditScreen(
                        folder = folder,
                        index = index,
                        folderCount = folders.size,
                        apps = apps,
                        confirming = confirming,
                        onConfirmChange = { confirming = it },
                        onMoveApp = { target, delta ->
                            save({ current ->
                                val from = current.folders.find { it.id == id }?.items?.indexOf(target)
                                if (from == null) current else current.moveApp(id, target, from + delta)
                            })
                        },
                        onRemoveApp = { target -> save({ it.removeApp(id, target) }) },
                        onPick = { picking = true },
                        onAddFolder = {
                            val newId = UUID.randomUUID().toString()
                            save({ it.addFolder(newId) }) { result ->
                                if (editing == id && result.folders.any { it.id == newId }) editing = newId
                            }
                        },
                        onMoveFolder = { delta ->
                            save({ current ->
                                val from = current.folders.indexOfFirst { it.id == id }
                                current.moveFolder(id, from + delta)
                            })
                        },
                        onDelete = {
                            var nextId: String? = null
                            save({ current ->
                                val from = current.folders.indexOfFirst { it.id == id }
                                val updated = current.removeFolder(id, UUID.randomUUID().toString())
                                val next = from.coerceAtMost(updated.folders.lastIndex)
                                nextId = updated.folders.getOrNull(next)?.id
                                updated
                            }) {
                                if (editing == id && nextId != null) editing = nextId
                            }
                        },
                        onDone = ::finishEditing,
                    )
                }
            }
            SnackbarHost(messages, modifier = Modifier.align(Alignment.BottomCenter).safeDrawingPadding())
        }
    }

    override fun onResume() {
        super.onResume()
        repository.refresh()
    }
}
