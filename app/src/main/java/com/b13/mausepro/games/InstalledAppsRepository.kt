package com.b13.mausepro.games

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lê os aplicativos "abríveis" (com launcher) do dispositivo usando o
 * PackageManager, respeitando a visibilidade de pacotes do Android 11+
 * (ver <queries> no AndroidManifest). Nunca usa ícone/nome genérico quando
 * o original está disponível.
 */
class InstalledAppsRepository(private val context: Context) {

    suspend fun listLaunchableApps(configuredPackages: Set<String>): List<GameInfo> =
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }

            val resolveInfos = pm.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)

            resolveInfos
                .distinctBy { it.activityInfo.packageName }
                .filter { it.activityInfo.packageName != context.packageName }
                .map { resolveInfo ->
                    val packageName = resolveInfo.activityInfo.packageName
                    GameInfo(
                        packageName = packageName,
                        appName = resolveInfo.loadLabel(pm).toString(),
                        icon = resolveInfo.loadIcon(pm),
                        isConfigured = configuredPackages.contains(packageName),
                    )
                }
                .sortedBy { it.appName.lowercase() }
        }
}
