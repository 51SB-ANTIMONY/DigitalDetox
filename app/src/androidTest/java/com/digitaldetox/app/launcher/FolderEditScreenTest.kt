package com.digitaldetox.app.launcher

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.digitaldetox.app.core.AppEntry
import com.digitaldetox.app.core.AppId
import com.digitaldetox.app.core.Folder
import com.digitaldetox.app.core.LaunchTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@Composable
internal fun EditTestArea(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.3f)) {
        DetoxTheme { Box(Modifier.requiredSize(384.dp, 750.dp)) { content() } }
    }
}

internal fun SemanticsNodeInteraction.checkTarget() {
    val bounds = assertIsDisplayed().getUnclippedBoundsInRoot()
    assertTrue(bounds.right - bounds.left >= 47.5.dp)
    assertTrue(bounds.bottom - bounds.top >= 47.5.dp)
}

@RunWith(AndroidJUnit4::class)
class FolderEditScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val entries = List(10) {
        AppEntry(LaunchTarget(AppId("test.$it", 0L), "Main"), if (it == 9) "긴 이름".repeat(30) else "앱$it")
    }
    private var installed by mutableStateOf<List<AppEntry>?>(entries)
    private var folder by mutableStateOf(Folder("first", entries.map { it.target }))
    private var removed: LaunchTarget? = null

    private fun show() {
        rule.setContent {
            EditTestArea {
                FolderEditScreen(folder, 5, installed, { _, _ -> }, { removed = it }, {}, {})
            }
        }
    }

    @Test
    fun v4_1_buttonsFollowLastRowAndNamesStayOnOneLine() {
        folder = folder.copy(items = folder.items.takeLast(1))
        show()
        rule.onNodeWithText("폴더5").assertIsDisplayed()
        val results = mutableListOf<TextLayoutResult>()
        val name = rule.onNodeWithText(entries.last().label)
        name.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        assertEquals(1, results.single().lineCount)
        assertTrue(results.single().isLineEllipsized(0))
        val add = rule.onNodeWithText("앱 추가").assertIsEnabled().getUnclippedBoundsInRoot()
        val done = rule.onNodeWithText("완료").getUnclippedBoundsInRoot()
        assertEquals(add.top, done.top)
        assertTrue(add.right < done.left)
        val gap = add.top - name.getUnclippedBoundsInRoot().bottom
        assertTrue(gap > 0.dp && gap < 48.dp)
    }

    @Test
    fun v4_5_6_tenRowsScrollBetweenFixedTitleAndButtons() {
        show()
        rule.onNodeWithText("앱 추가").assertIsNotEnabled()
        rule.onNodeWithContentDescription("앱0 위로").assertIsNotEnabled()
        rule.onNodeWithContentDescription("${entries.last().label} 아래로").assertIsNotEnabled()
        entries.forEach { entry ->
            rule.onNodeWithText(entry.label).performScrollTo().assertIsDisplayed()
            for (action in listOf("위로", "아래로", "빼기")) {
                rule.onNodeWithContentDescription("${entry.label} $action").performScrollTo().checkTarget()
            }
            rule.onNodeWithText("폴더5").assertIsDisplayed()
            rule.onNodeWithText("앱 추가").checkTarget()
            rule.onNodeWithText("완료").checkTarget()
        }
    }

    @Test
    fun v4_7_missingAppCanBeRemovedButIsNotMarkedDuringLoading() {
        installed = null
        folder = folder.copy(items = folder.items.take(1))
        show()
        rule.onNodeWithText("설치 안 됨", substring = true).assertDoesNotExist()
        rule.runOnIdle { installed = emptyList() }
        rule.onNodeWithText("설치 안 됨\ntest.0").assertIsDisplayed()
        rule.onNodeWithContentDescription("설치 안 됨\ntest.0 빼기").performClick()
        rule.runOnIdle { assertEquals(entries.first().target, removed) }
    }
}
