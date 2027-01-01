package com.digitaldetox.app.launcher

import android.app.Activity
import android.app.ActivityOptions
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ActivityNotFoundException
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Process
import android.util.Log
import android.util.SizeF
import android.view.ViewGroup
import com.digitaldetox.app.core.WidgetSizing

// 시스템이 위젯 ID를 이 번호로 묶어 보관하므로 배포한 뒤에는 바꾸지 않는다.
private const val WIDGET_HOST_ID = 1

// 시스템 위젯 API를 감싼다. 액티비티마다 하나 만들고, 모든 함수는 메인 스레드에서 부른다.
internal class WidgetHost(
    private val activity: Activity,
    private val onRemoved: (Int) -> Unit,
    private val onProvidersChanged: () -> Unit,
) {
    private val manager = AppWidgetManager.getInstance(activity)
    private val host = object : AppWidgetHost(activity.applicationContext, WIDGET_HOST_ID) {
        override fun onAppWidgetRemoved(appWidgetId: Int) {
            forget(appWidgetId)
            onRemoved(appWidgetId)
        }

        override fun onProvidersChanged() = this@WidgetHost.onProvidersChanged()
    }

    // 전체 앱 화면에 다녀와도 다시 만들지 않도록 보관한다.
    private val views = mutableMapOf<Int, AppWidgetHostView>()
    private val sizes = mutableMapOf<Int, SizeF>()

    private fun forget(id: Int) {
        views.remove(id)
        sizes.remove(id)
    }

    fun start() {
        try {
            host.startListening()
        } catch (e: RuntimeException) {
            Log.w("WidgetHost", "위젯을 불러오지 못했습니다.", e)
        }
    }

    fun stop() = host.stopListening()

    fun ids(): Set<Int> = host.appWidgetIds.toSet()

    fun allocate(): Int = host.allocateAppWidgetId()

    // 보관한 뷰도 함께 버린다.
    fun delete(id: Int) {
        forget(id)
        host.deleteAppWidgetId(id)
    }

    // null = 제공 앱이 삭제됐거나 잠시 쓸 수 없음
    fun info(id: Int): AppWidgetProviderInfo? = manager.getAppWidgetInfo(id)

    // 이전 부모에서 떼어 낸 뷰를 돌려준다. info(id)가 null이면 null.
    fun view(id: Int): AppWidgetHostView? {
        val provider = info(id) ?: return null
        val view = views.getOrPut(id) { host.createView(activity, id, provider) }
        (view.parent as? ViewGroup)?.removeView(view)
        return view
    }

    fun resize(id: Int, size: SizeF) {
        val view = views[id] ?: return
        if (sizes[id] == size) return
        view.updateAppWidgetSize(Bundle(), listOf(size))
        sizes[id] = size
    }

    // false = 사용자 허락이 필요함
    fun bind(id: Int, provider: AppWidgetProviderInfo): Boolean =
        manager.bindAppWidgetIdIfAllowed(id, provider.profile, provider.provider, null)

    // 없는 설정 화면을 시스템에 넘기면 앱 밖에서 예외가 발생한다.
    private fun canConfigure(provider: AppWidgetProviderInfo): Boolean {
        val component = provider.configure ?: return false
        if (provider.profile != Process.myUserHandle()) {
            val launcher = activity.getSystemService(LauncherApps::class.java) ?: return false
            return launcher.isActivityEnabled(component, provider.profile)
        }
        return try {
            activity.packageManager.getActivityInfo(component, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    // 결과는 MainActivity.onActivityResult로 온다. 열지 못하면 false.
    @Suppress("DEPRECATION")
    fun configure(id: Int, requestCode: Int): Boolean = try {
        if (info(id)?.let { canConfigure(it) } != true) false else {
            val options = ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            host.startAppWidgetConfigureActivityForResult(activity, id, 0, requestCode, options.toBundle())
            true
        }
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}

internal fun AppWidgetProviderInfo.sizing(): WidgetSizing = WidgetSizing(
    minWidth = minWidth,
    minHeight = minHeight,
    minResizeWidth = minResizeWidth,
    minResizeHeight = minResizeHeight,
    maxResizeWidth = maxResizeWidth,
    maxResizeHeight = maxResizeHeight,
    targetCols = targetCellWidth,
    targetRows = targetCellHeight,
    resizableWidth = resizeMode and AppWidgetProviderInfo.RESIZE_HORIZONTAL != 0,
    resizableHeight = resizeMode and AppWidgetProviderInfo.RESIZE_VERTICAL != 0,
)
