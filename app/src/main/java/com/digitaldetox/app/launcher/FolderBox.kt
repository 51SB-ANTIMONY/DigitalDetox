package com.digitaldetox.app.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.digitaldetox.app.R
import com.digitaldetox.app.core.AppEntry
import com.digitaldetox.app.core.Folder
import com.digitaldetox.app.core.LaunchTarget

@Composable
fun FolderBox(
    folders: List<Folder>?,
    apps: List<AppEntry>?,
    pager: PagerState,
    maxHeight: Dp,
    onEdit: (String) -> Unit,
    onLaunch: (LaunchTarget) -> Unit,
) {
    val installed = remember(apps) { apps?.associateBy { it.target } }
    val rows = (folders?.maxOfOrNull { it.items.size } ?: 0).coerceAtLeast(6)
    val body = MaterialTheme.typography.bodyLarge
    val density = LocalDensity.current
    val line = with(density) { body.lineHeight.toDp() }
    val desired = (line + 18.dp).coerceAtLeast(48.dp)
    val rowHeight = desired.coerceAtMost((maxHeight - 32.dp).coerceAtLeast(0.dp) / rows)
    val style = if (rowHeight >= line) body else with(density) {
        val height = rowHeight.coerceAtLeast(1.dp)
        body.copy(fontSize = (body.fontSize.toDp() * (height / line)).toSp(), lineHeight = height.toSp())
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 32.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(rowHeight * rows + 32.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(24.dp))
                .testTag("folderBox"),
        ) {
            if (!folders.isNullOrEmpty()) {
                VerticalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                    val folder = folders.getOrNull(page) ?: return@VerticalPager
                    val edit = { onEdit(folder.id) }
                    // 이름 위의 누름은 아래 combinedClickable이 먼저 처리한다.
                    Column(
                        modifier = Modifier.fillMaxSize().pointerInput(folder.id) {
                            detectTapGestures(onLongPress = { edit() })
                        },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        if (installed != null) {
                            if (folder.items.isEmpty()) {
                                Text(stringResource(R.string.empty_folder), style = style)
                            }
                            for (target in folder.items) {
                                val entry = installed[target] ?: continue
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(rowHeight)
                                        .combinedClickable(onLongClick = edit) { onLaunch(target) }
                                        .padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = entry.label,
                                        style = style,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Column(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            folders.orEmpty().indices.forEach { index ->
                val current = pager.currentPage == index
                val color = MaterialTheme.colorScheme.onSurface
                Box(
                    Modifier
                        .size(8.dp)
                        .background(if (current) color else color.copy(alpha = 0.3f), CircleShape)
                        .testTag("folderDot")
                        .semantics { selected = current },
                )
            }
        }
    }
}
