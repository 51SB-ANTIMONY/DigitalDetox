package com.digitaldetox.app.core

import kotlinx.serialization.Serializable

@Serializable
data class Folder(val id: String, val items: List<LaunchTarget> = emptyList())

@Serializable
data class HomeLayout(val folders: List<Folder>)

const val MAX_APPS_PER_FOLDER = 6
const val MAX_FOLDERS = 10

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
