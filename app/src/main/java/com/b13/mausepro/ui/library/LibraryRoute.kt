package com.b13.mausepro.ui.library

/**
 * Navegação simples (sem biblioteca de navegação externa) a partir da
 * biblioteca principal. Mantém a tela principal sempre priorizando a
 * biblioteca de aplicativos (seção 3), com as demais telas sobrepostas.
 */
sealed class LibraryRoute {
    data object Home : LibraryRoute()
    data object AddGame : LibraryRoute()
    data object ShizukuStatus : LibraryRoute()
    data object Backup : LibraryRoute()
    data class Editor(val packageName: String, val gameName: String) : LibraryRoute()
    data class SessionLauncher(val packageName: String, val gameName: String) : LibraryRoute()
}
