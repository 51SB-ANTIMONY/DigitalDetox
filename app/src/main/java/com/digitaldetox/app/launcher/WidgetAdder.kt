package com.digitaldetox.app.launcher

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.digitaldetox.app.core.CellRect
import com.digitaldetox.app.core.PlacedWidget
import com.digitaldetox.app.core.inGrid
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val REQUEST_BIND = 3101
private const val REQUEST_CONFIGURE = 3102
private const val STATE_PENDING = "widget.pending"
private const val STATE_REQUEST = "widget.request"

// 허락 창이나 설정 화면에 가 있는 동안 추가 중인 위젯. 액티비티가 다시 만들어져도 이어 간다.
@Serializable
internal data class PendingWidget(val id: Int, val rect: CellRect)

// ID 발급 → 연결 허락 → 위젯 설정 → 저장. 어느 단계든 취소하거나 실패하면 발급한 ID를 지운다.
internal class WidgetAdder(
    private val activity: ComponentActivity,
    private val host: WidgetHost,
    savedState: Bundle?,
    // 저장까지 끝나면 true. 그 사이 자리가 찼거나 저장에 실패하면 안내를 띄우고 false.
    private val commit: suspend (PlacedWidget) -> Boolean,
    private val onFailed: () -> Unit,
) {
    var pending: PendingWidget? = null
        private set

    private var waitingFor = 0

    init {
        val request = savedState?.getInt(STATE_REQUEST)
        if (request == REQUEST_BIND || request == REQUEST_CONFIGURE) {
            val json = savedState.getString(STATE_PENDING)
            if (json != null) {
                pending = try {
                    Json.decodeFromString<PendingWidget>(json).takeIf { it.id > 0 && it.rect.inGrid() }
                } catch (_: IllegalArgumentException) {
                    null
                }
                if (pending != null) waitingFor = request
            }
        }
    }

    @Suppress("DEPRECATION")
    fun start(provider: AppWidgetProviderInfo, rect: CellRect) {
        if (pending != null) return
        try {
            val id = host.allocate()
            pending = PendingWidget(id, rect)
            if (host.bind(id, provider)) {
                bound()
            } else {
                waitingFor = REQUEST_BIND
                val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider.provider)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, provider.profile)
                activity.startActivityForResult(intent, REQUEST_BIND)
            }
        } catch (e: RuntimeException) {
            discard()
            if (e is CancellationException) throw e
            onFailed()
        }
    }

    private fun discard() {
        waitingFor = 0
        val widget = pending ?: return
        pending = null
        host.delete(widget.id)
    }

    fun cancelWaiting() {
        if (waitingFor != 0) discard()
    }

    fun onRemoved(id: Int) {
        if (pending?.id == id && waitingFor != 0) {
            waitingFor = 0
            pending = null
        }
    }

    fun onActivityResult(requestCode: Int, resultCode: Int): Boolean {
        if (requestCode != REQUEST_BIND && requestCode != REQUEST_CONFIGURE) return false
        val widget = pending ?: return true
        if (waitingFor != requestCode) return true
        waitingFor = 0
        if (resultCode != Activity.RESULT_OK) {
            discard()
        } else {
            try {
                if (requestCode == REQUEST_BIND) bound() else save(widget)
            } catch (e: RuntimeException) {
                discard()
                if (e is CancellationException) throw e
                onFailed()
            }
        }
        return true
    }

    private fun bound() {
        val widget = pending ?: return
        val provider = host.info(widget.id)
        if (provider != null && provider.configure == null) {
            save(widget)
            return
        }
        waitingFor = REQUEST_CONFIGURE
        if (provider == null || !host.configure(widget.id, REQUEST_CONFIGURE)) {
            discard()
            onFailed()
        }
    }

    private fun save(widget: PendingWidget) {
        activity.lifecycleScope.launch {
            var saved = false
            try {
                // 저장 도중 액티비티가 끝나도 저장한 ID를 지우지 않는다.
                saved = withContext(NonCancellable) { commit(PlacedWidget(widget.id, widget.rect)) }
            } catch (_: IOException) {
                onFailed()
            } catch (e: RuntimeException) {
                if (e is CancellationException) throw e
                onFailed()
            } finally {
                if (saved) pending = null else discard()
            }
        }
    }

    fun saveState(outState: Bundle) {
        val widget = pending ?: return
        if (waitingFor == 0) return
        outState.putString(STATE_PENDING, Json.encodeToString(widget))
        outState.putInt(STATE_REQUEST, waitingFor)
    }
}
