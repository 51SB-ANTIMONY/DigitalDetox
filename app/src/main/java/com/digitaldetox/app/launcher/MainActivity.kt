package com.digitaldetox.app.launcher

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.util.SizeF
import android.widget.FrameLayout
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
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.util.Consumer
import androidx.core.view.descendants
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.digitaldetox.app.DetoxApp
import com.digitaldetox.app.R
import com.digitaldetox.app.core.Cell
import com.digitaldetox.app.core.CellRect
import com.digitaldetox.app.core.HomeLayout
import com.digitaldetox.app.core.MAX_APPS_PER_FOLDER
import com.digitaldetox.app.core.MAX_SHORTCUTS
import com.digitaldetox.app.core.PlacedWidget
import com.digitaldetox.app.core.WIDGET_COLUMNS
import com.digitaldetox.app.core.WidgetLayout
import com.digitaldetox.app.core.addApp
import com.digitaldetox.app.core.addFolder
import com.digitaldetox.app.core.addWidget
import com.digitaldetox.app.core.folderNumber
import com.digitaldetox.app.core.moveApp
import com.digitaldetox.app.core.moveFolder
import com.digitaldetox.app.core.orphanIds
import com.digitaldetox.app.core.placeWidget
import com.digitaldetox.app.core.reconcile
import com.digitaldetox.app.core.removeApp
import com.digitaldetox.app.core.removeFolder
import com.digitaldetox.app.core.removeWidget
import com.digitaldetox.app.core.retainWidgets
import com.digitaldetox.app.core.setShortcut
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val WIDGET_PAGE = 0
private const val HOME_PAGE = 1
private const val APPS_PAGE = 2

class MainActivity : ComponentActivity() {
    private val repository get() = (application as DetoxApp).appRepository

    private val widgetStore get() = (application as DetoxApp).widgetStore
    private lateinit var host: WidgetHost
    internal lateinit var adder: WidgetAdder
        private set
    private var providersVersion by mutableStateOf(0)
    private val messages = SnackbarHostState()
    private var widgetAdded by mutableStateOf(false)

    private fun message(id: Int) {
        lifecycleScope.launch {
            val text = getString(id)
            val current = messages.currentSnackbarData
            if (id == R.string.widget_no_room && current?.visuals?.message == text) current.dismiss()
            messages.showSnackbar(text)
        }
    }

    private suspend fun changeWidgets(change: (WidgetLayout) -> WidgetLayout): Boolean {
        var changed = false
        widgetStore.update { current ->
            change(current).also { changed = it != current }
        }
        return changed
    }

    private suspend fun commitWidget(widget: PlacedWidget): Boolean {
        val saved = try {
            changeWidgets { it.addWidget(widget) }
        } catch (_: IOException) {
            message(R.string.save_failed)
            return false
        }
        if (saved) widgetAdded = true else message(R.string.widget_no_room)
        return saved
    }

    private suspend fun place(id: Int, rect: CellRect) {
        var saved = false
        lifecycleScope.launch {
            try {
                saved = changeWidgets { it.placeWidget(id, rect) }
            } catch (_: IOException) {
                message(R.string.save_failed)
            }
        }.join()
        if (!saved) throw CancellationException("위젯 배치가 바뀌지 않았습니다.")
    }

