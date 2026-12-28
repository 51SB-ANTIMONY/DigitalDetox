package com.digitaldetox.app.core

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AppRepository(context: Context, scope: CoroutineScope) {
    private val launcher = requireNotNull(context.getSystemService(LauncherApps::class.java))
    private val users = requireNotNull(context.getSystemService(UserManager::class.java))
    private val ownPackage = context.packageName
    private var previousProfiles = emptyMap<UserHandle, List<AppEntry>>()
    private val entries = MutableStateFlow<List<AppEntry>?>(null)
    val apps: StateFlow<List<AppEntry>?> = entries.asStateFlow()

    // 한 번에 하나씩 읽되, 읽는 동안 들어온 요청은 다음 한 번으로 모은다.
    private val requests = Channel<Unit>(Channel.CONFLATED)
    private val callback = object : LauncherApps.Callback() {
        override fun onPackageAdded(packageName: String, user: UserHandle) = refresh()
        override fun onPackageRemoved(packageName: String, user: UserHandle) = refresh()
        override fun onPackageChanged(packageName: String, user: UserHandle) = refresh()

        override fun onPackagesAvailable(
            packageNames: Array<out String>,
            user: UserHandle,
            replacing: Boolean,
        ) = refresh()

        override fun onPackagesUnavailable(
            packageNames: Array<out String>,
            user: UserHandle,
            replacing: Boolean,
        ) = refresh()
    }

    init {
        scope.launch(Dispatchers.IO) {
            try {
                launcher.registerCallback(callback, Handler(Looper.getMainLooper()))
                refresh()
                for (request in requests) {
                    val loaded = readSafely { loadApps() }
                    ensureActive()
                    entries.value = loaded ?: entries.value.orEmpty()
                }
            } finally {
                launcher.unregisterCallback(callback)
            }
        }
    }

    fun refresh() {
        requests.trySend(Unit)
    }

    private fun loadApps(): List<AppEntry> {
        val main = Process.myUserHandle()
        val mainPackages = mutableSetOf<String>()
        val profiles = mutableMapOf<UserHandle, List<AppEntry>>()
        for (user in launcher.profiles.sortedBy { it != main }) {
            // 일련번호 조회부터 실패할 수 있어 프로필별로 직전 목록을 보관한다.
            val apps = readSafely {
                val serial = users.getSerialNumberForUser(user)
                if (serial < 0) return@readSafely emptyList<AppEntry>()
                launcher.getActivityList(null, user).mapNotNull { activity ->
                    val component = activity.componentName
                    val name = component.packageName
                    if (name == ownPackage) return@mapNotNull null
                    val target = LaunchTarget(AppId(name, serial), component.className)
                    val label = activity.label.toString()
                    val copy = user != main && name in mainPackages
                    AppEntry(target, if (copy) "$label (2)" else label)
                }
            } ?: previousProfiles[user].orEmpty()
            profiles[user] = apps
            if (user == main) apps.mapTo(mainPackages) { it.target.app.packageName }
        }
        val sorted = sortApps(profiles.values.flatten().distinctBy { it.target })
        previousProfiles = profiles
        return sorted
    }

    private inline fun <T> readSafely(read: () -> T): T? = try {
        read()
    } catch (e: CancellationException) {
        throw e
    } catch (e: RuntimeException) {
        Log.w("AppRepository", "앱 목록을 읽지 못했습니다.", e)
        null
    }

    fun launch(target: LaunchTarget): Boolean = start(target) { component, user ->
        launcher.startMainActivity(component, user, null, null)
    }

    fun openAppInfo(target: LaunchTarget): Boolean = start(target) { component, user ->
        launcher.startAppDetailsActivity(component, user, null, null)
    }

    private inline fun start(
        target: LaunchTarget,
        action: (ComponentName, UserHandle) -> Unit,
    ): Boolean {
        return try {
            val user = users.getUserForSerialNumber(target.app.userSerial) ?: return false
            if (users.getSerialNumberForUser(user) != target.app.userSerial) return false
            val component = ComponentName(target.app.packageName, target.activity)
            if (!launcher.isActivityEnabled(component, user)) return false
            action(component, user)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        } catch (_: IllegalStateException) {
            false
        }
    }
}
