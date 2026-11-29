package com.b13.mausepro.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import com.b13.mausepro.input.KeyInjector
import com.b13.mausepro.input.TouchInjector
import com.b13.mausepro.mapping.ControlType
import com.b13.mausepro.storage.MarkerEntity

/**
 * Renderiza cada marcador salvo (seções 6/9) como um pequeno botão
 * transparente sobreposto ao jogo de verdade. Tocar nesse botão não
 * interage com nada visualmente — ele injeta, via [TouchInjector], um
 * toque real na mesma posição da tela do jogo (seção 8).
 *
 * STATUS: liga o editor (V3) ao motor de entrada (V5/V6). SIMPLE_BUTTON e
 * HOLD_BUTTON usam toque direto; DIRECTIONAL/DRAG/MULTITOUCH funcionam
 * "de graça" porque o Android já entrega MOVE/UP de uma gesture para a
 * mesma janela mesmo que o dedo saia da área do botão; CAMERA tem um
 * tratamento à parte com sensibilidade (seção 9). TOGGLE e SENSITIVITY
 * (como tipos próprios, além do multiplicador de câmera) ainda não têm
 * comportamento dedicado — hoje se comportam como SIMPLE_BUTTON.
 */
class GameControlsOverlayController(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val activeViews = mutableListOf<View>()
    private var hidden = false

    fun show(markers: List<MarkerEntity>) {
        hideInternal()
        val metrics = context.resources.displayMetrics

        markers.forEach { marker ->
            val sizePx = (marker.sizeDp * metrics.density).toInt()
            val view = View(context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.argb((marker.opacity * 255).toInt(), 0x8B, 0x5C, 0xF6))
                }
                alpha = if (hidden) 0.15f else 1f
            }

            val params = WindowManager.LayoutParams(
                sizePx,
                sizePx,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = android.view.Gravity.TOP or android.view.Gravity.START
                x = (marker.normalizedX * metrics.widthPixels - sizePx / 2).toInt()
                y = (marker.normalizedY * metrics.heightPixels - sizePx / 2).toInt()
            }

            val markerId = marker.id.toInt()
            val keyCode = marker.androidKeyCode
            val isCamera = runCatching { ControlType.valueOf(marker.controlType) }.getOrNull() == ControlType.CAMERA

            // Para CAMERA (seção 9), o ponto injetado não é onde o dedo está
            // de verdade, e sim o ponto de ancoragem do marcador mais o
            // deslocamento do dedo multiplicado pela sensibilidade — assim
            // um movimento pequeno do dedo pode virar um giro de câmera maior
            // (ou menor) no jogo.
            var lastRawX = 0f
            var lastRawY = 0f
            var virtualX = marker.normalizedX * metrics.widthPixels
            var virtualY = marker.normalizedY * metrics.heightPixels

            view.setOnTouchListener { _, event ->
                when {
                    keyCode != null -> when (event.actionMasked) {
                        // Associação bateu com uma tecla real (ex: DPAD_UP):
                        // usa o motor de teclas em vez de simular toque.
                        MotionEvent.ACTION_DOWN -> KeyInjector.down(keyCode)
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> KeyInjector.up(keyCode)
                        else -> null
                    }
                    isCamera -> when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            lastRawX = event.rawX
                            lastRawY = event.rawY
                            virtualX = marker.normalizedX * metrics.widthPixels
                            virtualY = marker.normalizedY * metrics.heightPixels
                            TouchInjector.down(markerId, virtualX, virtualY)
                        }
                        MotionEvent.ACTION_MOVE -> {
                            virtualX += (event.rawX - lastRawX) * marker.sensitivity
                            virtualY += (event.rawY - lastRawY) * marker.sensitivity
                            lastRawX = event.rawX
                            lastRawY = event.rawY
                            TouchInjector.move(markerId, virtualX, virtualY)
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> TouchInjector.up(markerId, virtualX, virtualY)
                        else -> null
                    }
                    else -> when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> TouchInjector.down(markerId, event.rawX, event.rawY)
                        MotionEvent.ACTION_MOVE -> TouchInjector.move(markerId, event.rawX, event.rawY)
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                            TouchInjector.up(markerId, event.rawX, event.rawY)
                        else -> null
                    }
                }
                true
            }

            windowManager.addView(view, params)
            activeViews.add(view)
        }
    }

    fun setHidden(value: Boolean) {
        hidden = value
        activeViews.forEach { it.alpha = if (hidden) 0.15f else 1f }
    }

    fun hide() {
        hideInternal()
        TouchInjector.reset()
    }

    private fun hideInternal() {
        activeViews.forEach { runCatching { windowManager.removeView(it) } }
        activeViews.clear()
    }
}
