package com.b13.mausepro.input

import android.view.KeyEvent

/**
 * Resolve o texto que o usuário digitou no editor (seção 6: "editar
 * associação") para um keyCode real do Android, procurando entre as
 * constantes públicas `KeyEvent.KEYCODE_*` por reflexão — isso é API
 * pública e documentada, nada de hidden API aqui (diferente do módulo de
 * injeção de toque).
 */
object KeyCodeResolver {

    private val cache: Map<String, Int> by lazy {
        KeyEvent::class.java.fields
            .filter { it.name.startsWith("KEYCODE_") && it.type == Int::class.javaPrimitiveType }
            .associate { field ->
                field.name.removePrefix("KEYCODE_").lowercase() to (field.get(null) as Int)
            }
    }

    /** Aceita tanto "A" quanto "KEYCODE_A" quanto "dpad_up"/"DPAD_UP". */
    fun resolve(label: String): Int? {
        val normalized = label.trim().removePrefix("KEYCODE_").removePrefix("keycode_").lowercase()
        if (normalized.isBlank()) return null
        return cache[normalized]
    }
}
