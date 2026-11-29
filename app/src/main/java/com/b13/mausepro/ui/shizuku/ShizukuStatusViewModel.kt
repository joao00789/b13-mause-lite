package com.b13.mausepro.ui.shizuku

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.b13.mausepro.shizuku.ShizukuManager
import com.b13.mausepro.shizuku.ShizukuState
import kotlinx.coroutines.flow.StateFlow

/**
 * A UI só enxerga este ViewModel — nunca chama `Shizuku.*` diretamente
 * (seção 12: "não misturar o código Shizuku com a interface principal").
 */
class ShizukuStatusViewModel(application: Application) : AndroidViewModel(application) {

    val state: StateFlow<ShizukuState> = ShizukuManager.state
    val errorMessage: StateFlow<String?> = ShizukuManager.lastErrorMessage

    fun refresh() = ShizukuManager.refresh()

    fun requestPermission() = ShizukuManager.requestPermission()

    fun openShizukuApp() {
        val context = getApplication<Application>()
        context.startActivity(
            ShizukuManager.openShizukuOrDownloadIntent(context).apply {
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }
}
