package com.b13.mauselite

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.PointerIcon
import android.view.View
import android.view.WindowManager
import android.widget.Toast

/**
 * Desenha somente o cursor, somente no app alvo.
 * A janela e pequena e reposicionada com updateViewLayout, como no alvo analisado.
 */
class MapperService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var pointerView: PointerView? = null
    private var params: WindowManager.LayoutParams? = null
    private var bitmap: Bitmap? = null
    private var bitmapModified = -1L
    private var visible = false
    private var lastX = Int.MIN_VALUE
    private var lastY = Int.MIN_VALUE

    private val poll = object : Runnable {
        override fun run() {
            val state = B13Bridge.state()
            updateCursor(state)
            handler.postDelayed(this, if (visible) 16L else 200L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        handler.post(poll)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) stopSelf()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacks(poll)
        removeOverlay()
        B13Bridge.stop(full = true)
        super.onDestroy()
    }

    private fun updateCursor(state: B13Bridge.State?) {
        val shouldShow = state != null && state.foreground == 1 && state.cursorVisible
        if (!shouldShow) {
            visible = false
            removeOverlay()
            return
        }
        val manager = windowManager ?: return
        val cfg = Prefs.load(this)
        refreshBitmap(cfg)
        val density = resources.displayMetrics.density
        val w = (cfg.pointerSizeDp * density).toInt().coerceAtLeast(12)
        val h = bitmap?.let {
            (w.toFloat() * it.height / it.width.coerceAtLeast(1)).toInt().coerceAtLeast(12)
        } ?: (w * 1.4f).toInt()

        if (pointerView == null || params == null) {
            val view = PointerView(this)
            val p = WindowManager.LayoutParams(
                w, h,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                android.graphics.PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                }
            }
            try {
                manager.addView(view, p)
                pointerView = view
                params = p
            } catch (error: RuntimeException) {
                Log.w(TAG, "Nao foi possivel criar a janela do cursor", error)
                Toast.makeText(this, "Permissao de sobreposicao negada ao B13", Toast.LENGTH_SHORT).show()
                return
            }
        }

        val view = pointerView ?: return
        val p = params ?: return
        if (p.width != w || p.height != h) {
            p.width = w
            p.height = h
        }
        val x = state.cursorX - (w * cfg.hotspotX).toInt()
        val y = state.cursorY - (h * cfg.hotspotY).toInt()
        if (x != lastX || y != lastY) {
            p.x = x
            p.y = y
            try {
                manager.updateViewLayout(view, p)
                lastX = x
                lastY = y
            } catch (error: RuntimeException) {
                Log.w(TAG, "Falha ao mover o cursor", error)
            }
        }
        view.setBitmap(bitmap)
        view.invalidate()
        visible = true
    }

    private fun refreshBitmap(cfg: Prefs.Config) {
        val file = Prefs.pointerFile(this)
        if (!file.exists()) {
            bitmap = null
            bitmapModified = -1L
            return
        }
        val modified = file.lastModified()
        if (bitmap == null || modified != bitmapModified) {
            bitmap = try {
                BitmapFactory.decodeFile(file.absolutePath)
            } catch (_: Throwable) {
                null
            }
            bitmapModified = modified
        }
    }

    private fun removeOverlay() {
        val view = pointerView ?: return
        runCatching { windowManager?.removeView(view) }
        pointerView = null
        params = null
        lastX = Int.MIN_VALUE
        lastY = Int.MIN_VALUE
    }

    private fun overlayType(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_PHONE
    }

    private fun startAsForeground() {
        val channelId = "b13_foreground"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(channelId) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(channelId, "B13 mause lite", NotificationManager.IMPORTANCE_LOW)
                )
            }
        }
        val stop = Intent(this, MapperService::class.java).setAction(ACTION_STOP)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pending = PendingIntent.getService(this, 7, stop, flags)
        val notification = Notification.Builder(this, channelId)
            .setContentTitle("B13 mause lite")
            .setContentText("Cursor ativo no app alvo")
            .setSmallIcon(android.R.drawable.ic_media_pause)
            .setOngoing(true)
            .build()
        startForeground(NOTIFICATION_ID, notification)
    }

    /** PNG do usuario ou seta vetorial propria. */
    private class PointerView(context: Context) : View(context) {
        private var image: Bitmap? = null
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE11D33.toInt()
            style = Paint.Style.STROKE
            strokeWidth = resources.displayMetrics.density
        }
        private val arrow = Path()

        fun setBitmap(bitmap: Bitmap?) {
            if (image !== bitmap) {
                image = bitmap
                invalidate()
            }
        }

        override fun onDraw(canvas: Canvas) {
            val bitmap = image
            if (bitmap != null) {
                canvas.drawBitmap(bitmap, null, RectF(0f, 0f, width.toFloat(), height.toFloat()), paint)
                return
            }
            val w = width.toFloat() - outline.strokeWidth
            val h = height.toFloat() - outline.strokeWidth
            arrow.reset()
            arrow.moveTo(0f, 0f)
            arrow.lineTo(0f, h * 0.82f)
            arrow.lineTo(w * 0.26f, h * 0.62f)
            arrow.lineTo(w * 0.46f, h)
            arrow.lineTo(w * 0.62f, h * 0.92f)
            arrow.lineTo(w * 0.42f, h * 0.56f)
            arrow.lineTo(w * 0.85f, h * 0.56f)
            arrow.close()
            paint.color = Color.WHITE
            paint.style = Paint.Style.FILL
            canvas.drawPath(arrow, paint)
            canvas.drawPath(arrow, outline)
        }

        init {
            pointerIcon = PointerIcon.getSystemIcon(context, PointerIcon.TYPE_NULL)
            isClickable = false
            isFocusable = false
        }
    }

    companion object {
        const val ACTION_STOP = "com.b13.mauselite.STOP"
        private const val NOTIFICATION_ID = 1313
        private const val TAG = "B13Overlay"
    }
}
