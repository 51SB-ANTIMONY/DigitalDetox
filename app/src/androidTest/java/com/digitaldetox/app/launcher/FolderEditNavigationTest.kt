package com.digitaldetox.app.launcher

import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isNotEnabled
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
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

    private fun openList() {
        box.performTouchInput { longClick(Offset(center.x, height * 0.1f)) }
        visible("폴더 목록")
    }

    private fun button(text: String) {
        rule.onNodeWithText(text).assertIsDisplayed().performClick()
    }

    private fun action(description: String) {
        rule.onNodeWithContentDescription(description).performScrollTo().assertIsEnabled().performClick()
    }

    private fun edit() {
        openList()
        button("폴더1")
        visible("앱 추가")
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

    @Test
    fun v4_2_nameAndEmptySpaceOpenListWithoutLaunching() {
        rule.onNode(inBox and hasText(settings.label)).performTouchInput { longClick() }
        visible("폴더 목록")
        automation.waitForIdle(500, 15_000)
        foreground(app.packageName)
        button("완료")
        folder(0)
        box.performTouchInput { swipeUp() }
        folder(1)
        openList()
        foreground(app.packageName)
        back()
        folder(1)
        openList()
        button("폴더1")
        visible(settings.label)
        button("완료")
        visible("폴더 목록")
        button("완료")
        folder(0)
    }

    @Test
    fun v4_3_addReorderAndRemovePersistAndMatchHome() {
        val initial = stored().folders.first()
        val missing = initial.items.first()
        edit()
        button("앱 추가")
        visible("폴더1에 담기 (2/10)")
        search(other).performClick()
        visible("폴더1에 담기 (3/10)")
        rule.onNode(hasClickAction() and hasText(other.label) and !hasSetTextAction()).assertIsNotEnabled()
        stored("첫 폴더에 ${other.label} 추가") { it.folders.first().items == initial.items + other.target }
        rule.onNodeWithText("완료").performClick()
        awaitKeyboardHidden()
        visible("폴더1")
        awaitLauncherFocus()
        action("${settings.label} 아래로")
        stored("설정 아래로 이동") { it.folders.first().items == listOf(missing, other.target, settings.target) }
        awaitCompose { rule.onNode(hasContentDescription("${settings.label} 아래로") and isNotEnabled()).isDisplayed() }
        action("${settings.label} 위로")
        stored("설정 위로 이동") { it.folders.first().items == initial.items + other.target }
        awaitCompose { rule.onNode(hasContentDescription("${other.label} 아래로") and isNotEnabled()).isDisplayed() }
        action("${other.label} 위로")
        stored("추가한 앱 위로 이동") { it.folders.first().items == listOf(missing, other.target, settings.target) }
        button("완료")
        visible("폴더 목록")
        button("완료")
        folder(0)
        val names = rule.onAllNodes(inBox and hasClickAction()).fetchSemanticsNodes()
            .sortedBy { it.boundsInRoot.top }
            .map { it.config[SemanticsProperties.Text].single().text }
        assertEquals(listOf(other.label, settings.label), names)
        edit()
        action("${other.label} 빼기")
        stored("앱 제거 후 원래 순서 복원") { it.folders.first() == initial }
        button("완료")
        visible("폴더 목록")
        button("완료")
        folder(0)
        rule.onAllNodes(inBox and hasClickAction()).assertCountEquals(1)
        rule.onNode(inBox and hasText(other.label)).assertDoesNotExist()
    }

    @Test
    fun v4_5_tenthSaveReturnsFromPickerAutomatically() {
        val initial = stored().folders.first()
        val extras = requireNotNull(app.appRepository.apps.value)
            .groupBy { it.label }.values.mapNotNull { it.singleOrNull() }
            .filter { it.target !in initial.items && it.label != other.label }
            .take(8)
        assertEquals(8, extras.size)
        updateLayout("앱 아홉 개 준비") { layout ->
            val full = initial.copy(items = initial.items + extras.take(7).map { it.target })
            HomeLayout(listOf(full) + layout.folders.drop(1))
        }
        awaitCompose { rule.onNode(inBox and hasText(extras.first().label)).isDisplayed() }
        edit()
        button("앱 추가")
        visible("폴더1에 담기 (9/10)")
        search(extras.last()).performClick()
        visible("폴더1")
        awaitKeyboardHidden()
        awaitCompose {
            rule.onAllNodes(hasText("앱 추가") and isNotEnabled()).fetchSemanticsNodes().size == 1
        }
        rule.onNodeWithText("앱 추가").assertIsNotEnabled()
        rule.onNodeWithContentDescription("${extras.last().label} 아래로").assertIsDisplayed().assertIsNotEnabled()
        assertEquals(initial.items + extras.map { it.target }, stored().folders.first().items)
    }

    @Test
    fun v4_numbersSurvivePickerAndRecreationUntilDone() {
        val original = stored().folders
        openList()
        action("폴더2 위로")
        stored("폴더 순서 즉시 저장") { it.folders == original.reversed() }
        awaitCompose { rule.onNode(hasContentDescription("폴더2 위로") and isNotEnabled()).isDisplayed() }
        button("폴더2")
        visible(other.label)
        button("앱 추가")
        visible("폴더2에 담기 (1/10)")
        val activity = requireNotNull(launcher())
        rule.runOnUiThread { activity.recreate() }
        awaitSystem("액티비티 재생성", { launcher() }) { it != null && it !== activity }
        visible("폴더2에 담기 (1/10)")
        back()
        visible("앱 추가")
        visible("폴더2")
        back()
        visible("폴더 목록")
        rule.onNodeWithContentDescription("폴더2 위로").assertIsNotEnabled()
        button("완료")
        visible(other.label)
        rule.onAllNodesWithTag("folderDot")[0].assertIsSelected()
        openList()
        rule.onNodeWithContentDescription("폴더1 위로").assertIsNotEnabled()
        button("폴더1")
        visible(other.label)
    }

    @Test
    fun v4_backAndHomeResetNumbersAfterReordering() {
        openList()
        button("폴더 추가")
        visible("폴더3")
        action("폴더3 위로")
        awaitCompose { rule.onNode(hasContentDescription("폴더2 아래로") and isNotEnabled()).isDisplayed() }
        back()
        folder(0)
        openList()
        rule.onNodeWithContentDescription("폴더3 아래로").assertIsNotEnabled()
        action("폴더3 위로")
        awaitCompose { rule.onNode(hasContentDescription("폴더2 아래로") and isNotEnabled()).isDisplayed() }
        home()
        openList()
        rule.onNodeWithContentDescription("폴더3 아래로").assertIsNotEnabled()
    }

    @Test
    fun v4_3_4_addedFolderStaysOnListAndDeletionSelectsNearest() {
        val original = stored()
        openList()
        button("폴더 추가")
        visible("폴더3")
        visible("폴더 목록")
        val added = stored().folders.last()
        assertTrue(added.items.isEmpty())
        action("폴더2 아래로")
        stored("두 번째 폴더 아래로") {
            it.folders == listOf(original.folders.first(), added, original.folders.last())
        }
        button("폴더3")
        visible("앱 추가")
        button("완료")
        visible("폴더 목록")
        button("완료")
        visible("길게 눌러 편집")
        val dots = rule.onAllNodesWithTag("folderDot")
        dots.assertCountEquals(3)
        dots[1].assertIsSelected()
        openList()
        action("폴더2 삭제")
        stored("빈 폴더 즉시 삭제") { it == original }
        button("폴더 추가")
        visible("폴더4")
        rule.onNodeWithText("폴더2").assertDoesNotExist()
        action("폴더4 삭제")
        stored("추가한 폴더 삭제") { it == original }
        back()
        folder(1)
        openList()
        action("폴더2 삭제")
        visible("삭제")
        assertEquals(original, stored())
        awaitLauncherFocus(dialog = true)
        button("삭제")
        stored("마지막 위치 삭제") { it.folders == original.folders.take(1) }
        awaitDialogClosed("삭제")
        button("완료")
        folder(0)
        openList()
        action("폴더1 삭제")
        visible("삭제")
        awaitLauncherFocus(dialog = true)
        button("삭제")
        val replacement = stored("마지막 폴더 삭제 후 빈 폴더 생성") {
            it.folders.singleOrNull()?.items?.isEmpty() == true
        }.folders.single()
        assertNotEquals(original.folders.first().id, replacement.id)
        awaitDialogClosed("삭제")
        visible("폴더1")
        button("완료")
        visible("길게 눌러 편집")
        dots.assertCountEquals(1)
        dots[0].assertIsSelected()
    }

    @Test
    fun u5_5_menuAddsToChosenFolderAndCloses() {
        menu(settings)
        visible("폴더에 담기")
        awaitLauncherFocus(dialog = true)
        rule.onNodeWithText("폴더에 담기").performClick()
        visible("폴더2 (1/10)")
        awaitLauncherFocus(dialog = true)
        rule.onNodeWithText("폴더2 (1/10)").performClick()
        awaitCompose {
            rule.onAllNodesWithText("폴더2 (", substring = true).fetchSemanticsNodes().isEmpty()
        }
        stored("두 번째 폴더에 설정 추가") { it.folders[1].items == listOf(other.target, settings.target) }
        rule.onNodeWithText("폴더2 (", substring = true).assertDoesNotExist()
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
    fun v4_2_homeClearsEditorPickerConfirmationAndMenu() {
        box.performTouchInput { swipeUp() }
        folder(1)
        openList()
        button("폴더2")
        visible("앱 추가")
        home()
        edit()
        button("앱 추가")
        visible("폴더1에 담기 (2/10)")
        field.performTextInput("query")
        home()
        openList()
        action("폴더1 삭제")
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
    fun v4_2_backClosesOneLevelAtATimeAndKeepsSearchSeparate() {
        menu(other)
        visible("폴더에 담기")
        awaitLauncherFocus(dialog = true)
        rule.onNodeWithText("폴더에 담기").performClick()
        visible("폴더1 (2/10)")
        back(dialog = true)
        visible("앱 정보")
        back(dialog = true)
        awaitDialogClosed("앱 정보")
        awaitCompose { field.isDisplayed() }
        field.assertIsDisplayed()
        awaitKeyboardHidden()
        back()
        folder(0)
        openList()
        action("폴더1 삭제")
        visible("삭제")
        back(dialog = true)
        awaitDialogClosed("삭제")
        visible("폴더 목록")
        button("폴더1")
        button("앱 추가")
        visible("폴더1에 담기 (2/10)")
        assertEquals("", field.fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        back()
        visible("앱 추가")
        back()
        visible("폴더 목록")
        back()
        folder(0)
        allApps()
        assertEquals(other.label, field.fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
    }

    @Test
    fun v4_8_failedSaveShowsMessageKeepsLayoutAndAllowsRetry() {
        val original = stored()
        openList()
        assertTrue(scratch.mkdir())
        button("폴더 추가")
        visible("저장하지 못했습니다. 다시 시도해 주세요.")
        visible("폴더1")
        foreground(app.packageName)
        assertEquals(original, stored())
        removeScratchDirectory()
        button("폴더 추가")
        visible("폴더3")
        assertEquals(original.folders, stored().folders.dropLast(1))
    }
}
