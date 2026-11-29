package com.b13.mausepro.session

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.b13.mausepro.MainActivity
import com.b13.mausepro.overlay.FloatingPanelController
import com.b13.mausepro.overlay.GameControlsOverlayController
import com.b13.mausepro.storage.AppDatabase
import kotlinx.coroutines.*

/**
 * Serviço de sessão (seções 10 e 11): inicia o jogo, mostra o painel
 * flutuante só quando o jogo configurado está em primeiro plano, e encerra
 * tudo quando o usuário sai do jogo — sem monitoramento permanente depois
 * disso (seção 15).
 */
class GameSessionService : Service() {

    companion object {
        const val EXTRA_PACKAGE_NAME = "extra_package_name"
        const val EXTRA_GAME_NAME = "extra_game_name"
        private const val NOTIFICATION_CHANNEL_ID = "b13_session"
        private const val NOTIFICATION_ID = 1001

        // Tempo fora do jogo antes de encerrar a sessão sozinha (seção 11).
        private const val GRACE_PERIOD_MILLIS = 6_000L
        private const val POLL_INTERVAL_MILLIS = 1_200L

        fun start(context: Context, packageName: String, gameName: String) {
            val intent = Intent(context, GameSessionService::class.java)
                .putExtra(EXTRA_PACKAGE_NAME, packageName)
                .putExtra(EXTRA_GAME_NAME, gameName)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, GameSessionService::class.java))
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null
    private lateinit var panelController: FloatingPanelController
    private lateinit var controlsOverlayController: GameControlsOverlayController
    private lateinit var foregroundAppWatcher: ForegroundAppWatcher

    override fun onCreate() {
        super.onCreate()
        panelController = FloatingPanelController(this)
        controlsOverlayController = GameControlsOverlayController(this)
        foregroundAppWatcher = ForegroundAppWatcher(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val packageName = intent?.getStringExtra(EXTRA_PACKAGE_NAME)
        val gameName = intent?.getStringExtra(EXTRA_GAME_NAME) ?: packageName

        if (packageName == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        startForeground(NOTIFICATION_ID, buildNotification(gameName ?: packageName))
        launchGame(packageName)
        monitorForegroundApp(packageName, gameName ?: packageName)

        return START_NOT_STICKY
    }

    private fun launchGame(packageName: String) {
        packageManager.getLaunchIntentForPackage(packageName)?.let { launchIntent ->
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(launchIntent)
        }
    }

    private fun monitorForegroundApp(targetPackage: String, gameName: String) {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            var millisAwayFromGame = 0L
            while (isActive) {
                val foreground = foregroundAppWatcher.currentForegroundPackage()
                val isGameForeground = foreground == targetPackage

                if (isGameForeground) {
                    millisAwayFromGame = 0
                    if (!panelController.isShowing()) {
                        showPanel(targetPackage, gameName)
                        val markers = AppDatabase.getInstance(this@GameSessionService)
                            .markerDao().getForGame(targetPackage)
                        controlsOverlayController.show(markers)
                    }
                } else {
                    millisAwayFromGame += POLL_INTERVAL_MILLIS
                    if (panelController.isShowing()) {
                        panelController.hide()
                        controlsOverlayController.hide()
                    }
                    if (millisAwayFromGame >= GRACE_PERIOD_MILLIS) {
                        // Usuário saiu do jogo de verdade: encerra a sessão
                        // (seção 11 — não fica monitorando para sempre).
                        stopSelf()
                        return@launch
                    }
                }
                delay(POLL_INTERVAL_MILLIS)
            }
        }
    }

    private fun showPanel(packageName: String, gameName: String) {
        panelController.show(
            onOpenEditor = {
                val editorIntent = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                    putExtra(MainActivity.EXTRA_OPEN_EDITOR_PACKAGE, packageName)
                    putExtra(MainActivity.EXTRA_OPEN_EDITOR_NAME, gameName)
                }
                startActivity(editorIntent)
            },
            onToggleHideControls = { isHidden -> controlsOverlayController.setHidden(isHidden) },
            onEndSession = { stopSelf() },
        )
    }

    private fun buildNotification(gameName: String): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "Sessão B13 Mause Pro",
                NotificationManager.IMPORTANCE_LOW,
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle("B13 Mause Pro")
            .setContentText("Sessão ativa: $gameName")
            .setSmallIcon(android.R.drawable.presence_online)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        panelController.hide()
        controlsOverlayController.hide()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
