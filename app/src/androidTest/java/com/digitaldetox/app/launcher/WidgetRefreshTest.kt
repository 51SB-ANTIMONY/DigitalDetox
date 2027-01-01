package com.digitaldetox.app.launcher

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.widget.TextView
import androidx.core.view.descendants
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetRefreshTest : WidgetTestBase() {
    private fun refresh(replace: Boolean) {
        pickAt(0, 0)
        select("테스트 가로세로 · 2×2")
        val id = placed().id
        val hostView = requireNotNull(inspect(id) { it })
        fun label() = hostView.descendants.filterIsInstance<TextView>().firstOrNull()
        awaitSystem("초기 표시", { rule.runOnUiThread { label()?.text?.toString() } }) { it == "Widget $id" }
        home()

        val provider = requireNotNull(AppWidgetManager.getInstance(app).getAppWidgetInfo(id)).provider
        val expected = if (replace) "Replaced" else "Refreshed"
        app.sendBroadcast(
            Intent("com.digitaldetox.app.test.REFRESH").setComponent(provider)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra("replace", replace),
        )
        awaitSystem("홈에서 위젯 갱신", { rule.runOnUiThread { label()?.text?.toString() } }) { it == expected }
        openWidgets()
        assertSame(hostView, inspect(id) { it })
        awaitSystem("갱신된 위젯 표시", {
            rule.runOnUiThread {
                val text = label()
                text != null && text.isShown && text.text.toString() == expected &&
                    text.measuredWidth > 0 && text.measuredHeight > 0 && text.width > 0 && text.height > 0
            }
        }) { it }
    }

    @Test
    fun providerUpdateWhileHomeIsVisible() = refresh(false)

    @Test
    fun replacementLayoutWhileHomeIsVisible() = refresh(true)
}
