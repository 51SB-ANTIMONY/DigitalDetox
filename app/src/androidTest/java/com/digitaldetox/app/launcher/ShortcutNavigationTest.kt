package com.digitaldetox.app.launcher

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.digitaldetox.app.core.AppEntry
import com.digitaldetox.app.core.setShortcut
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ShortcutNavigationTest : LauncherTestBase() {
    private fun cell(slot: Int) = rule.onNodeWithTag("shortcut$slot")

    private fun visible(label: String) {
        awaitCompose { rule.onNodeWithText(label).isDisplayed() }
    }

    private fun shortcut(slot: Int, label: String) {
        awaitCompose { rule.onNode(hasTestTag("shortcut$slot") and hasText(label)).isDisplayed() }
    }

    private fun search(entry: AppEntry) = rule.onNode(
        hasClickAction() and hasText(entry.label) and !hasSetTextAction(),
    ).also {
        awaitCompose { field.isDisplayed() }
        field.performTextInput(entry.label)
        awaitCompose { it.isDisplayed() }
    }

    private fun prepare() {
        updateLayout("설정 바로가기 준비") { it.setShortcut(2, settings.target) }
        shortcut(2, settings.label)
    }

    private fun menu() {
        cell(2).performTouchInput { longClick() }
        visible("바꾸기")
        awaitLauncherFocus(dialog = true)
    }

    @Test
    fun v3_2_pickFolderAppAndKeepSlotAfterRecreation() {
        cell(2).performClick()
        visible("바로가기3에 넣을 앱")
        search(settings).performClick()
        folder(0)
        shortcut(2, settings.label)
        assertEquals(listOf(null, null, settings.target, null), stored().shortcuts)
        val activity = requireNotNull(launcher())
        rule.runOnUiThread { activity.recreate() }
        awaitSystem("홈 액티비티 재생성", { launcher() }) { it != null && it !== activity }
        folder(0)
        shortcut(2, settings.label)
        for (slot in listOf(0, 1, 3)) cell(slot).assertTextEquals("-")
    }

    @Test
    fun v3_3_launchChangeAndClear() {
        prepare()
        cell(2).performClick()
        foreground(settings.target.app.packageName)
        home()
        menu()
        rule.onNodeWithText("바꾸기").performClick()
        visible("바로가기3에 넣을 앱")
        search(other).assertIsEnabled().performClick()
        shortcut(2, other.label)
        assertEquals(other.target, stored().shortcuts[2])
        menu()
        rule.onNodeWithText("비우기").performClick()
        shortcut(2, "-")
        assertEquals(null, stored().shortcuts[2])
        awaitLauncherFocus()
    }

    @Test
    fun v3_4_onlyOtherSlotsAreDisabled() {
        prepare()
        cell(0).performTouchInput { longClick() }
        visible("바로가기1에 넣을 앱")
        search(settings).assertIsNotEnabled()
        rule.onNodeWithText("취소").performClick()
        shortcut(2, settings.label)
        awaitKeyboardHidden()
        menu()
        rule.onNodeWithText("바꾸기").performClick()
        visible("바로가기3에 넣을 앱")
        search(settings).assertIsEnabled().performClick()
        shortcut(2, settings.label)
    }

    @Test
    fun v3_7_backCancelsHomeResetsAndSwipeOpensAllApps() {
        prepare()
        val original = stored()
        box.performTouchInput { swipeUp() }
        folder(1)
        cell(0).performClick()
        visible("바로가기1에 넣을 앱")
        back()
        folder(1)
        menu()
        back(dialog = true)
        awaitLauncherFocus()
        folder(1)
        menu()
        home()
        box.performTouchInput { swipeUp() }
        folder(1)
        cell(0).performClick()
        visible("바로가기1에 넣을 앱")
        home()
        assertEquals(original, stored())
        cell(2).performTouchInput { swipe(center, Offset(center.x - width * 3f, center.y)) }
        awaitCompose { field.isDisplayed() }
        rule.onNodeWithText("취소").assertDoesNotExist()
    }

    @Test
    fun failedShortcutSaveKeepsPickerOpenForRetry() {
        val original = stored()
        cell(1).performClick()
        visible("바로가기2에 넣을 앱")
        val row = search(settings)
        val scratch = File(app.filesDir, "home_layout.json.tmp")
        assertTrue(scratch.mkdir())
        try {
            row.performClick()
            visible("저장하지 못했습니다. 다시 시도해 주세요.")
            visible("바로가기2에 넣을 앱")
            assertEquals(original, stored())
        } finally {
            if (scratch.isDirectory) assertTrue(scratch.delete())
        }
        row.performClick()
        shortcut(1, settings.label)
    }
}
