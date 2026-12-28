package com.digitaldetox.app.launcher

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.digitaldetox.app.R

@Composable
internal fun EditScreen(
    title: String,
    count: Int,
    addLabel: Int,
    canAdd: Boolean,
    onAdd: () -> Unit,
    onDone: () -> Unit,
    rows: @Composable () -> Unit,
) {
    val scroll = rememberScrollState()
    var previous by rememberSaveable { mutableIntStateOf(count) }
    LaunchedEffect(count) {
        if (count > previous) {
            withFrameNanos { }
            scroll.scrollTo(Int.MAX_VALUE)
        }
        previous = count
    }
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 32.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Column(
            modifier = Modifier.weight(1f, fill = false).verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) { rows() }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val button = Modifier.weight(1f).heightIn(min = 48.dp)
            val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            OutlinedButton(onClick = onAdd, modifier = button, enabled = canAdd, border = border) {
                Text(stringResource(addLabel), style = MaterialTheme.typography.titleMedium)
            }
            OutlinedButton(onClick = onDone, modifier = button, border = border) {
                Text(stringResource(R.string.done), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
internal fun EditRow(
    name: String,
    position: Int,
    lastIndex: Int,
    removeLabel: Int,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
    onOpen: (() -> Unit)? = null,
    maxLines: Int = 1,
) {
    Row(
        modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
            .padding(end = 8.dp).heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val open = if (onOpen == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onOpen)
        Box(
            modifier = Modifier.weight(1f).heightIn(min = 56.dp).then(open).padding(start = 16.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        }
        Glyph("▲", "$name ${stringResource(R.string.move_up)}", position > 0) { onMove(-1) }
        Glyph("▼", "$name ${stringResource(R.string.move_down)}", position < lastIndex) { onMove(1) }
        Glyph("−", "$name ${stringResource(removeLabel)}", true, onRemove)
    }
}

@Composable
private fun Glyph(symbol: String, description: String, enabled: Boolean, action: () -> Unit) {
    Box(
        modifier = Modifier.size(48.dp).alpha(if (enabled) 1f else 0.38f)
            .clickable(enabled = enabled, role = Role.Button, onClick = action)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, style = MaterialTheme.typography.bodyLarge)
    }
}
