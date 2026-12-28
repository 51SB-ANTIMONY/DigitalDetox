package com.digitaldetox.app.core

import kotlinx.serialization.Serializable

@Serializable
data class Folder(val id: String, val items: List<LaunchTarget> = emptyList())

@Serializable
data class HomeLayout(
    val folders: List<Folder>,
    val shortcuts: List<LaunchTarget?> = emptyList(),
)

const val MAX_APPS_PER_FOLDER = 10
const val MAX_SHORTCUTS = 4
const val MAX_FOLDERS = 10

fun HomeLayout.setShortcut(slot: Int, target: LaunchTarget?): HomeLayout {
    if (slot !in 0 until MAX_SHORTCUTS) return this
    val slots = MutableList(MAX_SHORTCUTS) { shortcuts.getOrNull(it) }
    if (target != null && slots.indices.any { it != slot && slots[it] == target }) return this
    slots[slot] = target
    return copy(shortcuts = slots)
}

fun HomeLayout.addFolder(newId: String): HomeLayout {
    if (folders.size >= MAX_FOLDERS || folders.any { it.id == newId }) return this
    return copy(folders = folders + Folder(newId))
}

fun HomeLayout.removeFolder(id: String, replacementId: String): HomeLayout {
    val folder = folders.find { it.id == id } ?: return this
    return copy(folders = (folders - folder).ifEmpty { listOf(Folder(replacementId)) })
}

fun HomeLayout.moveFolder(id: String, toIndex: Int): HomeLayout {
    val fromIndex = folders.indexOfFirst { it.id == id }
    if (fromIndex < 0 || toIndex !in folders.indices) return this
    return copy(folders = folders.toMutableList().apply { add(toIndex, removeAt(fromIndex)) })
}

fun HomeLayout.addApp(folderId: String, target: LaunchTarget): HomeLayout {
    val folder = folders.find { it.id == folderId } ?: return this
    if (folder.items.size >= MAX_APPS_PER_FOLDER || target in folder.items) return this
    return copy(folders = folders.map { if (it == folder) it.copy(items = it.items + target) else it })
}

fun HomeLayout.removeApp(folderId: String, target: LaunchTarget): HomeLayout {
    val folder = folders.find { it.id == folderId } ?: return this
    if (target !in folder.items) return this
    return copy(folders = folders.map { if (it == folder) it.copy(items = it.items - target) else it })
}

fun HomeLayout.moveApp(folderId: String, target: LaunchTarget, toIndex: Int): HomeLayout {
    val folder = folders.find { it.id == folderId } ?: return this
    val fromIndex = folder.items.indexOf(target)
    if (fromIndex < 0 || toIndex !in folder.items.indices) return this
    val items = folder.items.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
    return copy(folders = folders.map { if (it == folder) it.copy(items = items) else it })
}

// 편집 중에는 중간의 빈 번호를 남겨 두고 끝의 빈 번호만 다시 쓴다.
fun reconcile(numbering: List<String>, folders: List<Folder>): List<String> {
    val ids = folders.map { it.id }
    return numbering.dropLastWhile { it !in ids } + ids.filterNot { it in numbering }
}

fun List<String>.folderNumber(id: String) = indexOf(id) + 1
