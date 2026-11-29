package com.b13.mausepro

import android.app.Application
import com.b13.mausepro.shizuku.ShizukuManager

class B13Application : Application() {
    override fun onCreate() {
        super.onCreate()
        // Registra os listeners do Shizuku uma única vez, no processo todo,
        // e não dentro de uma Activity (seção 12: "não misturar o código
        // Shizuku com a interface principal").
        ShizukuManager.initialize(this)
    }
}