    private fun deleteWidget(id: Int) {
        lifecycleScope.launch {
            try {
                if (changeWidgets { it.removeWidget(id) }) host.delete(id)
            } catch (_: IOException) {
                message(R.string.save_failed)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        host = WidgetHost(this, onRemoved = { id ->
            adder.onRemoved(id)
            lifecycleScope.launch {
                try {
                    widgetStore.update { it.removeWidget(id) }
                } catch (_: IOException) {
                    message(R.string.save_failed)
                }
            }
        }, onProvidersChanged = { providersVersion++ })
        adder = WidgetAdder(this, host, savedInstanceState, ::commitWidget) { message(R.string.widget_failed) }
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
        val screens = rememberPagerState(initialPage = HOME_PAGE) { 3 }
        val widgetLayout by widgetStore.layout.collectAsStateWithLifecycle(initialValue = null)
        var pickingCell by rememberSaveable { mutableStateOf<Int?>(null) }
        var editingWidget by rememberSaveable { mutableStateOf<Int?>(null) }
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
        var choices by remember { mutableStateOf<List<WidgetChoice>?>(null) }
        LaunchedEffect(pickingCell, providersVersion) {
            choices = if (pickingCell == null) null else loadWidgetChoices(applicationContext)
        }
        LaunchedEffect(widgetAdded) {
            if (widgetAdded) {
                pickingCell = null
                widgetAdded = false
            }
        }

        fun clearWidgetSelection() {
            adder.cancelWaiting()
            pickingCell = null
            editingWidget = null
        }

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
                    clearWidgetSelection()
                    query = ""
                    menuGeneration++
                    screens.requestScrollToPage(HOME_PAGE)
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
            if (screens.currentPage != APPS_PAGE) dismissSearch()
        }
        LaunchedEffect(widgetLayout, editingWidget) {
            if (widgetLayout?.widgets?.none { it.id == editingWidget } == true) editingWidget = null
        }

        BackHandler {
            when {
                confirming != null -> confirming = null
                shortcutMenu != null -> shortcutMenu = null
                picking || shortcutPicker != null -> closePicker()
                editing != null -> editing = null
                listOpen -> finishList()
                pickingCell != null || editingWidget != null -> clearWidgetSelection()
                screens.currentPage != HOME_PAGE -> screens.requestScrollToPage(HOME_PAGE)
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
                                    screens.requestScrollToPage(HOME_PAGE)
                                }
                            }
                        },
                        onClose = ::closePicker,
                    ),
                )
            } else if (!listOpen) {
                HorizontalPager(
                    state = screens,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 0,
                    userScrollEnabled = pickingCell == null && editingWidget == null,
                ) { page ->
                    when (page) {
                        WIDGET_PAGE -> {
                            val visible by remember(screens) {
                                derivedStateOf { screens.layoutInfo.visiblePagesInfo.any { it.index == WIDGET_PAGE } }
                            }
                            val sizes = remember(widgetLayout, providersVersion) {
                                widgetLayout?.widgets.orEmpty().associate { it.id to host.info(it.id)?.sizing() }
                            }
                            WidgetScreen(
                                layout = widgetLayout,
                                choices = choices,
                                picking = pickingCell?.let { Cell(it % WIDGET_COLUMNS, it / WIDGET_COLUMNS) },
                                editing = editingWidget,
                                onPickingChange = { cell ->
                                    if (cell == null) clearWidgetSelection()
                                    else pickingCell = cell.row * WIDGET_COLUMNS + cell.col
                                },
                                onEditingChange = { editingWidget = it },
                                onAdd = { choice, rect -> adder.start(choice.info, rect) },
                                onNoRoom = { message(R.string.widget_no_room) },
                                onPlace = { id, rect ->
                                    if (editingWidget == id) place(id, rect)
                                },
                                onRemove = ::deleteWidget,
                                sizingOf = { sizes[it] },
                                content = { HostedWidget(it.id, visible) },
                            )
                        }
                        HOME_PAGE -> HomeScreen(
                            layout = layout,
                            apps = apps,
                            folderPager = pages,
                            showSeconds = showSeconds,
                            visible = screens.currentPage == HOME_PAGE,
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
                        APPS_PAGE -> key(menuGeneration) { AppList() }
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
                            onDone = { finishList() },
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

    @Composable
    private fun HostedWidget(id: Int, visible: Boolean) {
        AndroidView(
            factory = { context ->
                FrameLayout(context).apply {
                    val widget = host.view(id) ?: return@apply
                    addView(widget, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
                    addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
                        val density = resources.displayMetrics.density
                        host.resize(id, SizeF((r - l) / density, (b - t) / density))
                    }
                }
            },
            update = { frame ->
                // 화면 밖에서 바뀐 RemoteViews의 자식까지 다시 측정한다.
                if (visible && frame.tag != true) {
                    frame.descendants.forEach { it.forceLayout() }
                    frame.requestLayout()
                }
                frame.tag = visible
            },
            onRelease = { it.removeAllViews() },
        )
    }

    override fun onStart() {
        super.onStart()
        host.start()
        lifecycleScope.launch {
            try {
                val ids = host.ids()
                val pendingId = adder.pending?.id
                lateinit var retained: WidgetLayout
                widgetStore.update { current ->
                    // 저장을 기다리는 동안 추가된 위젯도 남긴다.
                    current.retainWidgets(host.ids()).also { retained = it }
                }
                for (id in retained.orphanIds(ids, pendingId)) host.delete(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("WidgetHost", "위젯 배치를 동기화하지 못했습니다.", e)
            }
        }
    }

    override fun onStop() {
        host.stop()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        adder.saveState(outState)
    }

    override fun onDestroy() {
        if (isFinishing) adder.cancelWaiting()
        super.onDestroy()
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        adder.onActivityResult(requestCode, resultCode)
    }

    override fun onResume() {
        super.onResume()
        providersVersion++
        repository.refresh()
    }
}
