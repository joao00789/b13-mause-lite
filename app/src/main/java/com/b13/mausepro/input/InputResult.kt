package com.b13.mausepro.input

/** Resultado explícito de uma tentativa de injeção — nunca falha em silêncio. */
sealed class InputResult {
    data object Success : InputResult()
    data class Failure(val reason: String) : InputResult()
}
