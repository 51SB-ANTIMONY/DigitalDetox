package com.digitaldetox.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

class AppEntryTest {
    private fun entries(vararg labels: String) = labels.mapIndexed { index, label ->
        AppEntry(LaunchTarget(AppId("app.$index", 0L), "Main"), label)
    }

    private val apps = entries("네이버", "Zoom", "갤러리", "1Password", "ChatGPT")

    @Test
    fun u1_1_sortsKoreanThenLatinThenNumbers() {
        assertEquals(
            listOf("갤러리", "네이버", "ChatGPT", "Zoom", "1Password"),
            sortApps(apps).map { it.label },
        )
    }

    @Test
    fun u1_1_groupsJamoWithHangulAndIgnoresLatinCase() {
        val sorted = sortApps(entries("Zoom", "ㄱ", "apple", "ᄂ", "Beta", "한글", "#")).map { it.label }
        assertEquals(setOf("ㄱ", "ᄂ", "한글"), sorted.take(3).toSet())
        assertEquals(listOf("apple", "Beta", "Zoom", "#"), sorted.drop(3))
    }

    @Test
    fun u1_1_equalLabelsHaveTheSameOrderAcrossRefreshes() {
        val ties = entries("Chat", "chat", "Chat")
        assertEquals(sortApps(ties), sortApps(ties.reversed()))
    }

    @Test
    fun u1_2_findsChatGptAndHandlesEmptyOrMissingQueries() {
        val chat = listOf(apps.last())
        assertEquals(chat, searchApps(apps, "chat"))
        assertEquals(chat, searchApps(apps, "CHAT GPT"))
        assertEquals(apps, searchApps(apps, ""))
        assertEquals(apps, searchApps(apps, " \t\n"))
        assertEquals(emptyList<AppEntry>(), searchApps(apps, "없는 이름"))
    }

    @Test
    fun u1_2_ignoresWhitespaceOnBothSidesAndKeepsInputOrder() {
        val labels = entries("Z Ch\tat GP\nT", "Zoom", "A Chat\u00a0GPT")
        assertEquals(listOf(labels[0], labels[2]), searchApps(labels, " c H\na t\tG P T "))
    }
}
