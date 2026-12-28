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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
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
import com.digitaldetox.app.core.HomeLayout
import com.digitaldetox.app.core.MAX_APPS_PER_FOLDER
import com.digitaldetox.app.core.MAX_SHORTCUTS
import com.digitaldetox.app.core.addApp
import com.digitaldetox.app.core.addFolder
import com.digitaldetox.app.core.folderNumber
import com.digitaldetox.app.core.moveApp
import com.digitaldetox.app.core.moveFolder
import com.digitaldetox.app.core.reconcile
import com.digitaldetox.app.core.removeApp
import com.digitaldetox.app.core.removeFolder
import com.digitaldetox.app.core.setShortcut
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
        var showSeconds by rememberSaveable { mutableStateOf(false) }
        var shortcutMenu by rememberSaveable { mutableStateOf<Int?>(null) }
        var shortcutPicker by rememberSaveable { mutableStateOf<Int?>(null) }
        var query by rememberSaveable { mutableStateOf("") }
        var menuGeneration by rememberSaveable { mutableStateOf(0) }
        var listOpen by rememberSaveable { mutableStateOf(false) }
        var editing by rememberSaveable { mutableStateOf<String?>(null) }
        var confirming by rememberSaveable { mutableStateOf<String?>(null) }
        var returnId by rememberSaveable { mutableStateOf<String?>(null) }
        var numbering by rememberSaveable { mutableStateOf(emptyList<String>()) }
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
            shortcutPicker = null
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

        fun closeList() {
            listOpen = false
            editing = null
            confirming = null
            numbering = emptyList()
            returnId = null
        }

        fun finishList() {
            val index = folders.indexOfFirst { it.id == returnId }
            if (index >= 0) pages.requestScrollToPage(index)
            closeList()
        }

        DisposableEffect(screens, pages, focus, keyboard) {
            val listener = Consumer<Intent> { intent ->
                if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
                    closePicker()
                    shortcutMenu = null
                    closeList()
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

        BackHandler {
            when {
                confirming != null -> confirming = null
                shortcutMenu != null -> shortcutMenu = null
                picking || shortcutPicker != null -> closePicker()
                editing != null -> editing = null
                listOpen -> finishList()
                screens.currentPage != 0 -> screens.requestScrollToPage(0)
            }
        }

        @Composable
        fun AppList(picker: AppPicker? = null) {
            AllAppsScreen(
                apps = if (shortcutPicker != null && layout == null) null else apps,
                query = if (picker == null) query else pickerQuery,
                onQueryChange = { if (picker == null) query = it else pickerQuery = it },
                onLaunch = { repository.launch(it) },
                folders = folders,
                onAdd = { folderId, target -> save({ it.addApp(folderId, target) }) },
                onInfo = { repository.openAppInfo(it) },
                picker = picker,
            )
        }

        Box(Modifier.fillMaxSize()) {
            val slot = shortcutPicker
            if (slot != null) {
                val disabled = layout?.shortcuts.orEmpty().take(MAX_SHORTCUTS)
                    .filterIndexed { index, _ -> index != slot }.filterNotNull().toSet()
                AppList(
                    AppPicker(
                        title = getString(R.string.shortcut_picker_title, slot + 1),
                        closeLabel = getString(R.string.cancel),
                        disabled = disabled,
                        onPick = { target ->
                            save({ it.setShortcut(slot, target) }) { result ->
                                if (shortcutPicker == slot && result.shortcuts.getOrNull(slot) == target) {
                                    closePicker()
                                    screens.requestScrollToPage(0)
                                }
                            }
                        },
                        onClose = ::closePicker,
                    ),
                )
            } else if (!listOpen) {
                HorizontalPager(state = screens, modifier = Modifier.fillMaxSize()) { page ->
                    if (page == 0) {
                        HomeScreen(
                            layout = layout,
                            apps = apps,
                            folderPager = pages,
                            showSeconds = showSeconds,
                            visible = screens.currentPage == 0,
                            onToggleSeconds = { showSeconds = !showSeconds },
                            onPickShortcut = { shortcutPicker = it },
                            onShortcutMenu = { shortcutMenu = it },
                            modifier = Modifier.safeDrawingPadding(),
                            onEdit = {
                                returnId = it
                                listOpen = true
                            },
                            onLaunch = { repository.launch(it) },
                        )
                    } else {
                        key(menuGeneration) { AppList() }
                    }
                }
            } else if (layout != null) {
                val numbers = reconcile(numbering, folders)
                SideEffect { numbering = numbers }
                val state = rememberSaveableStateHolder()
                val folder = folders.find { it.id == editing }
                if (folder == null) {
                    state.SaveableStateProvider("list") {
                        FolderListScreen(
                            folders = folders,
                            numbering = numbers,
                            confirming = confirming,
                            onConfirmChange = { confirming = it },
                            onOpen = {
                                returnId = it
                                editing = it
                            },
                            onMove = { id, delta ->
                                save({ current ->
                                    val from = current.folders.indexOfFirst { it.id == id }
                                    current.moveFolder(id, from + delta)
                                })
                            },
                            onDelete = { id ->
                                var from = -1
                                save({ current ->
                                    from = current.folders.indexOfFirst { it.id == id }
                                    current.removeFolder(id, UUID.randomUUID().toString())
                                }) { result ->
                                    if (returnId == id && from >= 0) {
                                        returnId = result.folders[from.coerceAtMost(result.folders.lastIndex)].id
                                    }
                                }
                            },
                            onAdd = { save({ it.addFolder(UUID.randomUUID().toString()) }) },
                            onDone = ::finishList,
                        )
                    }
                } else {
                    val id = folder.id
                    val number = numbers.folderNumber(id)
                    if (picking) {
                        AppList(folderPicker(folder, number, onPick = { target ->
                            save({ it.addApp(id, target) }) { result ->
                                val count = result.folders.find { it.id == id }?.items?.size
                                if (editing == id && picking && count == MAX_APPS_PER_FOLDER) closePicker()
                            }
                        }, onClose = ::closePicker))
                    } else state.SaveableStateProvider("folder:$id") {
                        FolderEditScreen(
                            folder = folder,
                            number = number,
                            apps = apps,
                            onMoveApp = { target, delta ->
                                save({ current ->
                                    val from = current.folders.find { it.id == id }?.items?.indexOf(target)
                                    if (from == null) current else current.moveApp(id, target, from + delta)
                                })
                            },
                            onRemoveApp = { target -> save({ it.removeApp(id, target) }) },
                            onPick = { picking = true },
                            onDone = { editing = null },
                        )
                    }
                }
            }
            shortcutMenu?.let { position ->
                ShortcutMenu(
                    onChange = {
                        shortcutMenu = null
                        shortcutPicker = position
                    },
                    onClear = {
                        shortcutMenu = null
                        save({ it.setShortcut(position, null) })
                    },
                    onDismiss = { shortcutMenu = null },
                )
            }
            SnackbarHost(messages, modifier = Modifier.align(Alignment.BottomCenter).safeDrawingPadding())
        }
    }

    override fun onResume() {
        super.onResume()
        repository.refresh()
    }
}
