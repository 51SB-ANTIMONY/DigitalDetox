package com.digitaldetox.app.core

import java.lang.Character.UnicodeScript
import java.text.Collator
import java.util.Locale
import kotlinx.serialization.Serializable

@Serializable
data class AppId(val packageName: String, val userSerial: Long)

@Serializable
data class LaunchTarget(val app: AppId, val activity: String)

data class AppEntry(val target: LaunchTarget, val label: String)

fun sortApps(apps: List<AppEntry>): List<AppEntry> {
    val collator = Collator.getInstance(Locale.KOREAN).apply {
        strength = Collator.SECONDARY
    }
    return apps.sortedWith(
        compareBy<AppEntry> { labelGroup(it.label) }
            .thenComparator { a, b -> collator.compare(a.label, b.label) }
            .thenBy { it.label }
            .thenBy { it.target.app.packageName }
            .thenBy { it.target.app.userSerial }
            .thenBy { it.target.activity },
    )
}

private fun labelGroup(label: String): Int {
    if (label.isEmpty()) return 2
    val first = label.codePointAt(0)
    if (!Character.isLetter(first)) return 2
    return when (UnicodeScript.of(first)) {
        UnicodeScript.HANGUL -> 0
        UnicodeScript.LATIN -> 1
        else -> 2
    }
}

fun searchApps(apps: List<AppEntry>, query: String): List<AppEntry> {
    val term = query.filterNot(Char::isWhitespace)
    if (term.isEmpty()) return apps
    return apps.filter { it.label.filterNot(Char::isWhitespace).contains(term, ignoreCase = true) }
}
