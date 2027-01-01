package com.digitaldetox.app.launcher

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Process
import android.os.UserManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.digitaldetox.app.R
import com.digitaldetox.app.core.CellSpan
import com.digitaldetox.app.core.WidgetSizing
import java.lang.Character.UnicodeScript
import java.text.Collator
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal class WidgetChoice(
    val info: AppWidgetProviderInfo,
    val appLabel: String,
    val widgetLabel: String,
    val sizing: WidgetSizing,
)

// 모든 프로필의 홈 화면용 위젯을 앱 이름, 위젯 이름 순으로 읽는다.
internal suspend fun loadWidgetChoices(context: Context): List<WidgetChoice> = withContext(Dispatchers.IO) {
    val manager = AppWidgetManager.getInstance(context)
    val pm = context.packageManager
    val main = Process.myUserHandle()
    val packages = mutableSetOf<String>()
    val choices = mutableListOf<WidgetChoice>()
    val profiles = readOrNull { context.getSystemService(UserManager::class.java)?.userProfiles } ?: listOf(main)
    for (profile in profiles.sortedBy { it != main }) {
        val providers = readOrNull { manager.getInstalledProvidersForProfile(profile) } ?: continue
        for (info in providers) {
            ensureActive()
            if (info.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN == 0) continue
            if (info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER != 0) continue
            val name = info.provider.packageName
            if (profile == main) packages.add(name)
            val label = readOrNull { info.activityInfo.applicationInfo.loadLabel(pm).toString() } ?: name
            val app = if (profile != main && name in packages) "$label (2)" else label
            val widget = readOrNull { info.loadLabel(pm) } ?: info.provider.shortClassName
            choices.add(WidgetChoice(info, app, widget, info.sizing()))
        }
    }
    val collator = Collator.getInstance(Locale.KOREAN).apply { strength = Collator.SECONDARY }
    val labels = compareBy<String> {
        when {
            it.isEmpty() -> 2
            UnicodeScript.of(it.codePointAt(0)) == UnicodeScript.HANGUL -> 0
            UnicodeScript.of(it.codePointAt(0)) == UnicodeScript.LATIN -> 1
            else -> 2
        }
    }.thenComparator { a, b -> collator.compare(a, b) }.thenBy { it }
    choices.sortedWith(compareBy<WidgetChoice, String>(labels) { it.appLabel }.thenBy(labels) { it.widgetLabel })
}

private inline fun <T> readOrNull(read: () -> T): T? = try {
    read()
} catch (e: CancellationException) {
    throw e
} catch (_: RuntimeException) {
    null
}

@Composable
internal fun WidgetPicker(
    choices: List<WidgetChoice>?, // null = 읽는 중
    spanOf: (WidgetChoice) -> CellSpan,
    onPick: (WidgetChoice) -> Unit,
    onClose: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        TextButton(onClick = onClose, modifier = Modifier.align(Alignment.End)) {
            Text(stringResource(R.string.cancel))
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f).testTag("widgetChoices")) {
            items(choices.orEmpty()) { choice ->
                val span = spanOf(choice)
                Column(
                    modifier = Modifier.fillMaxWidth().clickable { onPick(choice) }.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(choice.appLabel, style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.widget_dimensions, choice.widgetLabel, span.cols, span.rows))
                }
            }
        }
    }
}
