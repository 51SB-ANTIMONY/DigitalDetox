package com.digitaldetox.app.launcher

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.digitaldetox.app.core.AppEntry
import com.digitaldetox.app.core.AppId
import com.digitaldetox.app.core.Folder
import com.digitaldetox.app.core.LaunchTarget
import com.digitaldetox.app.core.sortApps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AllAppsScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val inList = hasAnyAncestor(hasScrollToIndexAction())
    private val row = inList and hasClickAction()

    private fun app(label: String, id: Int, serial: Long = 0L) =
        AppEntry(LaunchTarget(AppId("test.app$id", serial), "test.app$id.Main"), label)

    private fun show(
        apps: List<AppEntry>,
        folders: List<Folder> = emptyList(),
        picking: Folder? = null,
        onAdd: (String, LaunchTarget) -> Unit = { _, _ -> },
        onLaunch: (LaunchTarget) -> Unit = {},
    ) {
        val query = mutableStateOf("")
        composeRule.setContent {
            DetoxTheme {
                AllAppsScreen(
                    apps = apps,
                    query = query.value,
                    onQueryChange = { query.value = it },
                    onLaunch = onLaunch,
                    folders = folders,
                    picker = picking?.let { folder ->
                        folderPicker(folder, folders.indexOf(folder) + 1, { onAdd(folder.id, it) }, {})
                    },
                    onAdd = onAdd,
                    onInfo = {},
                )
            }
        }
    }

    private fun visibleNames() = composeRule.onAllNodes(row).fetchSemanticsNodes()
        .filter { it.boundsInRoot.height > 0 }
        .sortedBy { it.boundsInRoot.top }
        .map { it.config[SemanticsProperties.Text].single().text }

    @Test
    fun u2_1_showsSortedNamesAndScrollsToLastApp() {
        val apps = sortApps(List(60) { index ->
            val prefix = listOf("Zoom", "1Password", "갤러리")[index % 3]
            app("$prefix $index", index)
        })
        val names = apps.map { it.label }
        show(apps)

        val first = visibleNames()
        assertTrue(first.size in 2 until apps.size)
        assertEquals(names.take(first.size), first)

        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(apps.lastIndex)
        composeRule.onNodeWithText(names.last()).assertIsDisplayed()
        val last = visibleNames()
        assertTrue(last.size >= 2)
        assertEquals(names.takeLast(last.size), last)
    }

    @Test
    fun u2_2_rowsContainOnlyNamesAndScreenHasNoImages() {
        val apps = listOf(app("전화", 1), app("ChatGPT", 2), app("1Password", 3))
        show(apps)

        val rows = composeRule.onAllNodes(row)
        rows.assertCountEquals(apps.size)
        apps.forEachIndexed { index, app ->
            rows[index].assertTextEquals(app.label)
        }
        val text = SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)
        composeRule.onAllNodes(inList and text, useUnmergedTree = true).assertCountEquals(apps.size)
        val image = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Image)
        val description = SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription)
        composeRule.onAllNodes(image or description, useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun u2_3_filtersWhileTypingAndRestoresAllAppsOnClear() {
        val apps = listOf(app("메모", 1), app("ChatGPT", 2), app("Zoom", 3), app("My Chat", 4))
        val names = apps.map { it.label }
        show(apps)
        assertEquals(names, visibleNames())

        val field = composeRule.onNode(hasSetTextAction())
        field.performTextInput("c HAT")
        assertEquals(listOf("ChatGPT", "My Chat"), visibleNames())
        composeRule.onNodeWithText("메모").assertDoesNotExist()
        composeRule.onNodeWithText("Zoom").assertDoesNotExist()

        field.performTextClearance()
        assertEquals(names, visibleNames())
    }

    @Test
    fun u2_4_tappingSameNameLaunchesEachProfilesTargetExactlyOnce() {
        val personal = app("전화", 1)
        val work = app("전화", 1, serial = 10L)
        val launches = mutableListOf<LaunchTarget>()
        show(listOf(personal, work)) { launches.add(it) }

        val names = composeRule.onAllNodesWithText("전화")
        names.assertCountEquals(2)
        names[1].performClick()
        composeRule.runOnIdle { assertEquals(listOf(work.target), launches) }
        names[0].performClick()
        composeRule.runOnIdle { assertEquals(listOf(work.target, personal.target), launches) }
    }

    @Test
    fun u4_searchHeightIsStableForHintLatinAndKorean() {
        val query = mutableStateOf("")
        val scale = mutableStateOf(1f)
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale.value)) {
                DetoxTheme {
                    AllAppsScreen(
                        emptyList(), query.value, { query.value = it }, {}, emptyList(), { _, _ -> }, {},
                    )
                }
            }
        }
        val field = composeRule.onNode(hasSetTextAction())
        fun height() = field.fetchSemanticsNode().boundsInRoot.height
        for (fontScale in listOf(1f, 1.3f)) {
            composeRule.runOnIdle {
                scale.value = fontScale
                query.value = ""
            }
            composeRule.onNodeWithText("검색").assertIsDisplayed()
            val empty = height()
            field.performTextInput("ChatGPT")
            field.assertTextEquals("ChatGPT")
            assertEquals(empty, height(), 0f)
            field.performTextClearance()
            field.performTextInput("전화")
            field.assertTextEquals("전화")
            assertEquals(empty, height(), 0f)
        }
    }

    @Test
    fun u5_5_longPressOffersInfoAndOnlyEligibleFoldersWithoutLaunching() {
        val entry = app("지도", 1)
        val folders = listOf(
            Folder("full", List(10) { app("앱", it + 2).target }),
            Folder("duplicate", listOf(entry.target)),
            Folder("free"),
        )
        val added = mutableListOf<Pair<String, LaunchTarget>>()
        val launches = mutableListOf<LaunchTarget>()
        show(listOf(entry), folders, onAdd = { id, target -> added.add(id to target) }) { launches.add(it) }
        composeRule.onNodeWithText("지도").performTouchInput { longClick() }
        composeRule.onNodeWithText("앱 정보").assertIsDisplayed()
        composeRule.onNodeWithText("폴더에 담기").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("폴더1 (10/10) · 가득 참").assertIsNotEnabled()
        composeRule.onNodeWithText("폴더2 (1/10) · 이미 담김").assertIsNotEnabled()
        composeRule.onNodeWithText("폴더3 (0/10)").assertIsEnabled().performClick()
        composeRule.onNodeWithText("폴더3 (0/10)").assertDoesNotExist()
        composeRule.runOnIdle {
            assertTrue(launches.isEmpty())
            assertEquals(listOf("free" to entry.target), added)
        }
    }

    @Test
    fun u5_2_pickerDisablesStoredAppsAndHasNoMenu() {
        val apps = listOf(app("전화", 1), app("메모", 2))
        val folder = Folder("first", listOf(apps.first().target))
        val added = mutableListOf<LaunchTarget>()
        show(apps, listOf(folder), folder, { _, target -> added.add(target) }) { error("실행됨") }
        composeRule.onNodeWithText("폴더1에 담기 (1/10)").assertIsDisplayed()
        composeRule.onNodeWithText("전화").assertIsNotEnabled().performTouchInput { longClick() }
        composeRule.onNodeWithText("메모").assertIsEnabled().performClick()
        composeRule.runOnIdle { assertEquals(listOf(apps.last().target), added) }
        composeRule.onNodeWithText("메모").performTouchInput { longClick() }
        composeRule.onNodeWithText("폴더에 담기").assertDoesNotExist()
        composeRule.onNodeWithText("앱 정보").assertDoesNotExist()
    }
}
