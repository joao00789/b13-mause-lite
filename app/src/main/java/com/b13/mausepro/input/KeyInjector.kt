package com.b13.mausepro.input

import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent

/** Injeta eventos de tecla (ex: botões associados a DPAD/teclado) via Shizuku. */
object KeyInjector {

    fun press(keyCode: Int): InputResult {
        val downResult = sendKeyEvent(keyCode, KeyEvent.ACTION_DOWN)
        if (downResult is InputResult.Failure) return downResult
        return sendKeyEvent(keyCode, KeyEvent.ACTION_UP)
    }

    fun down(keyCode: Int): InputResult = sendKeyEvent(keyCode, KeyEvent.ACTION_DOWN)

    fun up(keyCode: Int): InputResult = sendKeyEvent(keyCode, KeyEvent.ACTION_UP)

    private fun sendKeyEvent(keyCode: Int, action: Int): InputResult {
        val now = SystemClock.uptimeMillis()
        val event = KeyEvent(now, now, action, keyCode, 0, 0, KeyCharacterMapVirtualDeviceId, 0, 0, InputDevice.SOURCE_KEYBOARD)
        return try {
            val accepted = HiddenApiInputInjector.injectInputEvent(event)
            if (accepted) InputResult.Success else InputResult.Failure("O sistema recusou o evento de tecla")
        } catch (e: Exception) {
            InputResult.Failure(e.message ?: "Falha desconhecida ao injetar tecla")
        }
    }

    // KeyCharacterMap.VIRTUAL_KEYBOARD, duplicado aqui só para não importar a classe inteira por uma constante.
    private const val KeyCharacterMapVirtualDeviceId = -1
}
