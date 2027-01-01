package com.digitaldetox.app.launcher

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.view.ViewGroup
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.core.view.descendants
import com.digitaldetox.app.core.PlacedWidget
import com.digitaldetox.app.core.WidgetLayout
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before

abstract class EmptyWidgetTestBase : LauncherTestBase() {
    // LauncherTestBase가 홈 앱을 바꾸고 onStart가 실행되기 전에 검사한다.
    init {
        runBlocking { app.widgetStore.update { it.requireEmptyGrid() } }
    }

    protected fun WidgetLayout.requireEmptyGrid(): WidgetLayout {
        check(widgets.isEmpty()) { "기존 위젯을 보호하기 위해 위젯이 없는 테스트 기기에서만 실행합니다." }
        return this
    }
}

abstract class WidgetTestBase : EmptyWidgetTestBase() {
    protected val grid get() = rule.onNodeWithTag("widgetGrid")
    protected val choices get() = rule.onNodeWithTag("widgetChoices")
    protected val host by lazy { rule.runOnUiThread { AppWidgetHost(app, 1) } }
    private var original: WidgetLayout? = null
    private var originalIds = emptySet<Int>()

    protected fun ids() = host.appWidgetIds.toSet()

    protected fun bindPermission(allow: Boolean) {
        val command = if (allow) "grantbind" else "revokebind"
        shell("appwidget $command --package ${app.packageName} --user 0")
    }

    @Before
    fun prepareWidgets() {
        originalIds = ids()
        runBlocking {
            app.widgetStore.update {
                original = it.requireEmptyGrid()
                it
            }
        }
        bindPermission(true)
        openWidgets()
        awaitCompose { rule.onNodeWithText("길게 눌러 위젯 추가").isDisplayed() }
    }

    @After
    fun restoreWidgets() {
        val saved = original ?: return
        try {
            home()
        } finally {
            try {
                val manager = AppWidgetManager.getInstance(app)
                val created = (ids() - originalIds).filter { id ->
                    val provider = manager.getAppWidgetInfo(id)
                    provider == null || provider.provider.packageName == instrumentation.context.packageName
                }
                runBlocking {
                    app.widgetStore.update { current ->
                        val remaining = current.widgets.filterNot { it.id in created }
                        if (remaining.isEmpty()) saved else WidgetLayout(remaining)
                    }
                }
                for (id in created) host.deleteAppWidgetId(id)
            } finally {
                bindPermission(false)
            }
        }
    }

    protected fun openWidgets() {
        box.performTouchInput { swipeRight() }
        awaitCompose { grid.isDisplayed() }
    }

    protected fun pickAt(col: Int, row: Int) {
        grid.performTouchInput { longClick(Offset((col + 0.5f) * width / 5, (row + 0.5f) * height / 6)) }
        awaitCompose { choices.isDisplayed() }
    }

    protected fun select(label: String) {
        awaitCompose { choices.fetchSemanticsNode().children.isNotEmpty() }
        choices.performScrollToNode(hasText(label))
        rule.onNodeWithText(label).performClick()
    }

    protected fun layout() = runBlocking { app.widgetStore.layout.first() }

    protected fun placed(count: Int = 1): PlacedWidget {
        awaitSystem("위젯 저장", ::layout) { it.widgets.size == count }
        val widget = layout().widgets.last()
        awaitCompose { rule.onNodeWithTag("widget:${widget.id}").isDisplayed() }
        return widget
    }

    protected fun <T> inspect(id: Int, read: (AppWidgetHostView) -> T): T? {
        val activity = launcher() ?: return null
        return rule.runOnUiThread {
            val root = activity.window.decorView as ViewGroup
            root.descendants.filterIsInstance<AppWidgetHostView>().firstOrNull { it.appWidgetId == id }?.let(read)
        }
    }
}
