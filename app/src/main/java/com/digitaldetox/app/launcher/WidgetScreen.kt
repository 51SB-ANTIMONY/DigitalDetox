package com.digitaldetox.app.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.digitaldetox.app.R
import com.digitaldetox.app.core.Cell
import com.digitaldetox.app.core.CellRect
import com.digitaldetox.app.core.Corner
import com.digitaldetox.app.core.PlacedWidget
import com.digitaldetox.app.core.WIDGET_COLUMNS
import com.digitaldetox.app.core.WIDGET_ROWS
import com.digitaldetox.app.core.WidgetLayout
import com.digitaldetox.app.core.WidgetSizing
import com.digitaldetox.app.core.canPlace
import com.digitaldetox.app.core.findPlace
import com.digitaldetox.app.core.initialSpan
import java.io.IOException
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// 다른 칸에 닿은 두 번째 손가락은 위젯의 터치 처리기에 전달되지 않는다.
private class GridTouches {
    var multiple = false
    var holding: PointerId? = null
}

private val LocalGridTouches = staticCompositionLocalOf<GridTouches?> { null }

// 시스템 위젯을 직접 다루지 않는다. 그래서 가짜 위젯으로 테스트할 수 있다.
@Composable
internal fun WidgetScreen(
    layout: WidgetLayout?, // null = 읽는 중
    choices: List<WidgetChoice>?,
    picking: Cell?,
    editing: Int?,
    onPickingChange: (Cell?) -> Unit,
    onEditingChange: (Int?) -> Unit,
    onAdd: (WidgetChoice, CellRect) -> Unit,
    onNoRoom: () -> Unit,
    // 저장이 끝나거나 실패하면 돌아온다. 그때까지 화면은 놓은 자리에 그대로 그린다.
    onPlace: suspend (Int, CellRect) -> Unit,
    onRemove: (Int) -> Unit,
    sizingOf: (Int) -> WidgetSizing?, // null = 쓸 수 없는 위젯, 크기 변경 불가
    modifier: Modifier = Modifier,
    content: @Composable (PlacedWidget) -> Unit,
) {
    val touches = remember { GridTouches() }
    BoxWithConstraints(
        modifier = modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
            .padding(horizontal = 8.dp)
            .testTag("widgetGrid")
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val changes = awaitPointerEvent(PointerEventPass.Initial).changes
                        if (changes.none { it.previousPressed }) touches.multiple = false
                        if (changes.size > 1) touches.multiple = true
                        val held = touches.holding ?: continue
                        changes.forEach { if (it.id != held) it.consume() }
                    }
                }
            },
    ) {
        if (layout == null || constraints.maxWidth == 0 || constraints.maxHeight == 0) return@BoxWithConstraints
        val width = constraints.maxWidth.toFloat() / WIDGET_COLUMNS
        val height = constraints.maxHeight.toFloat() / WIDGET_ROWS
        if (picking != null) {
            fun span(choice: WidgetChoice) = choice.sizing.initialSpan(width, height)
            WidgetPicker(choices, { span(it) }, onPick = { choice ->
                val rect = layout.findPlace(picking, span(choice))
                if (rect == null) onNoRoom() else onAdd(choice, rect)
            }, onClose = { onPickingChange(null) })
            return@BoxWithConstraints
        }

        val scope = rememberCoroutineScope()
        val currentLayout by rememberUpdatedState(layout)
        val currentSizing by rememberUpdatedState(sizingOf)
        val currentWidth by rememberUpdatedState(width)
        val currentHeight by rememberUpdatedState(height)
        val place by rememberUpdatedState(onPlace)
        val drag = remember { mutableStateOf<WidgetDrag?>(null) }
        var saving by remember { mutableStateOf<PlacedWidget?>(null) }
        val selected = layout.widgets.find { it.id == editing }
        SideEffect {
            if (drag.value?.widget != selected) drag.value = null
        }

        fun start(widget: PlacedWidget, corner: Corner?) {
            if (saving == null) drag.value = WidgetDrag(widget, corner)
        }
        fun dragBy(dx: Float, dy: Float) {
            val current = drag.value ?: return
            drag.value = current.copy(x = current.x + dx, y = current.y + dy)
        }
        fun cancel() {
            drag.value = null
        }
        fun drop() {
            val current = drag.value ?: return
            cancel()
            val widget = current.widget
            if (widget !in currentLayout.widgets || saving != null) return
            val target = current.target(currentWidth, currentHeight, currentSizing(widget.id))
            if (target == widget.rect || !currentLayout.canPlace(target, widget.id)) return

            saving = widget.copy(rect = target)
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    place(widget.id, target)
                    // 저장 직후 수집한 배치가 아직 이전 값일 수 있다.
                    withTimeoutOrNull(1000) {
                        snapshotFlow { currentLayout.widgets }.first { widget !in it }
                    }
                } catch (_: IOException) {
                    // 저장 실패 안내는 호출자가 맡는다.
                } finally {
                    saving = null
                }
            }
        }

        // 위젯 아래의 빈칸에서만 길게 누르기를 받는다.
        Box(Modifier.fillMaxSize().pointerInput(layout, width, height) {
            detectTapGestures(onLongPress = { point ->
                val col = (point.x / width).toInt()
                val row = (point.y / height).toInt()
                if (!touches.multiple && layout.canPlace(CellRect(col, row, 1, 1))) {
                    onPickingChange(Cell(col, row))
                }
            })
        })
        if (layout.widgets.isEmpty()) {
            Text(stringResource(R.string.empty_widgets), Modifier.align(Alignment.Center))
        }
        CompositionLocalProvider(LocalGridTouches provides touches) {
            for (widget in layout.widgets) key(widget.id) {
                val shown = saving?.takeIf { it.id == widget.id } ?: widget
                val bounds = shown.rect.bounds(width, height)
                Box(
                    Modifier.zIndex(if (widget.id == editing) 1f else 0f)
                        .atBounds(bounds)
                        .widgetLongPressDrag(
                            onLongPress = {
                                if (saving == null) {
                                    start(widget, null)
                                    onEditingChange(widget.id)
                                }
                            },
                            onDrag = { dx, dy -> dragBy(dx, dy) },
                            onDrop = { drop() },
                            onCancel = { cancel() },
                        )
                        .graphicsLayer {
                            val move = drag.value?.takeIf { it.widget == widget && it.corner == null }
                            translationX = (move?.x ?: 0f).coerceIn(-bounds.left, width * WIDGET_COLUMNS - bounds.right)
                            translationY = (move?.y ?: 0f).coerceIn(-bounds.top, height * WIDGET_ROWS - bounds.bottom)
                        }
                        .testTag("widget:${widget.id}"),
                    propagateMinConstraints = true,
                ) {
                    if (sizingOf(widget.id) == null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(stringResource(R.string.widget_unavailable))
                        }
                    } else {
                        content(shown)
                    }
                }
            }
        }
        if (selected != null) {
            val shown = saving?.takeIf { it.id == selected.id } ?: selected
            EditOverlay(
                shown.rect.bounds(width, height), constraints.maxWidth, constraints.maxHeight,
                drag, layout, sizingOf(selected.id), saving != null,
                onStart = { start(selected, it) },
                onDrag = { dx, dy -> dragBy(dx, dy) },
                onDrop = { drop() },
                onCancel = { cancel() },
                onDismiss = { onEditingChange(null) },
                onRemove = { onRemove(selected.id) },
            )
        }
    }
}

