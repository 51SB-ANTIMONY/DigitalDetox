package com.digitaldetox.app.launcher

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.digitaldetox.app.R
import com.digitaldetox.app.core.AppEntry
import com.digitaldetox.app.core.Folder
import com.digitaldetox.app.core.LaunchTarget
import com.digitaldetox.app.core.MAX_APPS_PER_FOLDER

@Composable
fun FolderEditScreen(
    folder: Folder,
    number: Int,
    apps: List<AppEntry>?,
    onMoveApp: (LaunchTarget, Int) -> Unit,
    onRemoveApp: (LaunchTarget) -> Unit,
    onPick: () -> Unit,
    onDone: () -> Unit,
) {
    EditScreen(
        stringResource(R.string.folder_title, number), folder.items.size, R.string.pick_apps,
        folder.items.size < MAX_APPS_PER_FOLDER, onPick, onDone,
    ) {
        folder.items.forEachIndexed { position, target ->
            val entry = apps?.find { it.target == target }
            val missing = apps != null && entry == null
            EditRow(
                name = if (missing) stringResource(R.string.missing_app, target.app.packageName)
                    else entry?.label ?: target.app.packageName,
                position = position,
                lastIndex = folder.items.lastIndex,
                removeLabel = R.string.remove_app,
                onMove = { onMoveApp(target, it) },
                onRemove = { onRemoveApp(target) },
                maxLines = if (missing) 2 else 1,
            )
        }
    }
}
