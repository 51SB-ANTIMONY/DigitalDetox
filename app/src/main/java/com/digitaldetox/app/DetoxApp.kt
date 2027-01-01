package com.digitaldetox.app

import android.app.Application
import com.digitaldetox.app.core.AppRepository
import com.digitaldetox.app.core.FolderStore
import com.digitaldetox.app.core.WidgetStore
import com.digitaldetox.app.core.createHomeLayoutDataStore
import com.digitaldetox.app.core.createWidgetLayoutDataStore
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.plus

class DetoxApp : Application() {
    private val scope = CoroutineScope(SupervisorJob())
    val appRepository by lazy { AppRepository(this, scope) }
    val folderStore by lazy {
        val file = File(filesDir, "home_layout.json")
        FolderStore(createHomeLayoutDataStore(file, scope + Dispatchers.IO))
    }
    val widgetStore by lazy {
        val file = File(filesDir, "widget_layout.json")
        WidgetStore(createWidgetLayoutDataStore(file, scope + Dispatchers.IO))
    }
}
