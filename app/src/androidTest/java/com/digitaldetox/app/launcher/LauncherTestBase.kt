package com.digitaldetox.app.launcher

import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK
import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.UserManager
import android.view.View
import android.view.WindowInsets
import android.view.inspector.WindowInspector
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.digitaldetox.app.DetoxApp
import com.digitaldetox.app.core.AppEntry
import com.digitaldetox.app.core.AppId
import com.digitaldetox.app.core.Folder
import com.digitaldetox.app.core.HomeLayout
import com.digitaldetox.app.core.LaunchTarget
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule

abstract class LauncherTestBase {
    @get:Rule
    val rule = createEmptyComposeRule()

    protected val instrumentation = InstrumentationRegistry.getInstrumentation()
    protected val automation get() = instrumentation.uiAutomation
    protected val app = instrumentation.targetContext.applicationContext as DetoxApp
    protected val role = "android.app.role.HOME"
    private var previousHome: String? = null
    private var previousLayout: HomeLayout? = null
    protected var previousFormat: String? = null
    protected lateinit var settings: AppEntry
    protected lateinit var other: AppEntry
    protected val box get() = rule.onNodeWithTag("folderBox")
    protected val field get() = rule.onNode(hasSetTextAction())
    protected val inBox = hasAnyAncestor(hasTestTag("folderBox"))

    protected fun shell(command: String): String {
        val output = automation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(output).bufferedReader().use { it.readText().trim() }
    }

    protected fun holder() = shell("cmd role get-role-holders $role")

    private fun withComposeRoot(check: () -> Boolean): Boolean {
        return try {
            rule.onAllNodes(isRoot()).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() &&
                check()
        } catch (e: Throwable) {
            // 홈 전환 중에는 루트를 확인한 뒤에도 다음 조회 전에 사라질 수 있다.
            if (e !is IllegalStateException && e !is AssertionError) throw e
            if (e.message?.contains("No compose hierarchies found") != true) throw e
            false
        }
    }

    protected fun awaitCompose(timeoutMillis: Long = 15_000, condition: () -> Boolean) {
        rule.waitUntil(timeoutMillis) { withComposeRoot(condition) }
    }

    private fun drainCompose() {
        withComposeRoot {
            rule.waitForIdle()
            true
        }
    }

    private fun <T : Any> awaitResult(
        description: String,
        last: () -> Any?,
        block: suspend () -> T,
    ): T {
        val result = runBlocking {
            withTimeoutOrNull(15_000) {
                drainCompose()
                // 저장은 한 번만 시작하고 기다리는 동안에도 v2 규칙의 클릭 처리를 진행한다.
                val pending = async { block() }
                while (!pending.isCompleted) {
                    withTimeoutOrNull(50) { pending.join() }
                    if (!pending.isCompleted) drainCompose()
                }
                pending.await()
            }
        }
        // 코루틴 밖에서 만들어 테스트의 호출 위치가 스택에 남게 한다.
        return result ?: throw AssertionError("$description 대기 시간 초과, 마지막 상태 = ${last()}")
    }

    protected fun <T> awaitSystem(description: String, observe: () -> T, matches: (T) -> Boolean) {
        var last: T? = null
        awaitResult(description, { last }) {
            while (true) {
                val current = observe()
                last = current
                if (matches(current)) break
                delay(100)
            }
        }
    }

    protected fun foreground(packageName: String) {
        awaitSystem("활성 앱 $packageName", { automation.rootInActiveWindow?.packageName?.toString() }) {
            it == packageName
        }
    }

    protected fun awaitLauncherFocus(dialog: Boolean = false) {
        val expected = if (dialog) "대화상자" else "홈 액티비티"
        var previous: View? = null
        awaitSystem("$expected 창 포커스", {
            val activity = launcher()
            val active = automation.rootInActiveWindow?.packageName?.toString()
            rule.runOnUiThread {
                val decor = activity?.window?.decorView
                val focused = WindowInspector.getGlobalWindowViews().singleOrNull {
                    it.isShown && it.hasWindowFocus() && it.context.packageName == app.packageName
                }
                val correct = active == app.packageName && decor != null && focused != null &&
                    (focused !== decor) == dialog
                // 창이 바뀌는 도중의 일시적인 포커스를 피하려고 같은 창을 연속으로 확인한다.
                val stable = correct && focused === previous
                previous = if (correct) focused else null
                stable to "활성 앱=$active, 액티비티=$decor, 포커스=$focused"
            }
        }) { it.first }
    }

