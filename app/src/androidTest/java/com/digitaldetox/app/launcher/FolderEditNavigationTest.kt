package com.digitaldetox.app.launcher

import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isNotEnabled
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.digitaldetox.app.core.AppEntry
import com.digitaldetox.app.core.HomeLayout
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FolderEditNavigationTest : LauncherTestBase() {
    private val scratch get() = File(app.filesDir, "home_layout.json.tmp")

    @After
    fun removeScratchDirectory() {
        if (scratch.isDirectory) assertTrue(scratch.delete())
    }

    private fun visibleTexts(root: AccessibilityNodeInfo?): List<String> = buildList {
        fun visit(node: AccessibilityNodeInfo?) {
            if (node == null) return
            if (node.isVisibleToUser) node.text?.let { add(it.toString()) }
            for (index in 0 until node.childCount) visit(node.getChild(index))
        }
        visit(root)
    }

    private fun visible(text: String) {
        awaitCompose { rule.onNodeWithText(text).isDisplayed() }
    }

    private fun edit(number: Int = 1) {
        box.performTouchInput { longClick(Offset(center.x, height * 0.1f)) }
        visible("폴더 $number")
    }

    private fun button(text: String) {
        rule.onNodeWithText(text).performScrollTo().assertIsDisplayed().performClick()
    }

    private fun search(entry: AppEntry) = rule.onNode(
        hasClickAction() and hasText(entry.label) and !hasSetTextAction(),
    ).also {
        awaitCompose { field.isDisplayed() }
        field.performTextInput(entry.label)
        awaitCompose { it.isDisplayed() }
    }

    private fun menu(entry: AppEntry) {
        allApps()
        search(entry).performTouchInput { longClick() }
        visible("앱 정보")
    }

    private fun awaitDialogClosed(label: String) {
        awaitCompose { rule.onAllNodesWithText(label).fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithText(label).assertDoesNotExist()
        awaitLauncherFocus()
    }

    private fun awaitEditorRows(vararg names: String) {
        // 설치되지 않은 첫 항목도 이동 및 삭제 버튼을 한 줄씩 차지한다.
        awaitCompose {
            val rows = rule.onAllNodesWithText("빼기").fetchSemanticsNodes()
            val labels = rule.onAllNodes(hasText(settings.label) or hasText(other.label))
                .fetchSemanticsNodes().sortedBy { it.boundsInRoot.top }
            rows.size == names.size + 1 &&
                labels.map { it.config[SemanticsProperties.Text].single().text } == names.toList()
        }
    }

    @Test
    fun u5_1_nameAndEmptySpaceEditShownFolderWithoutLaunching() {
        rule.onNode(inBox and hasText(settings.label)).performTouchInput { longClick() }
        visible("폴더 1")
        automation.waitForIdle(500, 15_000)
        foreground(app.packageName)
        button("완료")
        folder(0)
        box.performTouchInput { swipeUp() }
        folder(1)
        edit(2)
        visible(other.label)
        foreground(app.packageName)
        button("완료")
        folder(1)
    }

    @Test
    fun u5_2_addReorderAndRemovePersistAndMatchHome() {
        val initial = stored().folders.first()
        val missing = initial.items.first()
        edit()
        button("앱 담기")
        visible("폴더 1에 담기 (2/6)")
        search(other).performClick()
        visible("폴더 1에 담기 (3/6)")
        rule.onNode(hasClickAction() and hasText(other.label) and !hasSetTextAction()).assertIsNotEnabled()
        stored("첫 폴더에 ${other.label} 추가") { it.folders.first().items == initial.items + other.target }
        rule.onNodeWithText("완료").performClick()
        awaitKeyboardHidden()
        visible("폴더 1")
        awaitLauncherFocus()
        awaitEditorRows(settings.label, other.label)
        rule.onAllNodesWithText("위로")[2].performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
        stored("${other.label} 위로 이동") {
            it.folders.first().items == listOf(missing, other.target, settings.target)
        }
        awaitEditorRows(other.label, settings.label)
        button("완료")
        folder(0)
        val names = rule.onAllNodes(inBox and hasClickAction()).fetchSemanticsNodes()
            .sortedBy { it.boundsInRoot.top }
            .map { it.config[SemanticsProperties.Text].single().text }
        assertEquals(listOf(other.label, settings.label), names)
        edit()
        awaitEditorRows(other.label, settings.label)
        rule.onAllNodesWithText("빼기")[1].performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
        stored("${other.label} 제거 후 원래 순서 복원") { it.folders.first() == initial }
        awaitEditorRows(settings.label)
        button("완료")
        folder(0)
        rule.onAllNodes(inBox and hasClickAction()).assertCountEquals(1)
        rule.onNode(inBox and hasText(other.label)).assertDoesNotExist()
    }

    @Test
    fun u5_2_sixthSaveReturnsFromPickerAutomatically() {
        val initial = stored().folders.first()
        val extras = requireNotNull(app.appRepository.apps.value)
            .distinctBy { it.label }.filter { it.target !in initial.items }.take(4)
        assertEquals(4, extras.size)
        updateLayout("앱 다섯 개 준비") { layout ->
            val full = initial.copy(items = initial.items + extras.take(3).map { it.target })
            HomeLayout(listOf(full) + layout.folders.drop(1))
        }
        awaitCompose { rule.onNode(inBox and hasText(extras.first().label)).isDisplayed() }
        edit()
        button("앱 담기")
        visible("폴더 1에 담기 (5/6)")
        search(extras.last()).performClick()
        visible("폴더 1")
        awaitKeyboardHidden()
        awaitCompose {
            rule.onAllNodes(hasText("앱 담기") and isNotEnabled()).fetchSemanticsNodes().size == 1
        }
        rule.onNodeWithText("앱 담기").assertIsNotEnabled()
        assertEquals(initial.items + extras.map { it.target }, stored().folders.first().items)
    }

    @Test
    fun u5_3_folderChangesFollowEditedIdOnHomeAndDots() {
        val original = stored()
        edit()
        button("폴더 추가")
        visible("폴더 3")
        val added = stored().folders.last()
        assertTrue(added.items.isEmpty())
        button("폴더 위로")
        visible("폴더 2")
        assertEquals(listOf(original.folders.first(), added, original.folders.last()), stored().folders)
        button("완료")
        visible("길게 눌러 앱 담기")
        val dots = rule.onAllNodesWithTag("folderDot")
        dots.assertCountEquals(3)
        dots[1].assertIsSelected()
        box.performTouchInput { swipeUp() }
        awaitCompose { rule.onNode(inBox and hasText(other.label)).isDisplayed() }
        dots[2].assertIsSelected()
        box.performTouchInput { swipeDown() }
        visible("길게 눌러 앱 담기")
        edit(2)
        button("폴더 삭제")
        visible(other.label)
        assertEquals(original, stored())
        button("폴더 삭제")
        visible("삭제")
        assertEquals(original, stored())
        awaitLauncherFocus(dialog = true)
        rule.onNodeWithText("삭제").performClick()
        visible("폴더 1")
        assertEquals(original.folders.take(1), stored().folders)
        button("폴더 삭제")
        visible("삭제")
        awaitLauncherFocus(dialog = true)
        rule.onNodeWithText("삭제").performClick()
        val replacement = stored("마지막 폴더 삭제 후 빈 폴더 생성") {
            it.folders.singleOrNull()?.items?.isEmpty() == true
        }.folders.single()
        assertNotEquals(original.folders.first().id, replacement.id)
        awaitCompose {
            rule.onNodeWithText("폴더 1").isDisplayed() &&
                rule.onAllNodesWithText("빼기").fetchSemanticsNodes().isEmpty()
        }
        button("완료")
        visible("길게 눌러 앱 담기")
        dots.assertCountEquals(1)
        dots[0].assertIsSelected()
    }

    @Test
    fun u5_5_menuAddsToChosenFolderAndCloses() {
        menu(settings)
        visible("폴더에 담기")
        awaitLauncherFocus(dialog = true)
        rule.onNodeWithText("폴더에 담기").performClick()
        visible("폴더 2 (1/6)")
        awaitLauncherFocus(dialog = true)
        rule.onNodeWithText("폴더 2 (1/6)").performClick()
        awaitCompose {
            rule.onAllNodesWithText("폴더 2 (", substring = true).fetchSemanticsNodes().isEmpty()
        }
        stored("두 번째 폴더에 설정 추가") { it.folders[1].items == listOf(other.target, settings.target) }
        rule.onNodeWithText("폴더 2 (", substring = true).assertDoesNotExist()
        rule.onNodeWithText("앱 정보").assertDoesNotExist()
        home()
        box.performTouchInput { swipeUp() }
        folder(1)
        rule.onNode(inBox and hasText(settings.label)).assertIsDisplayed()
    }

    @Test
    fun u5_6_appInfoOpensSystemDetailsForSelectedApp() {
        val clock = requireNotNull(app.appRepository.apps.value)
            .first { it.target.app.packageName == "com.google.android.deskclock" }
        val settingsPackage = settings.target.app.packageName
        val resources = app.packageManager.getResourcesForApplication(settingsPackage)
        val forceStopId = resources.getIdentifier("force_stop", "string", settingsPackage)
        assertNotEquals(0, forceStopId)
        val forceStop = resources.getString(forceStopId)
        menu(clock)
        awaitLauncherFocus(dialog = true)
        rule.onNodeWithText("앱 정보").performClick()
        awaitSystem("설정 앱 정보 화면 ${clock.label}, $forceStop", {
            val root = automation.rootInActiveWindow
            root?.packageName?.toString() to visibleTexts(root)
        }) { (active, texts) ->
            active == settingsPackage && clock.label in texts &&
                texts.any { it.equals(forceStop, ignoreCase = true) }
        }
        home()
    }

    @Test
    fun u5_1_homeClearsEditorPickerConfirmationAndMenu() {
        box.performTouchInput { swipeUp() }
        folder(1)
        edit(2)
        home()
        edit()
        button("앱 담기")
        visible("폴더 1에 담기 (2/6)")
        field.performTextInput("query")
        home()
        edit()
        button("폴더 삭제")
        visible("삭제")
        home()
        rule.onNodeWithText("삭제").assertDoesNotExist()
        menu(other)
        home()
        rule.onNodeWithText("앱 정보").assertDoesNotExist()
        allApps()
        rule.onNodeWithText("앱 정보").assertDoesNotExist()
        assertEquals("", field.fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
    }

    @Test
    fun u5_1_backClosesOneLevelAtATimeAndKeepsSearchSeparate() {
        menu(other)
        visible("폴더에 담기")
        awaitLauncherFocus(dialog = true)
        rule.onNodeWithText("폴더에 담기").performClick()
        visible("폴더 1 (2/6)")
        back(dialog = true)
        visible("앱 정보")
        back(dialog = true)
        awaitDialogClosed("앱 정보")
        awaitCompose { field.isDisplayed() }
        field.assertIsDisplayed()
        awaitKeyboardHidden()
        back()
        folder(0)
        edit()
        button("폴더 삭제")
        visible("삭제")
        back(dialog = true)
        awaitDialogClosed("삭제")
        visible("폴더 1")
        button("앱 담기")
        visible("폴더 1에 담기 (2/6)")
        assertEquals("", field.fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        back()
        visible("폴더 1")
        back()
        folder(0)
        allApps()
        assertEquals(other.label, field.fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
    }

    @Test
    fun u5_3_failedSaveShowsMessageKeepsLayoutAndAllowsRetry() {
        val original = stored()
        edit()
        assertTrue(scratch.mkdir())
        button("폴더 추가")
        visible("저장하지 못했습니다. 다시 시도해 주세요.")
        visible("폴더 1")
        foreground(app.packageName)
        assertEquals(original, stored())
        removeScratchDirectory()
        button("폴더 추가")
        visible("폴더 3")
        assertEquals(original.folders, stored().folders.dropLast(1))
    }
}
