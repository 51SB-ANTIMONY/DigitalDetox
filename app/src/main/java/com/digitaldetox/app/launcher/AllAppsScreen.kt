package com.digitaldetox.app.launcher

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.digitaldetox.app.R
import com.digitaldetox.app.core.AppEntry
import com.digitaldetox.app.core.Folder
import com.digitaldetox.app.core.LaunchTarget
import com.digitaldetox.app.core.MAX_APPS_PER_FOLDER
import com.digitaldetox.app.core.searchApps

class AppPicker(
    val title: String,
    val closeLabel: String,
    val disabled: Set<LaunchTarget>,
    val onPick: (LaunchTarget) -> Unit,
    val onClose: () -> Unit,
)

@Composable
internal fun folderPicker(
    folder: Folder,
    number: Int,
    onPick: (LaunchTarget) -> Unit,
    onClose: () -> Unit,
) = AppPicker(
    title = stringResource(R.string.picker_title, number, folder.items.size, MAX_APPS_PER_FOLDER),
    closeLabel = stringResource(R.string.done),
    disabled = folder.items.toSet(),
    onPick = onPick,
    onClose = onClose,
)

@Composable
fun AllAppsScreen(
    apps: List<AppEntry>?,
    query: String,
    onQueryChange: (String) -> Unit,
    onLaunch: (LaunchTarget) -> Unit,
    folders: List<Folder>,
    onAdd: (String, LaunchTarget) -> Unit,
    onInfo: (LaunchTarget) -> Unit,
    picker: AppPicker? = null,
) {
    val focus = LocalFocusManager.current
    var menuKey by rememberSaveable { mutableStateOf<String?>(null) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
        if (picker != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(picker.title, modifier = Modifier.weight(1f))
                TextButton(onClick = picker.onClose, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(picker.closeLabel)
                }
            }
        }
        val style = MaterialTheme.typography.bodyLarge
        // 한글 대체 글꼴을 쓸 때도 입력란 높이가 바뀌지 않게 여유를 둔다.
        val fieldHeight = with(LocalDensity.current) { style.lineHeight.toDp() * 1.4f + 32.dp }
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .heightIn(min = fieldHeight),
            placeholder = { Text(stringResource(R.string.search)) },
            singleLine = true,
            textStyle = style,
        )
        val results = remember(apps, query) { searchApps(apps.orEmpty(), query) }
        // 검색어가 바뀌면 목록의 스크롤 위치도 새로 시작한다.
        key(query) {
            LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                items(results, key = { it.target.itemKey() }) { entry ->
                    val enabled = picker == null || entry.target !in picker.disabled
                    val openMenu: (() -> Unit)? = if (picker == null) {
                        {
                            focus.clearFocus(force = true)
                            choosing = false
                            menuKey = entry.target.itemKey()
                        }
                    } else null
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                enabled = enabled,
                                onLongClick = openMenu,
                            ) {
                                (picker?.onPick ?: onLaunch)(entry.target)
                            }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = entry.label,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f),
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
    if (menuKey != null && picker == null) {
        val entry = apps?.find { it.target.itemKey() == menuKey } ?: return
        LauncherDialog(onDismiss = {
            if (choosing) choosing = false else menuKey = null
        }) {
            Text(entry.label)
            val button = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            if (!choosing) {
                TextButton(onClick = { choosing = true }, modifier = button) {
                    Text(stringResource(R.string.choose_folder))
                }
                TextButton(onClick = {
                    menuKey = null
                    onInfo(entry.target)
                }, modifier = button) {
                    Text(stringResource(R.string.app_info))
                }
            } else {
                folders.forEachIndexed { index, folder ->
                    val reason = when {
                        entry.target in folder.items -> stringResource(R.string.already_added)
                        folder.items.size >= MAX_APPS_PER_FOLDER -> stringResource(R.string.folder_full)
                        else -> null
                    }
                    TextButton(
                        onClick = {
                            menuKey = null
                            onAdd(folder.id, entry.target)
                        },
                        enabled = reason == null,
                        modifier = button,
                    ) {
                        val title = stringResource(
                            R.string.folder_count, index + 1, folder.items.size, MAX_APPS_PER_FOLDER,
                        )
                        Text(if (reason == null) title else stringResource(R.string.folder_reason, title, reason))
                    }
                }
            }
        }
    }
}

private fun LaunchTarget.itemKey() = "${app.userSerial}:${app.packageName}/$activity"