    protected fun back(dialog: Boolean = false) {
        awaitLauncherFocus(dialog)
        press(GLOBAL_ACTION_BACK)
    }

    protected fun stored(
        description: String = "저장된 배치 읽기",
        matches: (HomeLayout) -> Boolean = { true },
    ): HomeLayout {
        var last: HomeLayout? = null
        return awaitResult(description, { last }) {
            // DataStore 1.2.1은 쓰기 중 이전 값에 새 버전을 붙여 변경을 놓칠 수 있어 매번 다시 읽는다.
            var now: HomeLayout
            while (true) {
                now = app.folderStore.layout.first()
                last = now
                if (matches(now)) break
                delay(50)
            }
            now
        }
    }

    protected fun updateLayout(description: String, change: (HomeLayout) -> HomeLayout) {
        var last: HomeLayout? = null
        awaitResult(description, { last }) {
            app.folderStore.update {
                last = it
                change(it)
            }
        }
    }

    protected fun press(action: Int) {
        assertTrue(automation.performGlobalAction(action))
    }

    protected fun launcher(stage: Stage = Stage.RESUMED) = rule.runOnUiThread {
        ActivityLifecycleMonitorRegistry.getInstance()
            .getActivitiesInStage(stage).filterIsInstance<MainActivity>().singleOrNull()
    }

    @Before
    fun startHome() {
        val users = requireNotNull(app.getSystemService(UserManager::class.java))
        val serial = users.getSerialNumberForUser(Process.myUserHandle())
        val apps = awaitResult("앱 목록 읽기", { app.appRepository.apps.value }) {
            app.appRepository.apps.filterNotNull().first()
        }
        settings = apps.first { it.target.app == AppId("com.android.settings", serial) }
        other = apps.first { it.label != settings.label }
        val missing = LaunchTarget(AppId("com.example.nonexistent", serial), "MissingActivity")
        val layout = HomeLayout(
            listOf(
                Folder("first", listOf(missing, settings.target)),
                Folder("second", listOf(other.target)),
            ),
        )
        previousLayout = stored("기존 배치 읽기")
        updateLayout("테스트 배치 저장") { layout }
        previousHome = holder().also { check(it.matches(Regex("[a-zA-Z0-9_.]*"))) { it } }
        shell("cmd role add-role-holder $role ${app.packageName}")
        awaitSystem("홈 역할 ${app.packageName}", ::holder) { it == app.packageName }
        home()
    }

    @After
    fun restore() {
        try {
            previousFormat?.let {
                if (it == "null") shell("settings delete system time_12_24")
                else shell("settings put system time_12_24 $it")
                awaitSystem("시간 형식 복원 $it", { shell("settings get system time_12_24") }) { value -> value == it }
            }
        } finally {
            try {
                previousLayout?.let { original ->
                    updateLayout("기존 배치 복원") { original }
                }
            } finally {
                previousHome?.let {
                    if (it.isEmpty()) shell("cmd role remove-role-holder $role ${app.packageName}")
                    else shell("cmd role add-role-holder $role $it")
                    awaitSystem("홈 역할 복원 $it", ::holder) { current -> current == it }
                    val homePackage = it.ifEmpty {
                        shell("cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME")
                            .lineSequence().last().substringBefore('/')
                    }
                    press(GLOBAL_ACTION_HOME)
                    foreground(homePackage)
                    automation.waitForIdle(500, 15_000)
                    foreground(homePackage)
                }
            }
        }
    }

    protected fun folder(index: Int) {
        val entry = if (index == 0) settings else other
        awaitCompose {
            if (!rule.onNode(inBox and hasText(entry.label)).isDisplayed()) return@awaitCompose false
            rule.onAllNodesWithTag("folderDot")[index].assertIsSelected()
            true
        }
    }

    protected fun home() {
        press(GLOBAL_ACTION_HOME)
        foreground(app.packageName)
        awaitSystem("홈 액티비티 재개", { launcher() }) { it != null }
        awaitLauncherFocus()
        folder(0)
        awaitKeyboardHidden()
    }

    protected fun awaitKeyboardHidden() {
        awaitSystem("키보드 숨김", {
            val activity = launcher()
            rule.runOnUiThread {
                activity?.window?.decorView?.rootWindowInsets?.isVisible(WindowInsets.Type.ime())
            }
        }) { it == false }
    }

    protected fun allApps() {
        box.performTouchInput { swipeLeft() }
        awaitCompose { field.isDisplayed() }
        field.assertIsNotFocused()
    }
}
