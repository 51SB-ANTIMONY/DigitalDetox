package com.digitaldetox.app.launcher

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.digitaldetox.app.R
import com.digitaldetox.app.core.AppEntry
import com.digitaldetox.app.core.Folder
import com.digitaldetox.app.core.LaunchTarget
import com.digitaldetox.app.core.MAX_APPS_PER_FOLDER
import com.digitaldetox.app.core.MAX_FOLDERS

@Composable
fun FolderEditScreen(
    folder: Folder,
    index: Int,
    folderCount: Int,
    apps: List<AppEntry>?,
    confirming: Boolean,
    onConfirmChange: (Boolean) -> Unit,
    onMoveApp: (LaunchTarget, Int) -> Unit,
    onRemoveApp: (LaunchTarget) -> Unit,
    onPick: () -> Unit,
    onAddFolder: () -> Unit,
    onMoveFolder: (Int) -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding()
            .verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.folder_title, index + 1))
        folder.items.forEachIndexed { position, target ->
            val entry = apps?.find { it.target == target }
            val name = when {
                entry != null -> entry.label
                apps == null -> target.app.packageName
                else -> stringResource(R.string.missing_app, target.app.packageName)
            }
            Text(name, modifier = Modifier.padding(top = 12.dp))
            Row(Modifier.fillMaxWidth()) {
                EditButton(R.string.move_up, Modifier.weight(1f), position > 0) { onMoveApp(target, -1) }
                EditButton(R.string.move_down, Modifier.weight(1f), position < folder.items.lastIndex) {
                    onMoveApp(target, 1)
                }
                EditButton(R.string.remove_app, Modifier.weight(1f)) { onRemoveApp(target) }
            }
        }
        EditButton(R.string.pick_apps, enabled = folder.items.size < MAX_APPS_PER_FOLDER, action = onPick)
        EditButton(R.string.add_folder, enabled = folderCount < MAX_FOLDERS, action = onAddFolder)
        Row(Modifier.fillMaxWidth()) {
            EditButton(R.string.folder_up, Modifier.weight(1f), index > 0) { onMoveFolder(-1) }
            EditButton(R.string.folder_down, Modifier.weight(1f), index < folderCount - 1) { onMoveFolder(1) }
        }
        EditButton(R.string.delete_folder) {
            if (folder.items.isEmpty()) onDelete() else onConfirmChange(true)
        }
        EditButton(R.string.done, action = onDone)
    }
    if (confirming) {
        LauncherDialog(onDismiss = { onConfirmChange(false) }) {
            Text(stringResource(R.string.confirm_delete))
            EditButton(R.string.delete) {
                onConfirmChange(false)
                onDelete()
            }
            EditButton(R.string.cancel) { onConfirmChange(false) }
        }
    }
}

@Composable
private fun EditButton(
    label: Int,
    modifier: Modifier = Modifier.fillMaxWidth(),
    enabled: Boolean = true,
    action: () -> Unit,
) {
    TextButton(onClick = action, modifier = modifier.heightIn(min = 48.dp), enabled = enabled) {
        Text(stringResource(label))
    }
}
