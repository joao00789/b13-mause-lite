package com.b13.mausepro.mapping

/**
 * Componentes de controle previstos na seção 9 do prompt mestre. Na V3 só
 * SIMPLE_BUTTON está totalmente editável no editor visual; os demais já
 * existem como valores de enum para a V6 não precisar migrar o banco de
 * novo (seção 13: "Permitir múltiplos perfis" / controles diversos).
 */
enum class ControlType(val displayName: String) {
    SIMPLE_BUTTON("Botão simples"),
    HOLD_BUTTON("Pressão contínua"),
    DIRECTIONAL("Direcional"),
    CAMERA("Câmera"),
    DRAG("Arraste"),
    MULTITOUCH("Multitoque"),
    TOGGLE("Alternável"),
    SENSITIVITY("Sensibilidade"),
}
