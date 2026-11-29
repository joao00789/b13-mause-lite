package com.b13.mausepro.session

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context

/**
 * Descobre qual app está em primeiro plano agora, usando UsageStatsManager
 * (não Serviços de Acessibilidade — proibidos pela seção 2). Precisa da
 * permissão especial verificada em [UsageAccessHelper].
 */
class ForegroundAppWatcher(context: Context) {

    private val usageStatsManager =
        context.applicationContext.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

    /** Pacote em primeiro plano nos últimos [windowMillis] ms, ou null se não achou. */
    fun currentForegroundPackage(windowMillis: Long = 10_000): String? {
        val end = System.currentTimeMillis()
        val start = end - windowMillis
        val events = usageStatsManager.queryEvents(start, end)

        var lastForegroundPackage: String? = null
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND ||
                event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
            ) {
                lastForegroundPackage = event.packageName
            }
        }
        return lastForegroundPackage
    }
}
