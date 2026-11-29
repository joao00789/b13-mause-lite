package com.b13.mausepro.input

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent

/**
 * Injeta toques simples, contínuos (pressão mantida) e multitoque (seções 8
 * e 9), mantendo todos os ponteiros ativos num único fluxo de MotionEvents
 * consistente — é assim que o Android espera multitoque, e não como vários
 * eventos de um dedo só disparados em paralelo.
 *
 * [logicalId] é um identificador escolhido por quem chama (ex: o id do
 * marcador no banco) — esta classe cuida de mapear isso para um pointerId
 * físico 0..9 livre.
 */
object TouchInjector {

    private data class ActivePointer(val pointerId: Int, var x: Float, var y: Float)

    private const val MAX_POINTERS = 10
    private val pointerIdInUse = BooleanArray(MAX_POINTERS)
    private val active = LinkedHashMap<Int, ActivePointer>() // logicalId -> ponteiro ativo
    private var downTime = 0L

    @Synchronized
    fun down(logicalId: Int, x: Float, y: Float): InputResult {
        if (active.containsKey(logicalId)) return InputResult.Failure("logicalId $logicalId já está pressionado")
        val pointerId = allocatePointerId() ?: return InputResult.Failure("Limite de $MAX_POINTERS toques simultâneos atingido")

        if (active.isEmpty()) downTime = SystemClock.uptimeMillis()
        active[logicalId] = ActivePointer(pointerId, x, y)

        val index = active.values.indexOfFirst { it.pointerId == pointerId }
        val action = if (active.size == 1) {
            MotionEvent.ACTION_DOWN
        } else {
            MotionEvent.ACTION_POINTER_DOWN or (index shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        }
        return dispatch(action)
    }

    @Synchronized
    fun move(logicalId: Int, x: Float, y: Float): InputResult {
        val pointer = active[logicalId] ?: return InputResult.Failure("logicalId $logicalId não está ativo")
        pointer.x = x
        pointer.y = y
        return dispatch(MotionEvent.ACTION_MOVE)
    }

    @Synchronized
    fun up(logicalId: Int, x: Float, y: Float): InputResult {
        val pointer = active[logicalId] ?: return InputResult.Failure("logicalId $logicalId não está ativo")
        pointer.x = x
        pointer.y = y
        val index = active.values.indexOfFirst { it.pointerId == pointer.pointerId }
        val action = if (active.size == 1) {
            MotionEvent.ACTION_UP
        } else {
            MotionEvent.ACTION_POINTER_UP or (index shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        }
        val result = dispatch(action)
        active.remove(logicalId)
        pointerIdInUse[pointer.pointerId] = false
        return result
    }

    /** Toque rápido (botão simples, seção 9): down seguido de up na mesma posição. */
    fun tap(logicalId: Int, x: Float, y: Float): InputResult {
        val downResult = down(logicalId, x, y)
        if (downResult is InputResult.Failure) return downResult
        return up(logicalId, x, y)
    }

    /** Cancela tudo (ex: fim de sessão) sem tentar notificar o jogo — estado local só. */
    @Synchronized
    fun reset() {
        active.clear()
        pointerIdInUse.fill(false)
    }

    private fun allocatePointerId(): Int? {
        for (i in pointerIdInUse.indices) {
            if (!pointerIdInUse[i]) {
                pointerIdInUse[i] = true
                return i
            }
        }
        return null
    }

    private fun dispatch(action: Int): InputResult {
        val now = SystemClock.uptimeMillis()
        val pointers = active.values.toList()

        val properties = Array(pointers.size) { i ->
            MotionEvent.PointerProperties().apply {
                id = pointers[i].pointerId
                toolType = MotionEvent.TOOL_TYPE_FINGER
            }
        }
        val coords = Array(pointers.size) { i ->
            MotionEvent.PointerCoords().apply {
                x = pointers[i].x
                y = pointers[i].y
                pressure = 1f
                size = 1f
            }
        }

        val event = MotionEvent.obtain(
            downTime, now, action,
            pointers.size, properties, coords,
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0,
        )

        return try {
            val accepted = HiddenApiInputInjector.injectInputEvent(event)
            if (accepted) InputResult.Success else InputResult.Failure("O sistema recusou o evento de toque")
        } catch (e: Exception) {
            InputResult.Failure(e.message ?: "Falha desconhecida ao injetar toque")
        } finally {
            event.recycle()
        }
    }
}
