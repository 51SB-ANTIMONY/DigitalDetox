package com.digitaldetox.app.launcher

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.digitaldetox.app.core.AppEntry
import com.digitaldetox.app.core.AppId
import com.digitaldetox.app.core.Folder
import com.digitaldetox.app.core.HomeLayout
import com.digitaldetox.app.core.LaunchTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val apps = listOf("전화", "메모", "ChatGPT", "지도", "은행", "시계", "달력", "사진", "음악", "긴 이름".repeat(60))
        .mapIndexed { i, label -> AppEntry(LaunchTarget(AppId("app.$i", 0L), "Main"), label) }
    private val missing = LaunchTarget(AppId("uninstalled", 0L), "Gone")
    private var installed by mutableStateOf<List<AppEntry>?>(apps)
    private var folders by mutableStateOf<List<Folder>?>(null)
    private val launches = mutableListOf<LaunchTarget>()
    private val box get() = rule.onNodeWithTag("folderBox")
    private val inBox = hasAnyAncestor(hasTestTag("folderBox"))

    private var shortcuts = emptyList<LaunchTarget?>()
    private val picks = mutableListOf<Int>()

    private fun show(scale: Float = 1f, seconds: Boolean = false) {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                DetoxTheme {
                    val pager = rememberPagerState { folders?.size ?: 0 }
                    Box(Modifier.requiredSize(384.dp, 750.dp).testTag("home")) {
                        HomeScreen(
                            layout = folders?.let { HomeLayout(it, shortcuts) },
                            apps = installed,
                            folderPager = pager,
                            showSeconds = seconds,
                            visible = true,
                            onToggleSeconds = {},
                            onEdit = {},
                            onLaunch = { launches.add(it) },
                            onPickShortcut = { picks.add(it) },
                            onShortcutMenu = { error("메뉴 열림") },
                        )
                    }
                }
            }
        }
    }

    private fun assertNames(vararg expected: String) {
        val text = SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)
        val bounds = box.fetchSemanticsNode().boundsInRoot
        val names = rule.onAllNodes(inBox and text, useUnmergedTree = true).fetchSemanticsNodes()
            .filter { node ->
                // 미리 측정한 다음 페이지는 크기가 있어도 아직 배치되지 않을 수 있다.
                generateSequence(node.layoutInfo) { it.parentInfo }.all { it.isPlaced } &&
                    !node.boundsInRoot.intersect(bounds).isEmpty
            }
            .sortedBy { it.boundsInRoot.top }
            .map { it.config[SemanticsProperties.Text].single().text }
        assertEquals(expected.toList(), names)
    }

    @Test
    fun u4_1_onlyInstalledNamesInStoredOrderAndHintOnlyWhenEmpty() {
        show()
        assertNames()
        val empty = Folder("private")
        rule.runOnIdle {
            installed = null
            folders = listOf(empty)
        }
        assertNames()
        rule.runOnIdle { installed = apps }
        assertNames("길게 눌러 편집")
        rule.runOnIdle { folders = listOf(Folder("private", listOf(missing))) }
        assertNames()
        rule.runOnIdle {
            folders = listOf(
                Folder("private", listOf(apps[2].target, missing, apps[0].target)),
                Folder("other", listOf(apps[1].target)),
            )
        }
        assertNames("ChatGPT", "전화")
        rule.onNodeWithText("private").assertDoesNotExist()
        rule.onNodeWithText("폴더1").assertDoesNotExist()
        val image = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Image)
        rule.onAllNodes(image, useUnmergedTree = true).assertCountEquals(0)
        rule.onNodeWithText("전화").performClick()
        rule.runOnIdle { assertEquals(listOf(apps[0].target), launches) }
    }

    @Test
    fun u4_2_u4_3_swipesStopAtEndsAndDotsFollowCurrentFolder() {
        folders = List(3) { Folder("f$it", listOf(apps[it].target)) }
        show()
        fun checkPage(index: Int, count: Int = 3) {
            assertNames(apps[index].label)
            val dots = rule.onAllNodesWithTag("folderDot")
            dots.assertCountEquals(count)
            repeat(count) {
                dots[it].assertIsDisplayed()
                if (it == index) dots[it].assertIsSelected() else dots[it].assertIsNotSelected()
            }
        }
        checkPage(0)
        rule.onNodeWithTag("clock").performTouchInput { swipeUp() }
        checkPage(0)
        for (index in listOf(1, 2, 2)) {
            box.performTouchInput { swipeUp() }
            checkPage(index)
        }
        for (index in listOf(1, 0, 0)) {
            box.performTouchInput { swipeDown() }
            checkPage(index)
        }
        box.performTouchInput { swipeUp() }
        checkPage(1)
        rule.runOnIdle { folders = folders!!.take(1) }
        checkPage(0, 1)
    }

    @Test
    fun v1_6_v3_6_tenRowsAndFourShortcutsAtNormalScale() = checkRows(1f)

    @Test
    fun v1_6_v3_6_tenRowsAndFourShortcutsAtLargeScale() = checkRows(1.3f)

    private fun checkRows(scale: Float) {
        folders = listOf(Folder("full", apps.map { it.target }), Folder("empty"))
        shortcuts = listOf(apps.last().target) + apps.take(3).map { it.target }
        show(scale, seconds = true)
        val bounds = box.getUnclippedBoundsInRoot()
        val rows = rule.onAllNodes(inBox and hasClickAction())
        rows.assertCountEquals(10)
        val home = rule.onNodeWithTag("home").getUnclippedBoundsInRoot()
        val clock = rule.onNodeWithTag("clock").getUnclippedBoundsInRoot()
        assertTrue(clock.top >= home.top && clock.bottom + 23.5.dp <= bounds.top)
        var right = home.left
        val first = rule.onNodeWithTag("shortcut0").getUnclippedBoundsInRoot()
        assertTrue(bounds.bottom + 23.5.dp <= first.top)
        assertEquals(16f, (home.bottom - first.bottom).value, 0.5f)
        repeat(4) { slot ->
            val cell = rule.onNodeWithTag("shortcut$slot").assertIsDisplayed().getUnclippedBoundsInRoot()
            assertEquals(first.top, cell.top)
            assertEquals(first.bottom, cell.bottom)
            assertTrue(cell.top >= home.top && cell.bottom <= home.bottom)
            assertTrue(cell.left >= right && cell.right <= home.right)
            assertTrue(cell.right - cell.left >= 48.dp && cell.bottom - cell.top >= 48.dp)
            assertEquals(82f, (cell.right - cell.left).value, 1f)
            right = cell.right
            val results = mutableListOf<TextLayoutResult>()
            val label = apps.first { it.target == shortcuts[slot] }.label
            val name = hasAnyAncestor(hasTestTag("shortcut$slot")) and hasText(label)
            rule.onNode(name, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            assertEquals(1, results.single().lineCount)
            if (scale == 1f || slot == 0) {
                assertEquals(slot == 0, results.single().isLineEllipsized(0))
            }
        }
        var bottom = bounds.top
        apps.forEachIndexed { index, entry ->
            val row = rows[index].assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue(row.top >= bottom && row.bottom <= bounds.bottom)
            assertTrue(row.left >= bounds.left && row.right <= bounds.right)
            assertTrue(row.bottom - row.top >= 47.5.dp)
            bottom = row.bottom

            val node = rule.onNode(inBox and hasText(entry.label), useUnmergedTree = true)
            val text = node.assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue(text.top >= row.top && text.bottom <= row.bottom)
            val results = mutableListOf<TextLayoutResult>()
            node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            val layout = results.single()
            assertEquals(1, layout.lineCount)
            // 말줄임도 최대 줄 수 초과로 집계될 수 있어 실제 줄의 아래쪽을 확인한다.
            assertTrue(layout.getLineBottom(0) <= layout.size.height)
            assertEquals(index == apps.lastIndex, layout.isLineEllipsized(0))
            if (index != apps.lastIndex) assertFalse(layout.didOverflowHeight)
        }
        box.performTouchInput { swipeUp() }
        assertNames("길게 눌러 편집")
        assertEquals(bounds, box.getUnclippedBoundsInRoot())
    }

    @Test
    fun v1_7_sixRowsEvenOnShorterPages() {
        folders = listOf(Folder("short", listOf(missing)), Folder("six", apps.take(6).map { it.target }))
        show()
        val bounds = box.getUnclippedBoundsInRoot()
        assertEquals(320f, (bounds.bottom - bounds.top).value, 0.5f)
        box.performTouchInput { swipeUp() }
        rule.onAllNodesWithTag("folderDot")[1].assertIsSelected()
        assertEquals(bounds, box.getUnclippedBoundsInRoot())
    }

    @Test
    fun v2_4_fullClockFitsOneLineAtLargeScale() {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.3f)) {
                DetoxTheme {
                    Box(Modifier.requiredSize(384.dp, 750.dp)) { ClockText("12:34:56") {} }
                }
            }
        }
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithTag("clock").assertTextEquals("12:34:56")
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val layout = results.single()
        assertEquals(1, layout.lineCount)
        assertFalse(layout.hasVisualOverflow)
        assertEquals("tnum", layout.layoutInput.style.fontFeatureSettings)
    }

    @Test
    fun v3_1_fourAccessibleEmptyButtonsWithoutIcons() {
        folders = listOf(Folder("empty"))
        show()
        repeat(4) {
            rule.onNodeWithTag("shortcut$it").assertIsEnabled().assertTextEquals("-")
                .assertContentDescriptionEquals("바로가기 ${it + 1} 비어 있음")
        }
        val image = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Image)
        rule.onAllNodes(image, useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun v3_5_loadingMissingAndReinstalledShortcut() {
        shortcuts = listOf(apps.first().target)
        show()
        val cell = rule.onNodeWithTag("shortcut0")
        fun loading() {
            repeat(4) { rule.onNodeWithTag("shortcut$it").assertIsNotEnabled() }
            rule.onNodeWithText("-").assertDoesNotExist()
        }
        loading()
        rule.runOnIdle {
            installed = null
            folders = listOf(Folder("empty"))
        }
        loading()
        rule.runOnIdle { installed = emptyList() }
        cell.assertTextEquals("-").performClick()
        cell.performTouchInput { longClick() }
        rule.runOnIdle {
            assertEquals(listOf(0, 0), picks)
            assertTrue(launches.isEmpty())
            installed = apps
        }
        cell.assertTextEquals("전화")
    }
}
