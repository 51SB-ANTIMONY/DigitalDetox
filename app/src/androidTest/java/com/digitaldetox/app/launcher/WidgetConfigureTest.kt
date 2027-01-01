package com.digitaldetox.app.launcher

import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.runner.lifecycle.Stage
import com.digitaldetox.app.core.CellRect
import com.digitaldetox.app.core.PlacedWidget
import com.digitaldetox.app.core.WidgetLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetConfigureTest : WidgetTestBase() {
    private fun button(label: String) = automation.rootInActiveWindow
        ?.findAccessibilityNodeInfosByText(label)?.firstOrNull {
            it.packageName == instrumentation.context.packageName && it.text.toString() == label && it.isClickable
        }

    private fun configure(col: Int = 0): Int {
        val before = ids()
        pickAt(col, 0)
        select("테스트 설정 · 2×2")
        foreground(instrumentation.context.packageName)
        awaitSystem("설정 화면", { button("확인") != null }) { it }
        return (ids() - before).single()
    }

    private fun clickButton(label: String) {
        assertTrue(requireNotNull(button(label)).performAction(AccessibilityNodeInfo.ACTION_CLICK))
        awaitLauncherFocus()
    }

    @Test
    fun u4_1_onlyConfirmationCommitsTheConfiguredWidget() {
        val id = configure()
        assertEquals(WidgetLayout(), layout())
        clickButton("확인")
        assertEquals(PlacedWidget(id, CellRect(0, 0, 2, 2)), placed())
    }

    @Test
    fun u4_2_cancelBackAndHomeReleaseThePendingId() {
        val before = ids()
        for (action in listOf("취소", "뒤로", "홈")) {
            configure()
            when (action) {
                "취소" -> clickButton(action)
                "뒤로" -> press(GLOBAL_ACTION_BACK)
                "홈" -> home()
            }
            awaitLauncherFocus()
            if (action != "홈") {
                awaitCompose { choices.isDisplayed() }
                back()
            } else {
                openWidgets()
            }
            awaitSystem("설정 취소 ID 삭제", ::ids) { it == before }
            assertEquals(WidgetLayout(), layout())
        }
    }

    @Test
    fun u4_3_recreationUnderConfigureCommitsExactlyOnce() {
        val before = ids()
        val activity = requireNotNull(launcher())
        val id = configure()
        rule.runOnUiThread { activity.recreate() }
        awaitSystem("이전 홈 종료", { rule.runOnUiThread { activity.isDestroyed } }) { it }
        assertEquals(before + id, ids())
        clickButton("확인")
        assertEquals(id, placed().id)
        assertEquals(listOf(id), layout().widgets.map { it.id })
        assertEquals(before + id, ids())
    }

    @Test
    fun u4_4_restartRemovesOnlyTheOrphan() {
        pickAt(0, 0)
        select("테스트 가로세로 · 2×2")
        val first = placed()
        val pending = configure(3)
        awaitSystem("홈 중지", { launcher(Stage.STOPPED) }) { it != null }
        val keep = ids()
        val orphan = host.allocateAppWidgetId()
        assertEquals(keep + orphan, ids())
        clickButton("확인")
        awaitSystem("고아 ID 삭제", ::ids) { it == keep }
        assertEquals(pending, placed(2).id)
        assertEquals(listOf(first.id, pending), layout().widgets.map { it.id })
    }

    @Test
    fun u4_8_missingConfigurationReportsFailureAndDeletesId() {
        val before = ids()
        val activity = requireNotNull(launcher())
        pickAt(0, 0)
        select("테스트 설정 누락 · 2×2")
        awaitCompose { rule.onNodeWithText("위젯을 추가하지 못했습니다.").isDisplayed() }
        rule.runOnUiThread { assertNull(activity.adder.pending) }
        assertEquals(before, ids())
        assertEquals(WidgetLayout(), layout())
    }
}
