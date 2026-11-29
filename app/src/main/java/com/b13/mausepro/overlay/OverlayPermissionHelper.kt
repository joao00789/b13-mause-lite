package com.b13.mausepro.overlay

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/**
 * Autorização de sobreposição (seção 2: "permitida e necessária para o
 * painel flutuante"). Diferente do Shizuku, esta é concedida pelo usuário
 * numa tela do sistema (não é um runtime permission comum).
 */
object OverlayPermissionHelper {

    fun isGranted(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun requestIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        )
}
