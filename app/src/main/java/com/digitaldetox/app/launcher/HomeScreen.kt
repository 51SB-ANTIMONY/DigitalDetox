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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.lifecycle.compose.LifecycleStartEffect
import com.digitaldetox.app.core.AppEntry
import com.digitaldetox.app.core.Folder
import com.digitaldetox.app.core.LaunchTarget
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun HomeScreen(
    folders: List<Folder>?,
    apps: List<AppEntry>?,
    folderPager: PagerState,
    onEdit: (String) -> Unit,
    onLaunch: (LaunchTarget) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
    ) {
        Clock()
        FolderBox(folders, apps, folderPager, onEdit, onLaunch)
    }
}

@Composable
private fun Clock() {
    val context = LocalContext.current
    var time by remember { mutableStateOf("") }
    LifecycleStartEffect(context) {
        val handler = Handler(Looper.getMainLooper())
        val tick = object : Runnable {
            override fun run() {
                handler.removeCallbacks(this)
                val pattern = if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm"
                val now = LocalTime.now()
                time = now.format(DateTimeFormatter.ofPattern(pattern))
                handler.postDelayed(this, (60 - now.second) * 1000L - now.nano / 1_000_000)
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
    Text(time, modifier = Modifier.testTag("clock"), style = MaterialTheme.typography.displayLarge)
}
