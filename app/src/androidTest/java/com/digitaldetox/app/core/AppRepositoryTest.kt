package com.digitaldetox.app.core

import android.accessibilityservice.AccessibilityService
import android.content.pm.LauncherApps
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.UserManager
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.digitaldetox.app.launcher.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppRepositoryTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val users = requireNotNull(context.getSystemService(UserManager::class.java))
    private val serial = users.getSerialNumberForUser(Process.myUserHandle())
    private val scope = CoroutineScope(Dispatchers.Default)
    private val repository = AppRepository(context, scope)

    @After
    fun tearDown() {
        scope.cancel()
    }

    private suspend fun loadedApps() = withTimeout(15_000) {
        repository.apps.filterNotNull().first()
    }

    @Test
    fun u1_3_matchesAllProfilesWithoutDuplicatesOrSelf() = runBlocking {
        val launcher = requireNotNull(context.getSystemService(LauncherApps::class.java))
        val expected = buildSet {
            for (profile in launcher.profiles) {
                val userSerial = users.getSerialNumberForUser(profile)
                for (info in launcher.getActivityList(null, profile)) {
                    val component = info.componentName
                    if (component.packageName != context.packageName) {
                        add(LaunchTarget(AppId(component.packageName, userSerial), component.className))
                    }
                }
            }
        }
        val apps = loadedApps()
        val targets = apps.map { it.target }
        assertEquals(expected, targets.toSet())
        assertEquals(targets.size, targets.toSet().size)
        assertFalse(targets.any { it.app.packageName == context.packageName })
        assertEquals(sortApps(apps), apps)
    }

    @Test
    fun u1_4_clockDisappearsAndReturnsAutomatically() = runBlocking<Unit> {
        val clock = AppId("com.google.android.deskclock", serial)
        val original = loadedApps().map { it.target }.filter { it.app == clock }
        assertTrue(original.isNotEmpty())
        try {
            shell("pm disable-user --user 0 com.google.android.deskclock")
            withTimeout(5_000) {
                repository.apps.filterNotNull().first { apps ->
                    apps.isNotEmpty() && apps.none { it.target.app == clock }
                }
            }
        } finally {
            shell("pm enable --user 0 com.google.android.deskclock")
        }
        withTimeout(5_000) {
            repository.apps.filterNotNull().first { apps ->
                apps.map { it.target }.containsAll(original)
            }
        }
    }

    private fun shell(command: String): String {
        val output = instrumentation.uiAutomation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(output).bufferedReader().use { it.readText().trim() }
    }

    @Test
    fun u1_5_launchesSettingsAndRejectsMissingPackageOrUser() = runBlocking {
        val settings = AppId("com.android.settings", serial)
        val target = loadedApps().first { it.target.app == settings }.target
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                awaitForeground(context.packageName)
                val missing = settings.copy(packageName = "com.example.nonexistent")
                assertFalse(repository.launch(target.copy(app = missing)))
                assertFalse(repository.launch(target.copy(app = settings.copy(userSerial = -1L))))
                assertTrue(repository.launch(target))
                awaitForeground(settings.packageName)
            }
        } finally {
            val automation = instrumentation.uiAutomation
            val home = shell("cmd role get-role-holders android.app.role.HOME").ifEmpty {
                shell("cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME")
                    .lineSequence().last().substringBefore('/')
            }
            assertTrue(automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME))
            awaitForeground(home)
            automation.waitForIdle(500, 15_000)
            awaitForeground(home)
        }
    }

    private suspend fun awaitForeground(packageName: String) {
        val automation = instrumentation.uiAutomation
        withTimeout(15_000) {
            while (automation.rootInActiveWindow?.packageName?.toString() != packageName) {
                delay(100)
            }
        }
    }
}
