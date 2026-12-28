package com.digitaldetox.app.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.digitaldetox.app.core.AppEntry
import com.digitaldetox.app.core.HomeLayout
import com.digitaldetox.app.core.LaunchTarget
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun HomeScreen(
    layout: HomeLayout?,
    apps: List<AppEntry>?,
    folderPager: PagerState,
    showSeconds: Boolean,
    visible: Boolean,
    onToggleSeconds: () -> Unit,
    onEdit: (String) -> Unit,
    onLaunch: (LaunchTarget) -> Unit,
    onPickShortcut: (Int) -> Unit,
    onShortcutMenu: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f).fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        ) {
            Clock(showSeconds, visible, onToggleSeconds)
            BoxWithConstraints(Modifier.weight(1f, fill = false)) {
                FolderBox(layout?.folders, apps, folderPager, maxHeight, onEdit, onLaunch)
            }
        }
        ShortcutBar(layout?.shortcuts, apps, onLaunch, onPickShortcut, onShortcutMenu)
    }
}

@Composable
private fun Clock(showSeconds: Boolean, visible: Boolean, onToggle: () -> Unit) {
    val context = LocalContext.current
    fun formatted(now: LocalTime): String {
        val pattern = if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm"
        return now.format(DateTimeFormatter.ofPattern(if (showSeconds) "$pattern:ss" else pattern))
    }

    var time by remember(showSeconds) { mutableStateOf(formatted(LocalTime.now())) }
    LifecycleStartEffect(context, showSeconds, visible) {
        val handler = Handler(Looper.getMainLooper())
        val tick = object : Runnable {
            override fun run() {
                handler.removeCallbacks(this)
                val now = LocalTime.now()
                time = formatted(now)
                val seconds = if (showSeconds && visible) 1 else 60 - now.second
                handler.postDelayed(this, seconds * 1000L - now.nano / 1_000_000)
            }
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = tick.run()
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_TIME_TICK)
        }
        val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) = tick.run()
        }
        context.registerReceiver(receiver, filter)
        context.contentResolver.registerContentObserver(
            Settings.System.getUriFor(Settings.System.TIME_12_24), false, observer,
        )
        tick.run()
        onStopOrDispose {
            context.unregisterReceiver(receiver)
            context.contentResolver.unregisterContentObserver(observer)
            handler.removeCallbacksAndMessages(null)
        }
    }
    ClockText(time, onToggle)
}

@Composable
internal fun ClockText(time: String, onToggle: () -> Unit) {
    val style = MaterialTheme.typography.displayLarge
    BasicText(
        text = time,
        modifier = Modifier.testTag("clock").clickable(onClick = onToggle),
        style = style.copy(color = MaterialTheme.colorScheme.onSurface, fontFeatureSettings = "tnum"),
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = style.fontSize),
    )
}
