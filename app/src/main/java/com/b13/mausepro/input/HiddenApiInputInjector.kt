package com.b13.mausepro.input

import android.view.InputEvent
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper
import java.lang.reflect.Method

/**
 * Acesso de baixo nível a `IInputManager.injectInputEvent`, que é uma API
 * oculta do Android (não faz parte do SDK público) — por isso só é
 * alcançável por reflexão, e só funciona porque o binder do serviço
 * "input" veio através do Shizuku, rodando como shell/root (seção 8 e 12
 * do prompt mestre: "investigar os limites do InputManager, Shizuku e
 * injeção de eventos" / "possuir autorização Shizuku não significa possuir
 * todas as permissões necessárias").
 *
 * STATUS: EXPERIMENTAL. Isso não foi testado neste ambiente (sem Android
 * SDK disponível para compilar/rodar) e APIs ocultas mudam entre versões
 * do Android e fabricantes. Qualquer falha aqui é reportada como
 * [InputResult.Failure] em vez de derrubar o app.
 */
internal object HiddenApiInputInjector {

    private const val INJECT_INPUT_EVENT_MODE_ASYNC = 0

    @Volatile private var cachedInjectMethod: Method? = null
    @Volatile private var cachedInputManagerProxy: Any? = null
    @Volatile private var initializationError: String? = null

    /** @return true se o sistema aceitou o evento; lança exceção com mensagem legível em caso de falha. */
    fun injectInputEvent(event: InputEvent): Boolean {
        val (proxy, method) = resolve() ?: throw IllegalStateException(
            initializationError ?: "Não foi possível conectar ao IInputManager via Shizuku."
        )
        return method.invoke(proxy, event, INJECT_INPUT_EVENT_MODE_ASYNC) as Boolean
    }

    @Synchronized
    private fun resolve(): Pair<Any, Method>? {
        cachedInputManagerProxy?.let { proxy ->
            cachedInjectMethod?.let { method -> return proxy to method }
        }

        return try {
            val rawBinder = SystemServiceHelper.getSystemService("input")
            val wrappedBinder = ShizukuBinderWrapper(rawBinder)

            val stubClass = Class.forName("android.hardware.input.IInputManager\$Stub")
            val asInterface = stubClass.getMethod("asInterface", android.os.IBinder::class.java)
            val proxy = asInterface.invoke(null, wrappedBinder)
                ?: throw IllegalStateException("IInputManager.Stub.asInterface retornou nulo")

            val injectMethod = proxy.javaClass.getMethod(
                "injectInputEvent",
                InputEvent::class.java,
                Int::class.javaPrimitiveType,
            )
            injectMethod.isAccessible = true

            cachedInputManagerProxy = proxy
            cachedInjectMethod = injectMethod
            initializationError = null
            proxy to injectMethod
        } catch (e: Exception) {
            initializationError =
                "Falha ao acessar IInputManager por reflexão (API oculta, pode ter mudado " +
                    "nesta versão do Android/fabricante): ${e.message}"
            null
        }
    }
}
