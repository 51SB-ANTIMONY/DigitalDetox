package com.digitaldetox.app.launcher

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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

@RunWith(AndroidJUnit4::class)
class FolderEditScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val entries = List(6) { AppEntry(LaunchTarget(AppId("test.$it", 0L), "Main"), "앱 $it") }
    private var installed by mutableStateOf<List<AppEntry>?>(entries)
    private var folder by mutableStateOf(Folder("first", entries.map { it.target }))
    private var count by mutableStateOf(10)
    private var index by mutableStateOf(0)
    private var confirming by mutableStateOf(false)
    private var deletes = 0
    private var removed: LaunchTarget? = null

    private fun show(scale: Float = 1f) {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                DetoxTheme {
                    FolderEditScreen(
                        folder = folder,
                        index = index,
                        folderCount = count,
                        apps = installed,
                        confirming = confirming,
                        onConfirmChange = { confirming = it },
                        onMoveApp = { _, _ -> },
                        onRemoveApp = { removed = it },
                        onPick = {},
                        onAddFolder = {},
                        onMoveFolder = {},
                        onDelete = { deletes++ },
                        onDone = {},
                    )
                }
            }
        }
    }

    @Test
    fun u5_4_limitsAndMoveButtonsFollowCurrentPositions() {
        show()
        rule.onNodeWithText("앱 담기").assertIsNotEnabled()
        rule.onNodeWithText("폴더 추가").assertIsNotEnabled()
        rule.onNodeWithText("폴더 위로").assertIsNotEnabled()
        rule.onNodeWithText("폴더 아래로").assertIsEnabled()
        val up = rule.onAllNodesWithText("위로")
        val down = rule.onAllNodesWithText("아래로")
        up[0].assertIsNotEnabled()
        down[0].assertIsEnabled()
        up[5].assertIsEnabled()
        down[5].assertIsNotEnabled()
        rule.runOnIdle {
            count = 9
            index = 8
            folder = folder.copy(items = folder.items.dropLast(1))
        }
        rule.onNodeWithText("앱 담기").assertIsEnabled()
        rule.onNodeWithText("폴더 추가").assertIsEnabled()
        rule.onNodeWithText("폴더 위로").assertIsEnabled()
        rule.onNodeWithText("폴더 아래로").assertIsNotEnabled()
    }

    @Test
    fun u5_3_onlyStoredItemsRequireDeleteConfirmation() {
        installed = emptyList()
        show()
        val delete = rule.onNodeWithText("폴더 삭제")
        delete.performScrollTo().performClick()
        rule.onNodeWithText("취소").assertIsDisplayed().performClick()
        rule.runOnIdle { assertEquals(0, deletes) }
        delete.performClick()
        rule.onNodeWithText("삭제").assertIsDisplayed().performClick()
        rule.runOnIdle {
            assertEquals(1, deletes)
            folder = Folder("empty")
        }
        delete.performScrollTo().performClick()
        rule.onNodeWithText("삭제").assertDoesNotExist()
        rule.runOnIdle { assertEquals(2, deletes) }
    }

    @Test
    fun u5_8_missingAppCanBeRemovedButIsNotMarkedDuringLoading() {
        installed = null
        folder = folder.copy(items = folder.items.take(1))
        show()
        rule.onNodeWithText("설치 안 됨", substring = true).assertDoesNotExist()
        rule.runOnIdle { installed = emptyList() }
        rule.onNodeWithText("설치 안 됨\ntest.0").assertIsDisplayed()
        rule.onNodeWithText("빼기").performClick()
        rule.runOnIdle { assertEquals(entries.first().target, removed) }
    }

    @Test
    fun u5_4_allControlsReachableAtLargeFontScale() {
        show(1.3f)
        entries.forEach { rule.onNodeWithText(it.label).performScrollTo().assertIsDisplayed() }
        val buttons = rule.onAllNodes(hasClickAction())
        assertEquals(24, buttons.fetchSemanticsNodes().size)
        repeat(24) {
            val bounds = buttons[it].performScrollTo().assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue(bounds.bottom - bounds.top >= 47.5.dp)
        }
    }
}
