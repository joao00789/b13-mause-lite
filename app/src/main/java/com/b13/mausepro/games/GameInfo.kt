package com.b13.mausepro.games

import android.graphics.drawable.Drawable

/**
 * Representa um aplicativo/jogo detectado no dispositivo, com seu ícone e
 * nome originais (nunca um ícone genérico quando o original está disponível).
 */
data class GameInfo(
    val packageName: String,
    val appName: String,
    val icon: Drawable,
    val isConfigured: Boolean,
)
