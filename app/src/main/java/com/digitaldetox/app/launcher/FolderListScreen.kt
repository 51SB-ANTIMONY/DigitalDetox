package com.digitaldetox.app.launcher

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.digitaldetox.app.R
import com.digitaldetox.app.core.Folder
import com.digitaldetox.app.core.MAX_FOLDERS
import com.digitaldetox.app.core.folderNumber

@Composable
fun FolderListScreen(
    folders: List<Folder>,
    numbering: List<String>,
    confirming: String?,
    onConfirmChange: (String?) -> Unit,
    onOpen: (String) -> Unit,
    onMove: (String, Int) -> Unit,
    onDelete: (String) -> Unit,
    onAdd: () -> Unit,
    onDone: () -> Unit,
) {
    EditScreen(
        stringResource(R.string.folder_list), folders.size, R.string.add_folder,
        folders.size < MAX_FOLDERS, onAdd, onDone,
    ) {
        folders.forEachIndexed { index, folder ->
            EditRow(
                name = stringResource(R.string.folder_title, numbering.folderNumber(folder.id)),
                position = index,
                lastIndex = folders.lastIndex,
                removeLabel = R.string.delete,
                onMove = { onMove(folder.id, it) },
                onRemove = {
                    if (folder.items.isEmpty()) onDelete(folder.id) else onConfirmChange(folder.id)
                },
                onOpen = { onOpen(folder.id) },
            )
        }
    }
    if (confirming != null) {
        val dismiss = { onConfirmChange(null) }
        LauncherDialog(onDismiss = dismiss) {
            Text(stringResource(R.string.confirm_delete))
            val button = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            TextButton(onClick = { dismiss(); onDelete(confirming) }, modifier = button) {
                Text(stringResource(R.string.delete))
            }
            TextButton(onClick = dismiss, modifier = button) { Text(stringResource(R.string.cancel)) }
        }
    }
}
