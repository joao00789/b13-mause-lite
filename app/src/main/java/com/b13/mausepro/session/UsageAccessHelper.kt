package com.b13.mausepro.session

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.Settings

/**
 * A regra fundamental (seção 2) proíbe Serviços de Acessibilidade. Sem eles,
 * a única forma suportada pelo Android de saber qual app está em primeiro
 * plano (para mostrar o painel só dentro do jogo configurado, seção 10) é a
 * permissão especial de acesso a uso (UsageStatsManager), concedida numa
 * tela própria do sistema — documentando essa limitação em vez de fingir
 * que dá pra evitá-la.
 */
object UsageAccessHelper {

    fun isGranted(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun requestIntent(): Intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
}
