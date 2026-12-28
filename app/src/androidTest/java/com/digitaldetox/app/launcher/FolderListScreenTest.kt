package com.digitaldetox.app.launcher

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.digitaldetox.app.core.AppId
import com.digitaldetox.app.core.Folder
import com.digitaldetox.app.core.LaunchTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FolderListScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val ids = List(10) { "id$it" }
    private val filled = Folder(ids.first(), listOf(LaunchTarget(AppId("missing", 0L), "Main")))
    private var folders by mutableStateOf(listOf(Folder(ids[1]), filled))
    private var confirming by mutableStateOf<String?>(null)
    private var deleted: String? = null

    private fun show() {
        rule.setContent {
            EditTestArea {
                FolderListScreen(
                    folders = folders,
                    numbering = ids,
                    confirming = confirming,
                    onConfirmChange = { confirming = it },
                    onOpen = {},
                    onMove = { _, _ -> },
                    onDelete = { deleted = it },
                    onAdd = { folders = folders + Folder(ids[folders.size]) },
                    onDone = {},
                )
            }
        }
    }

    @Test
    fun v4_1_3_heldNumbersAndMoveLimitsFollowRows() {
        show()
        rule.onNodeWithText("폴더 목록").assertIsDisplayed()
        rule.onNodeWithContentDescription("폴더2 위로").assertTextEquals("▲").assertIsNotEnabled()
        rule.onNodeWithContentDescription("폴더2 아래로").assertTextEquals("▼").assertIsEnabled()
        rule.onNodeWithContentDescription("폴더1 위로").assertIsEnabled()
        rule.onNodeWithContentDescription("폴더1 아래로").assertIsNotEnabled()
        rule.onNodeWithContentDescription("폴더1 삭제").assertTextEquals("−")
        val last = rule.onNodeWithText("폴더1").getUnclippedBoundsInRoot()
        val add = rule.onNodeWithText("폴더 추가").getUnclippedBoundsInRoot()
        val done = rule.onNodeWithText("완료").getUnclippedBoundsInRoot()
        assertTrue(add.top > last.bottom && add.top - last.bottom < 48.dp)
        assertEquals(add.top, done.top)
        assertTrue(add.right < done.left)
    }

    @Test
    fun v4_4_onlyStoredItemsRequireConfirmation() {
        show()
        val remove = rule.onNodeWithContentDescription("폴더1 삭제")
        remove.performClick()
        rule.onNodeWithText("취소").performClick()
        rule.runOnIdle { assertNull(deleted) }
        remove.performClick()
        rule.onNodeWithText("삭제").performClick()
        rule.runOnIdle { assertEquals(filled.id, deleted) }
        rule.onNodeWithContentDescription("폴더2 삭제").performClick()
        rule.onNodeWithText("삭제").assertDoesNotExist()
        rule.runOnIdle { assertEquals(ids[1], deleted) }
    }

    @Test
    fun v4_5_6_addScrollsToEndAndOnlyRowsScroll() {
        folders = ids.take(9).map { Folder(it) }
        show()
        val add = rule.onNodeWithText("폴더 추가")
        add.assertIsEnabled().performClick()
        add.assertIsNotEnabled()
        rule.onNodeWithText("폴더10").assertIsDisplayed()
        for (number in 1..10) {
            rule.onNodeWithText("폴더$number").performScrollTo().checkTarget()
            for (action in listOf("위로", "아래로", "삭제")) {
                rule.onNodeWithContentDescription("폴더$number $action").checkTarget()
            }
            rule.onNodeWithText("폴더 목록").assertIsDisplayed()
            add.checkTarget()
            rule.onNodeWithText("완료").checkTarget()
        }
    }
}
