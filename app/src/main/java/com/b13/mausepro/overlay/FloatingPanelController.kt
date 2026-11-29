package com.b13.mausepro.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Painel flutuante (seção 10): compacto, roxo/grafite, fácil de mover, só
 * aparece dentro do jogo configurado (quem decide isso é o
 * [com.b13.mausepro.session.GameSessionService], não esta classe). Usa Views
 * do Android puro (não Compose) porque hospedar Compose dentro de um
 * Service, sem Activity, exige montar manualmente um dono de ciclo de vida —
 * mais uma fonte de bugs do que vale a pena para três botões.
 */
class FloatingPanelController(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var panelView: View? = null
    private var controlsHidden = false

    fun isShowing(): Boolean = panelView != null

    fun show(
        onOpenEditor: () -> Unit,
        onToggleHideControls: (Boolean) -> Unit,
        onEndSession: () -> Unit,
    ) {
        if (panelView != null) return

        val accentPurple = Color.parseColor("#8B5CF6")
        val surfaceGraphite = Color.parseColor("#E61C1C21") // com leve transparência
        val textColor = Color.parseColor("#F2F2F5")

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = 28f
                setColor(surfaceGraphite)
                setStroke(2, accentPurple)
            }
            setPadding(12, 6, 12, 10)
        }

        val dragHandle = TextView(context).apply {
            text = "⠿"
            setTextColor(accentPurple)
            gravity = Gravity.CENTER
            textSize = 14f
            setPadding(0, 0, 0, 4)
        }
        root.addView(dragHandle)

        val buttonsRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }

        fun actionLabel(text: String, onClick: () -> Unit): TextView = TextView(context).apply {
            this.text = text
            setTextColor(textColor)
            textSize = 12f
            setPadding(18, 10, 18, 10)
            setOnClickListener { onClick() }
        }

        buttonsRow.addView(actionLabel("Editor") { onOpenEditor() })
        val hideLabel = actionLabel("Ocultar") {
            controlsHidden = !controlsHidden
            onToggleHideControls(controlsHidden)
        }
        buttonsRow.addView(hideLabel)
        buttonsRow.addView(actionLabel("Encerrar") { onEndSession() })

        root.addView(buttonsRow)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            // Não rouba foco de teclado do jogo e deixa passar toques fora da
            // própria área do painel (seção 10: não bloquear a interação).
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 120
        }

        var touchStartRawX = 0f
        var touchStartRawY = 0f
        var paramsStartX = 0
        var paramsStartY = 0

        dragHandle.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    touchStartRawX = event.rawX
                    touchStartRawY = event.rawY
                    paramsStartX = params.x
                    paramsStartY = params.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = paramsStartX + (event.rawX - touchStartRawX).toInt()
                    params.y = paramsStartY + (event.rawY - touchStartRawY).toInt()
                    windowManager.updateViewLayout(root, params)
                    true
                }
                else -> false
            }
        }

        windowManager.addView(root, params)
        panelView = root
    }

    fun hide() {
        panelView?.let { windowManager.removeView(it) }
        panelView = null
    }
}
