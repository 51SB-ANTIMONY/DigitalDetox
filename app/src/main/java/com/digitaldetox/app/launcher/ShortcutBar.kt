package com.digitaldetox.app.launcher

import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.digitaldetox.app.R
import com.digitaldetox.app.core.AppEntry
import com.digitaldetox.app.core.LaunchTarget
import com.digitaldetox.app.core.MAX_SHORTCUTS

@Composable
internal fun ShortcutBar(
    shortcuts: List<LaunchTarget?>?,
    apps: List<AppEntry>?,
    onLaunch: (LaunchTarget) -> Unit,
    onPick: (Int) -> Unit,
    onMenu: (Int) -> Unit,
) {
    val ready = shortcuts != null && apps != null
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        repeat(MAX_SHORTCUTS) { slot ->
            val target = shortcuts?.getOrNull(slot)
            val entry = apps?.find { it.target == target }
            val empty = if (ready && entry == null) stringResource(R.string.empty_shortcut, slot + 1) else null
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                    .testTag("shortcut$slot")
                    .semantics { if (empty != null) contentDescription = empty }
                    .combinedClickable(
                        enabled = ready,
                        role = Role.Button,
                        onLongClick = { if (entry == null) onPick(slot) else onMenu(slot) },
                    ) {
                        if (entry == null) onPick(slot) else onLaunch(entry.target)
                    }
                    .padding(4.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (ready) {
                    Text(
                        text = entry?.label ?: "-",
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ShortcutMenu(onChange: () -> Unit, onClear: () -> Unit, onDismiss: () -> Unit) {
    LauncherDialog(onDismiss) {
        val button = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        TextButton(onChange, modifier = button) { Text(stringResource(R.string.change_shortcut)) }
        TextButton(onClear, modifier = button) { Text(stringResource(R.string.clear_shortcut)) }
        TextButton(onDismiss, modifier = button) { Text(stringResource(R.string.cancel)) }
    }
}
