package com.digitaldetox.app.launcher

import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK
import android.accessibilityservice.AccessibilityServiceInfo
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.util.SizeF
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ListView
import android.widget.TextView
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeRight
import androidx.core.view.descendants
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.digitaldetox.app.core.CellRect
import com.digitaldetox.app.core.WidgetLayout
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetFlowTest : WidgetTestBase() {
    private val both = "테스트 가로세로 · 2×2"
    private val scrolling = "테스트 목록 · 4×3"

    private fun text(id: Int, expected: String) {
        awaitSystem(expected, {
            inspect(id) { view -> view.descendants.filterIsInstance<TextView>().map { it.text.toString() }.toList() }
        }) { it?.contains(expected) == true }
    }

    @Test
    fun u3_1_8_pickerListsProvidersAndClosesWithoutAllocating() {
        val before = ids()
        pickAt(0, 0)
        val providers = runBlocking { loadWidgetChoices(app) }
        val fixtures = providers.filter { it.info.provider.packageName == instrumentation.context.packageName }
        assertEquals(
            listOf("테스트 가로", "테스트 가로세로", "테스트 목록", "테스트 설정", "테스트 설정 누락"),
            fixtures.map { it.widgetLabel },
        )
        awaitCompose { choices.fetchSemanticsNode().children.isNotEmpty() }
        choices.performScrollToNode(hasText(both))
        rule.onNodeWithText(both).assertIsDisplayed()
        val clock = providers.first { it.info.provider.packageName.contains("deskclock") }
        choices.performScrollToNode(hasText(clock.widgetLabel + " · ", substring = true))
        rule.onNodeWithText("취소").performClick()
        rule.onNodeWithText("길게 눌러 위젯 추가").assertIsDisplayed()
        pickAt(1, 2)
        back()
        awaitCompose { rule.onNodeWithText("길게 눌러 위젯 추가").isDisplayed() }
        pickAt(4, 5)
        home()
        openWidgets()
        rule.onNodeWithText("길게 눌러 위젯 추가").assertIsDisplayed()
        assertEquals(before, ids())
        assertEquals(WidgetLayout(), layout())
    }

    @Test
    fun u3_2_10_realWidgetUsesRoundedEdgesAndReportsPaddedDp() {
        pickAt(4, 5)
        select(both)
        val widget = placed()
        assertEquals(CellRect(3, 4, 2, 2), widget.rect)
        val area = grid.fetchSemanticsNode().boundsInRoot
        val bounds = rule.onNodeWithTag("widget:${widget.id}").fetchSemanticsNode().boundsInRoot
        assertEquals(area.left + (area.width * 3 / 5).roundToInt(), bounds.left, 1f)
        assertEquals(area.top + (area.height * 4 / 6).roundToInt(), bounds.top, 1f)
        assertEquals(area.right, bounds.right, 1f)
        assertEquals(area.bottom, bounds.bottom, 1f)
        text(widget.id, "Widget ${widget.id}")
        val info = requireNotNull(AppWidgetManager.getInstance(app).getAppWidgetInfo(widget.id))
        val padding = AppWidgetHostView.getDefaultPaddingForWidget(app, info.provider, null)
        val density = app.resources.displayMetrics.density
        val expected = SizeF(
            bounds.width / density - ((padding.left + padding.right) / density).toInt(),
            bounds.height / density - ((padding.top + padding.bottom) / density).toInt(),
        )
        awaitSystem("제공자가 받은 크기", {
            inspect(widget.id) { view ->
                view.descendants.filterIsInstance<TextView>().firstOrNull()?.contentDescription?.toString()
            }
        }) { description ->
            val size = description?.removePrefix("sizes:[")?.removeSuffix("]")
            val actual = size?.takeIf { 'x' in it }?.let { SizeF.parseSizeF(it) }
            actual != null && abs(expected.width - actual.width) < 1f && abs(expected.height - actual.height) < 1f
        }
    }

    @Test
    fun u3_3_blockedCellKeepsPickerAndIds() {
        pickAt(1, 0)
        select(both)
        placed()
        val saved = layout()
        val before = ids()
        pickAt(0, 0)
        select(scrolling)
        awaitCompose { rule.onNodeWithText("이 자리에는 들어가지 않습니다.").isDisplayed() }
        choices.assertIsDisplayed()
        assertEquals(before, ids())
        assertEquals(saved, layout())
    }

    private fun bindButton(): AccessibilityNodeInfo? {
        val root = automation.rootInActiveWindow ?: return null
        if (root.packageName == app.packageName) return null
        return root.findAccessibilityNodeInfosByViewId("android:id/button1").firstOrNull()
    }

    @Test
    fun u3_4_denialCleansIdAndApprovalBinds() {
        val service = automation.serviceInfo
        val flags = service.flags
        try {
            service.flags = flags or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
            automation.serviceInfo = service
            checkBindDialog()
        } finally {
            service.flags = flags
            automation.serviceInfo = service
        }
    }

    private fun checkBindDialog() {
        bindPermission(false)
        val before = ids()
        pickAt(0, 0)
        select(both)
        awaitSystem("연결 허락 창", ::bindButton) { it != null }
        assertEquals(before.size + 1, ids().size)
        press(GLOBAL_ACTION_BACK)
        awaitLauncherFocus()
        awaitSystem("거절한 ID 삭제", ::ids) { it == before }
        assertEquals(WidgetLayout(), layout())
        select(both)
        awaitSystem("연결 허락 창", ::bindButton) { it?.isEnabled == true }
        assertTrue(requireNotNull(bindButton()).performAction(AccessibilityNodeInfo.ACTION_CLICK))
        awaitLauncherFocus()
        val widget = placed()
        assertEquals(before + widget.id, ids())
        text(widget.id, "Widget ${widget.id}")
    }

    @Test
    fun u3_6_7_9_tapsScrollAndPagerKeepTheSameView() {
        pickAt(0, 0)
        select(scrolling)
        val id = placed().id
        text(id, "Taps 0")
        val original = requireNotNull(inspect(id) { it })
        val widget = rule.onNodeWithTag("widget:$id")
        val buttonY = requireNotNull(inspect(id) { view ->
            val button = view.descendants.filterIsInstance<android.widget.Button>().first()
            view.paddingTop + button.height / 2f
        })
        widget.performTouchInput { click(Offset(center.x, buttonY)) }
        text(id, "Taps 1")
        fun position() = inspect(id) { it.descendants.filterIsInstance<ListView>().first().firstVisiblePosition }
        widget.performTouchInput { swipe(Offset(center.x, height * 0.9f), center, 600) }
        awaitSystem("목록 스크롤", ::position) { it != null && it > 0 }
        automation.waitForIdle(500, 15_000)
        val scrolled = position()
        widget.performTouchInput { swipe(Offset(width * 0.95f, buttonY), Offset(0f, buttonY)) }
        folder(0)
        allApps()
        rule.onNodeWithTag("widget:$id").assertDoesNotExist()
        rule.onRoot().performTouchInput { swipeRight() }
        folder(0)
        openWidgets()
        text(id, "Taps 1")
        assertSame(original, inspect(id) { it })
        assertEquals(scrolled, position())
        widget.performTouchInput { click(Offset(center.x, buttonY)) }
        text(id, "Taps 2")
        assertTrue(app.appRepository.launch(settings.target))
        foreground(settings.target.app.packageName)
        home()
        openWidgets()
        text(id, "Taps 2")
        widget.performTouchInput { click(Offset(center.x, buttonY)) }
        text(id, "Taps 3")
    }

    @Test
    fun pendingCommitRejectsSecondStartAndCleansUpOnFailure() {
        val before = ids()
        val provider = runBlocking { loadWidgetChoices(app) }.first { it.widgetLabel == "테스트 가로세로" }.info
        val activity = requireNotNull(launcher())
        val result = CompletableDeferred<Boolean>()
        try {
            rule.runOnUiThread {
                val bridge = WidgetHost(activity, {}, {})
                val adder = WidgetAdder(activity, bridge, null, { result.await() }, { error("추가 실패") })
                adder.start(provider, CellRect(0, 0, 2, 2))
                val pending = requireNotNull(adder.pending)
                adder.start(provider, CellRect(2, 2, 2, 2))
                assertSame(pending, adder.pending)
                assertEquals(before + pending.id, ids())
            }
        } finally {
            result.complete(false)
        }
        awaitSystem("저장 거절 ID 삭제", ::ids) { it == before }
    }

    @Test
    fun u3_11_writeFailureReleasesIdAndAllowsRetry() {
        val before = ids()
        pickAt(0, 0)
        val scratch = File(app.filesDir, "widget_layout.json.tmp")
        assertTrue(scratch.mkdir())
        try {
            select(both)
            awaitCompose { rule.onNodeWithText("저장하지 못했습니다. 다시 시도해 주세요.").isDisplayed() }
            awaitSystem("저장 실패 ID 삭제", ::ids) { it == before }
            assertEquals(WidgetLayout(), layout())
            choices.assertIsDisplayed()
        } finally {
            if (scratch.isDirectory) assertTrue(scratch.delete())
        }
        select(both)
        assertEquals(before + placed().id, ids())
    }
}