private fun CellRect.bounds(width: Float, height: Float) = Rect(
    (col * width).roundToInt().toFloat(),
    (row * height).roundToInt().toFloat(),
    ((col + cols) * width).roundToInt().toFloat(),
    ((row + rows) * height).roundToInt().toFloat(),
)

private fun Modifier.atBounds(bounds: Rect) = layout { measurable, constraints ->
    val child = measurable.measure(Constraints.fixed(bounds.width.roundToInt(), bounds.height.roundToInt()))
    layout(constraints.maxWidth, constraints.maxHeight) {
        child.place(bounds.left.roundToInt(), bounds.top.roundToInt())
    }
}

// 길게 누르면 onLongPress, 손을 떼지 않고 끌면 onDrag. 위젯이 터치를 먼저 가져가지 못하게 Initial 단계에서 본다.
internal fun Modifier.widgetLongPressDrag(
    onLongPress: () -> Unit,
    onDrag: (dx: Float, dy: Float) -> Unit,
    onDrop: () -> Unit,
    onCancel: () -> Unit,
): Modifier = composed {
    val touches = LocalGridTouches.current
    val start by rememberUpdatedState(onLongPress)
    val drag by rememberUpdatedState(onDrag)
    val drop by rememberUpdatedState(onDrop)
    val cancel by rememberUpdatedState(onCancel)
    pointerInput(Unit) {
        awaitEachGesture {
            val pass = PointerEventPass.Initial
            val down = awaitFirstDown(requireUnconsumed = false, pass = pass)
            if (down.isConsumed || currentEvent.changes.size != 1) return@awaitEachGesture
            val interrupted = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val change = awaitPointerEvent(pass).changes.singleOrNull() ?: break
                    if (change.id != down.id || !change.pressed || change.isConsumed) break
                    if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                }
                true
            }
            if (interrupted == true || touches?.multiple == true) return@awaitEachGesture

            var dropped = false
            try {
                touches?.holding = down.id
                start()
                while (true) {
                    val event = awaitPointerEvent(pass)
                    val finger = event.changes.find { it.id == down.id }
                    val cancelled = finger == null || (!finger.pressed && finger.isConsumed)
                    event.changes.forEach { it.consume() }
                    if (cancelled) break
                    val delta = finger.position - finger.previousPosition
                    if (delta != Offset.Zero) drag(delta.x, delta.y)
                    if (!finger.pressed) {
                        dropped = true
                        drop()
                        break
                    }
                }
            } finally {
                touches?.holding = null
                if (!dropped) cancel()
            }
        }
    }
}

