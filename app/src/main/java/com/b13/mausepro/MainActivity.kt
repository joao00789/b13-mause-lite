package com.b13.mausepro

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.b13.mausepro.ui.library.AppLibraryScreen
import com.b13.mausepro.ui.library.LibraryRoute
import com.b13.mausepro.ui.theme.B13MauseProTheme

/**
 * Ponto de entrada único. A tela principal prioriza a biblioteca de
 * aplicativos (seção 3). Também sabe reagir a um intent vindo do painel
 * flutuante (botão "Editor", seção 10) para abrir o editor da V3 direto,
 * sem o usuário precisar navegar manualmente pela biblioteca de novo.
 */
class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_OPEN_EDITOR_PACKAGE = "extra_open_editor_package"
        const val EXTRA_OPEN_EDITOR_NAME = "extra_open_editor_name"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialRoute = routeFromIntent(intent)
        setContent {
            B13MauseProTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppLibraryScreen(initialRoute = initialRoute)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // A tela já está montada; o jeito mais simples e confiável de reagir
        // ao novo intent (vindo do painel flutuante) é recriar a Activity.
        recreate()
    }

    private fun routeFromIntent(intent: Intent?): LibraryRoute {
        val packageName = intent?.getStringExtra(EXTRA_OPEN_EDITOR_PACKAGE) ?: return LibraryRoute.Home
        val gameName = intent.getStringExtra(EXTRA_OPEN_EDITOR_NAME) ?: packageName
        return LibraryRoute.Editor(packageName, gameName)
    }
}
