package com.b13.mauselite

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.os.Binder
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.util.Log
import rikka.shizuku.Shizuku

/** Cliente app do serviço privilegiado. Toda a leitura /dev/input fica no processo Shizuku. */
object B13Bridge {
    private const val TAG = "B13Bridge"
    private const val DESCRIPTOR = "com.b13.mauselite.IPrivilegedInput"
    const val START = Binder.FIRST_CALL_TRANSACTION
    const val STOP = Binder.FIRST_CALL_TRANSACTION + 1
    const val STATE = Binder.FIRST_CALL_TRANSACTION + 2
    const val STATUS = Binder.FIRST_CALL_TRANSACTION + 3
    const val SHELL = Binder.FIRST_CALL_TRANSACTION + 4

    data class State(
        val foreground: Int,
        val cursorVisible: Boolean,
        val cursorX: Int,
        val cursorY: Int,
        val grabbed: Boolean
    )

    private val main = Handler(Looper.getMainLooper())
    @Volatile private var remote: IBinder? = null
    @Volatile private var lastError = ""
    private var connection: ServiceConnection? = null

    fun shizukuRunning(): Boolean = try {
        Shizuku.pingBinder()
    } catch (_: Throwable) {
        false
    }

    fun granted(): Boolean = shizukuRunning() && try {
        Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) {
        false
    }

    fun identity(): String = if (!shizukuRunning()) {
        "Shizuku não responde"
    } else {
        when (Shizuku.getUid()) {
            0 -> "serviço ativo como root"
            2000 -> "serviço ativo como ADB shell"
            else -> "serviço ativo (UID ${Shizuku.getUid()})"
        }
    }

    @Synchronized
    fun bind(context: Context, callback: (Boolean, String) -> Unit) {
        if (remote?.isBinderAlive == true) {
            callback(true, "conectado")
            return
        }
        if (!granted()) {
            callback(false, "autorize o app no Shizuku")
            return
        }
        if (connection != null) return
        val app = context.applicationContext
        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                if (service?.isBinderAlive == true) {
                    remote = service
                    callback(true, "conectado")
                } else {
                    lastError = "binder morto"
                    callback(false, lastError)
                }
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                remote = null
                callback(false, "serviço desconectado")
            }
        }
        connection = conn
        try {
            val args = Shizuku.UserServiceArgs(
                ComponentName(app.packageName, PrivilegedInputService::class.java.name)
            )
                .daemon(false)
                .processNameSuffix(":b13privileged")
                .debuggable(false)
                .version(1)
            Shizuku.bindUserService(args, conn)
        } catch (error: Throwable) {
            connection = null
            lastError = (error.cause ?: error).message ?: error.javaClass.simpleName
            Log.e(TAG, "Falha ao vincular serviço privilegiado", error)
            callback(false, lastError)
        }
    }

    fun start(
        context: Context,
        config: Prefs.Config,
        targetPackage: String,
        targetUid: Int,
        width: Int,
        height: Int
    ): String? = transact(START, { parcel ->
        parcel.writeString(targetPackage)
        parcel.writeInt(targetUid)
        parcel.writeString(config.toJson())
        parcel.writeInt(width)
        parcel.writeInt(height)
    }, { reply -> reply.readString().orEmpty() })

    fun stop(full: Boolean = false) {
        transact(STOP, { it.writeInt(if (full) 1 else 0) }, { })
    }

    fun state(): State? = transact(STATE, { }, { reply ->
        State(
            foreground = reply.readInt(),
            cursorVisible = reply.readInt() == 1,
            cursorX = reply.readInt(),
            cursorY = reply.readInt(),
            grabbed = reply.readInt() == 1
        )
    })

    fun status(): String? = transact(STATUS, { }, { reply -> reply.readString().orEmpty() })

    fun shell(command: String): String? = transact(SHELL, { it.writeString(command) }, { reply ->
        reply.readString().orEmpty()
    })

    private fun <T> transact(code: Int, write: (Parcel) -> Unit, read: (Parcel) -> T): T? {
        val binder = remote?.takeIf { it.isBinderAlive } ?: return null
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(DESCRIPTOR)
            write(data)
            binder.transact(code, data, reply, 0)
            reply.readException()
            read(reply)
        } catch (error: Throwable) {
            lastError = (error.cause ?: error).message ?: error.javaClass.simpleName
            Log.w(TAG, "Transação $code falhou: $lastError")
            null
        } finally {
            data.recycle()
            reply.recycle()
        }
    }
}