private fun Rect.corner(corner: Corner) = when (corner) {
    Corner.TopLeft -> topLeft
    Corner.TopRight -> topRight
    Corner.BottomLeft -> bottomLeft
    Corner.BottomRight -> bottomRight
}

private fun Rect.handleAt(point: Offset, radius: Float): Corner? {
    // 작은 위젯에서도 가운데 절반은 옮길 수 있게 남긴다.
    if (Rect(center, width.coerceAtMost(height) / 4f).contains(point)) return null
    val nearest = Corner.entries.minBy { (corner(it) - point).getDistanceSquared() }
    return nearest.takeIf { Rect(corner(it), radius).contains(point) }
}

@Composable
private fun EditOverlay(
    bounds: Rect,
    gridWidth: Int,
    gridHeight: Int,
    motion: State<WidgetDrag?>,
    layout: WidgetLayout,
    sizing: WidgetSizing?,
    saving: Boolean,
    onStart: (Corner?) -> Unit,
    onDrag: (Float, Float) -> Unit,
    onDrop: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onRemove: () -> Unit,
) {
    val density = LocalDensity.current
    val radius = with(density) { ceil(24.dp.toPx()) }
    val buttonWidth = with(density) { ceil(72.dp.toPx()).coerceAtMost(gridWidth.toFloat()) }
    val buttonHeight = radius * 2
    val left = (bounds.center.x - buttonWidth / 2).coerceIn(0f, gridWidth - buttonWidth)
    val below = gridHeight - bounds.bottom
    val above = bounds.top
    val top = when {
        below >= buttonHeight + radius -> bounds.bottom + radius
        above >= buttonHeight + radius -> bounds.top - buttonHeight - radius
        below >= buttonHeight -> gridHeight - buttonHeight
        above >= buttonHeight -> 0f
        else -> (bounds.center.y - radius).coerceIn(0f, (gridHeight - buttonHeight).coerceAtLeast(0f))
    }
    val button = Rect(left, top, left + buttonWidth, top + buttonHeight)
    val start by rememberUpdatedState(onStart)
    val drag by rememberUpdatedState(onDrag)
    val drop by rememberUpdatedState(onDrop)
    val cancel by rememberUpdatedState(onCancel)
    val hitBounds by rememberUpdatedState(bounds)
    val hitButton by rememberUpdatedState(button)
    val blocked by rememberUpdatedState(saving)
    val hitRadius by rememberUpdatedState(radius)
    val dismiss by rememberUpdatedState(onDismiss)
    val remove by rememberUpdatedState(onRemove)
    val inset = Offset(radius, radius)
    val colors = MaterialTheme.colorScheme

    // 가장자리 손잡이도 격자 바깥 절반까지 누를 수 있게 한다.
    Box(
        Modifier.atBounds(Rect(-radius, -radius, gridWidth + radius, gridHeight + radius))
            .zIndex(2f)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val pass = PointerEventPass.Initial
                    val down = awaitFirstDown(requireUnconsumed = false, pass = pass)
                    if (down.isConsumed) return@awaitEachGesture
                    val origin = Offset(hitRadius, hitRadius)
                    val point = down.position - origin
                    val enabled = !blocked
                    val deleting = enabled && point in hitButton
                    val corner = hitBounds.handleAt(point, hitRadius)
                    val moving = enabled && !deleting && (corner != null || point in hitBounds)
                    var tap = true
                    down.consume()
                    var dropped = false
                    if (moving) start(corner)
                    try {
                        while (true) {
                            val event = awaitPointerEvent(pass)
                            val finger = event.changes.find { it.id == down.id }
                            val cancelled = finger == null || (!finger.pressed && finger.isConsumed)
                            event.changes.forEach { it.consume() }
                            if (cancelled) break
                            if (event.changes.size > 1 ||
                                (finger.position - down.position).getDistance() > viewConfiguration.touchSlop
                            ) tap = false
                            val delta = finger.position - finger.previousPosition
                            if (moving && delta != Offset.Zero) drag(delta.x, delta.y)
                            if (!finger.pressed) {
                                dropped = true
                                if (moving) drop()
                                if (tap && deleting && finger.position - origin in hitButton) remove()
                                if (enabled && tap && !deleting && !moving) dismiss()
                                break
                            }
                        }
                    } finally {
                        if (moving && !dropped) cancel()
                    }
                }
            },
    ) {
        val current = motion.value
        val previewing = current != null && (current.x != 0f || current.y != 0f)
        if (previewing) {
            val width = gridWidth.toFloat() / WIDGET_COLUMNS
            val height = gridHeight.toFloat() / WIDGET_ROWS
            val target = current.target(width, height, sizing)
            Box(
                Modifier.atBounds(target.bounds(width, height).translate(inset))
                    .testTag("widgetPreview")
                    .alpha(if (layout.canPlace(target, current.widget.id)) 1f else 0.38f)
                    .border(2.dp, colors.primary),
            )
        } else {
            Box(Modifier.atBounds(bounds.translate(inset)).testTag("widgetFrame").border(2.dp, colors.primary))
        }
        for (corner in Corner.entries) {
            Box(
                Modifier.atBounds(Rect(bounds.corner(corner) + inset, radius))
                    .systemGestureExclusion()
                    .testTag("handle:$corner"),
                contentAlignment = Alignment.Center,
            ) {
                if (!previewing) {
                    Box(Modifier.size(14.dp).background(colors.primary, CircleShape).border(2.dp, colors.surface, CircleShape))
                }
            }
        }
        if (previewing || saving) return@Box
        Box(
            Modifier.atBounds(button.translate(inset)).testTag("widgetDelete")
                .background(colors.surface, CircleShape)
                .border(1.dp, colors.outline, CircleShape)
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    onClick { remove(); true }
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(R.string.delete), style = MaterialTheme.typography.titleMedium)
        }
    }
}
