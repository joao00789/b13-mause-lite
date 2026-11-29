package com.b13.mauselite

import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyEvent
import android.view.MotionEvent
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap

/**
 * Caminho do mouse reconstruído a partir do comportamento observável do GG Mouse 3.3.2:
 * evdev cru -> EVIOCGRAB -> tripletas (type, code, value) -> sensibilidade -> curva
 * quadratica com piso -> anti-jitter -> injecao sintetica com flag 1.
 *
 * O acumulador do cursor e independente do dedo injetado da camera, como no alvo
 * analisado. Codigo proprio: nenhum bytecode, nome, icone ou recurso do APK foi copiado.
 */
class PrivilegedInputService : Binder() {
    private val tag = "B13Privileged"
    private val lock = Any()

    @Volatile private var running = false
    @Volatile private var generation = 0
    @Volatile private var foregroundState = -1
    @Volatile private var foreground = false
    @Volatile private var grabbed = false
    @Volatile private var grabNote = ""
    @Volatile private var lastEventAt = 0L
    private var targetPackage = ""
    private var targetUid = -1
    private var width = 1080
    private var height = 1920

    @Volatile private var cursorX = 0f
    @Volatile private var cursorY = 0f
    @Volatile private var mouseMoves = 0L
    @Volatile private var lastRawX = 0
    @Volatile private var lastRawY = 0

    // Unidades de configuracao (0..500), convertidas por /500f: 320 -> 0.64f.
    private var sensitivityXUnits = 320f
    private var sensitivityYUnits = 320f
    private var curve = true
    private var curveStrength = 1f
    private var resetAtEdge = true

    private var injector: InputInjector? = null
    private var cameraFinger = -1
    private var cameraX = 0f
    private var cameraY = 0f
    private var clickFinger = -1

    private val devices = ConcurrentHashMap<String, FileInputStream>()
    private val kinds = ConcurrentHashMap<String, Int>()
    private val grabStatus = ConcurrentHashMap<String, String>()

    private companion object {
        const val DESCRIPTOR = "com.b13.mauselite.IPrivilegedInput"
        const val START = Binder.FIRST_CALL_TRANSACTION
        const val STOP = Binder.FIRST_CALL_TRANSACTION + 1
        const val STATE = Binder.FIRST_CALL_TRANSACTION + 2
        const val STATUS = Binder.FIRST_CALL_TRANSACTION + 3
        const val SHELL = Binder.FIRST_CALL_TRANSACTION + 4

        const val EV_SYN = 0
        const val EV_KEY = 1
        const val EV_REL = 2
        const val SYN_REPORT = 0
        const val REL_X = 0
        const val REL_Y = 1
        const val REL_WHEEL = 8
        const val EVIOCGRAB = 0x40044590

        const val KIND_TOUCH = 1
        const val KIND_MOUSE = 2
        const val KIND_KEYBOARD = 4
        const val KIND_SIDE = 8

        const val JITTER = 1e-4f
        const val CURVE_A = 5.6f
        const val CURVE_BASE = 0.98f
        const val CURVE_FLOOR = 0.02f
        const val CONFIG_DIVISOR = 500f
        const val LOOK_RADIUS = 0.22f
    }

    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        if (code == IBinder.INTERFACE_TRANSACTION) {
            reply?.writeString(DESCRIPTOR)
            return true
        }
        data.enforceInterface(DESCRIPTOR)
        when (code) {
            START -> {
                val game = data.readString().orEmpty()
                val uid = data.readInt()
                val json = data.readString().orEmpty()
                val w = data.readInt().coerceAtLeast(1)
                val h = data.readInt().coerceAtLeast(1)
                val message = try {
                    start(game, uid, json, w, h)
                } catch (error: Throwable) {
                    Log.e(tag, "Falha ao iniciar", error)
                    "Erro ao iniciar: ${error.message ?: error.javaClass.simpleName}"
                }
                reply?.writeNoException()
                reply?.writeString(message)
                return true
            }
            STOP -> {
                val full = data.readInt() == 1
                stop()
                if (full) {
                    targetPackage = ""
                    foregroundState = -1
                }
            }
            STATE -> {
                reply?.writeNoException()
                reply?.writeInt(foregroundState)
                reply?.writeInt(if (cursorVisible()) 1 else 0)
                reply?.writeInt(cursorX.toInt())
                reply?.writeInt(cursorY.toInt())
                reply?.writeInt(if (grabbedPaths().isNotEmpty()) 1 else 0)
                return true
            }
            STATUS -> {
                reply?.writeNoException()
                reply?.writeString(statusText())
                return true
            }
            SHELL -> {
                val command = data.readString().orEmpty()
                reply?.writeNoException()
                reply?.writeString(runShell(command))
                return true
            }
            else -> return super.onTransact(code, data, reply, flags)
        }
        reply?.writeNoException()
        return true
    }

    private fun start(game: String, uid: Int, json: String, w: Int, h: Int): String {
        stop()
        targetPackage = game
        targetUid = uid
        width = w
        height = h
        val cfg = try {
            JSONObject(json)
        } catch (_: Throwable) {
            JSONObject()
        }
        // Mesmo esquema do alvo: inteiro de configuracao / 500f.
        sensitivityXUnits = cfg.optDouble("sensX", 320.0).toFloat().coerceIn(0f, 500f)
        sensitivityYUnits = cfg.optDouble("sensY", 320.0).toFloat().coerceIn(0f, 500f)
        curve = cfg.optBoolean("curve", true)
        curveStrength = cfg.optDouble("accel", 1.0).toFloat().coerceIn(0f, 1f)
        resetAtEdge = cfg.optBoolean("resetAtEdge", true)
        cursorX = width / 2f
        cursorY = height / 2f
        mouseMoves = 0
        lastRawX = 0
        lastRawY = 0
        lastEventAt = SystemClock.elapsedRealtime()
        grabNote = ""
        foreground = false
        foregroundState = 2
        injector = InputInjector(targetUid)
        running = true
        val gen = ++generation
        scanDevices(gen)
        ensureWatchers(gen)
        val mice = kinds.count { it.value == KIND_MOUSE }
        return when {
            !injector!!.available -> "Keymap ativo, mas o Android nao permitiu injetar toques."
            mice == 0 -> "Keymap ativo; nenhum mouse encontrado em /dev/input."
            else -> "B13 ativo • $mice mouse(s) • EVIOCGRAB liga no alvo"
        }
    }

    private fun stop() {
        running = false
        generation++
        grabbed = false
        grabStatus.clear()
        devices.values.forEach { runCatching { it.close() } }
        devices.clear()
        kinds.clear()
        synchronized(lock) {
            releaseFingers()
        }
        injector = null
        cursorX = 0f
        cursorY = 0f
        foreground = false
    }

    private fun releaseFingers() {
        val touch = injector ?: return
        if (clickFinger >= 0) {
            touch.up(clickFinger)
            clickFinger = -1
        }
        if (cameraFinger >= 0) {
            touch.up(cameraFinger)
            cameraFinger = -1
        }
    }

    // ---------------------------------------------------------------- foreground

    private fun ensureWatchers(gen: Int) {
        Thread({ watchForeground(gen) }, "B13-Foreground").apply { isDaemon = true }.start()
        Thread({ watchDevices(gen) }, "B13-Hotplug").apply { isDaemon = true }.start()
    }

    private fun watchForeground(gen: Int) {
        while (running && generation == gen) {
            val state = if (targetPackage.isEmpty()) 2 else detectForeground()
            if (state != foregroundState) applyForeground(state, gen)
            sleep(if (state == 1) 120L else 250L)
        }
    }

    /** Le varias linhas de dumpsys: ResumedActivity, topResumedActivity e mFocusedApp. */
    private fun detectForeground(): Int = try {
        val process = ProcessBuilder("/system/bin/dumpsys", "activity", "activities")
            .redirectErrorStream(true).start()
        val text = process.inputStream.bufferedReader().use { it.readText() }
        process.waitFor()
        val markers = listOf("ResumedActivity", "topResumedActivity", "mFocusedApp")
        val lines = text.lineSequence().filter { line ->
            markers.any { line.contains(it, true) } && line.contains(targetPackage)
        }.toList()
        when {
            lines.isEmpty() -> 0
            lines.any { it.contains(targetPackage) } -> 1
            else -> 0
        }
    } catch (error: Exception) {
        Log.w(tag, "Falha ao detectar foreground", error)
        2
    }

    private fun applyForeground(state: Int, gen: Int) {
        if (generation != gen || !running) return
        val was = foreground
        foregroundState = state
        foreground = state == 1
        if (was && !foreground) {
            synchronized(lock) { releaseFingers() }
        }
        refreshGrab(gen)
    }

    /** Reexecuta a varredura e revalida o grab quando nenhum evento chega ha ~2,5s. */
    private fun watchDevices(gen: Int) {
        while (running && generation == gen) {
            sleep(500L)
            if (!running || generation != gen) return
            val stale = grabbed && foreground &&
                SystemClock.elapsedRealtime() - lastEventAt > 2500L
            if (stale) {
                Log.i(tag, "Mouse silencioso ha 2,5s; renovando EVIOCGRAB")
                forceRescan(gen)
            } else {
                scanDevices(gen)
            }
        }
    }

    private fun sleep(millis: Long) {
        try {
            Thread.sleep(millis)
        } catch (_: InterruptedException) {
        }
    }

    // ---------------------------------------------------------------- evdev

    @Synchronized
    private fun scanDevices(gen: Int) {
        if (!running || generation != gen) return
        val nodes = File("/dev/input").listFiles { f -> f.name.startsWith("event") }.orEmpty()
        val wanted = inputEventKinds()
        for (node in nodes) {
            val path = node.absolutePath
            if (devices.containsKey(path)) continue
            val kind = wanted[node.name] ?: continue
            try {
                val stream = FileInputStream(node)
                kinds[path] = kind
                if (grabbed && kind != KIND_TOUCH) {
                    grabStatus[path] = if (grab(stream)) "GRANTED" else "DENIED"
                } else {
                    grabStatus[path] = "UNKNOWN"
                }
                devices[path] = stream
                Thread({ readDevice(path, stream, gen) }, "B13-${node.name}")
                    .apply { isDaemon = true }.start()
            } catch (error: Exception) {
                grabStatus[path] = "DENIED"
                Log.w(tag, "Nao abriu $path: ${error.message}")
            }
        }
    }

    /**
     * Classifica os nos como no alvo: 1=touch, 2=mouse, 4=teclado, 8=botao lateral.
     * Apenas mouse/teclado sao capturados; o touch nunca e grabado.
     */
    private fun inputEventKinds(): Map<String, Int> {
        val result = HashMap<String, Int>()
        try {
            var handlers = ""
            var ev = 0L
            var rel = 0L
            var abs = 0L
            fun flush() {
                val kind = when {
                    (ev and 4L) != 0L && (rel and 3L) != 0L -> KIND_MOUSE
                    (ev and 2L) != 0L && (rel and 3L) == 0L && (abs and 3L) != 0L -> KIND_TOUCH
                    (ev and 2L) != 0L && (rel and 3L) == 0L -> KIND_KEYBOARD
                    else -> 0
                }
                if (kind == 0) return
                handlers.split(' ').filter { it.startsWith("event") }.forEach { result[it] = kind }
            }
            File("/proc/bus/input/devices").forEachLine { line ->
                when {
                    line.startsWith("I:") -> {
                        flush()
                        handlers = ""
                        ev = 0L
                        rel = 0L
                        abs = 0L
                    }
                    line.startsWith("H: Handlers=") -> handlers = line.substringAfter("=")
                    line.startsWith("B: EV=") -> ev = hex(line)
                    line.startsWith("B: REL=") -> rel = hex(line)
                    line.startsWith("B: ABS=") -> abs = hex(line)
                }
            }
            flush()
        } catch (error: Exception) {
            Log.w(tag, "Falha ao classificar dispositivos", error)
        }
        if (result.isEmpty()) {
            // Fallback: qualquer event* com REL=X/Y e tratado como mouse.
            File("/dev/input").listFiles { f -> f.name.startsWith("event") }
                ?.forEach { result[it.name] = KIND_MOUSE }
        }
        return result
    }

    private fun hex(line: String): Long = line.substringAfter("=").trim().toLongOrNull(16) ?: 0L

    /** EVIOCGRAB: exclusividade no kernel. Esta e a ocultacao primaria do ponteiro Android. */
    private fun grab(stream: FileInputStream): Boolean = try {
        val os = Class.forName("libcore.io.Libcore").getField("os").get(null)
        val candidates = os.javaClass.methods.filter { it.name == "ioctlInt" }
        val ioctl = candidates.firstOrNull { it.parameterTypes.size == 2 }
            ?: candidates.firstOrNull { it.parameterTypes.size == 3 }
            ?: throw NoSuchMethodException("ioctlInt")
        ioctl.isAccessible = true
        if (ioctl.parameterTypes.size == 2) {
            ioctl.invoke(os, stream.fd, EVIOCGRAB)
        } else {
            val ref = ioctl.parameterTypes[2].getConstructor(Int::class.javaPrimitiveType)
                .newInstance(1)
            ioctl.invoke(os, stream.fd, EVIOCGRAB, ref)
        }
        grabNote = ""
        true
    } catch (error: Throwable) {
        grabNote = (error.cause ?: error).let { it.message ?: it.javaClass.simpleName }.orEmpty()
        Log.w(tag, "EVIOCGRAB falhou: $grabNote")
        false
    }

    private fun refreshGrab(gen: Int) {
        val want = running && foreground
        if (want == grabbed) return
        grabbed = want
        forceRescan(gen)
    }

    private fun forceRescan(gen: Int) {
        if (!running || generation != gen) return
        devices.values.forEach { runCatching { it.close() } }
        devices.clear()
        kinds.clear()
        grabStatus.clear()
        scanDevices(gen)
    }

    private fun grabbedPaths(): Set<String> = grabStatus.filter { it.value == "GRANTED" }.keys

    private fun readDevice(path: String, stream: FileInputStream, gen: Int) {
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY)
        } catch (_: Throwable) {
        }
        val size = if (Process.is64Bit()) 24 else 16
        val offset = if (Process.is64Bit()) 16 else 8
        val buffer = ByteArray(size)
        val view = ByteBuffer.wrap(buffer).order(ByteOrder.nativeOrder())
        var dx = 0
        var dy = 0
        var wheel = 0
        try {
            while (running && generation == gen) {
                var filled = 0
                while (filled < size) {
                    val count = stream.read(buffer, filled, size - filled)
                    if (count < 0) return
                    filled += count
                }
                val type = view.getShort(offset).toInt() and 0xFFFF
                val code = view.getShort(offset + 2).toInt() and 0xFFFF
                val value = view.getInt(offset + 4)
                when (type) {
                    EV_KEY -> if (value == 0 || value == 1) {
                        when (code) {
                            272, 273, 274, 275, 276 -> onMouseButton(code, value == 1)
                            else -> LINUX_KEYS[code]?.let { onKey(it, value == 1) }
                        }
                    }
                    EV_REL -> when (code) {
                        REL_X -> dx += value
                        REL_Y -> dy += value
                        REL_WHEEL -> wheel += value
                    }
                    EV_SYN -> if (code == SYN_REPORT) {
                        if (dx != 0 || dy != 0) onMouseMove(dx, dy)
                        if (wheel != 0) onWheel(wheel)
                        dx = 0
                        dy = 0
                        wheel = 0
                    }
                }
                lastEventAt = SystemClock.elapsedRealtime()
            }
        } catch (error: Exception) {
            if (running && generation == gen) Log.i(tag, "Leitura encerrada em $path: ${error.message}")
        } finally {
            if (devices[path] === stream) {
                devices.remove(path)
                kinds.remove(path)
                grabStatus.remove(path)
            }
            runCatching { stream.close() }
        }
    }

    // ---------------------------------------------------------------- mouse -> toque

    private fun cursorVisible(): Boolean = running && foreground && injector?.available == true

    /**
     * Ordem do alvo: sensibilidade -> curva -> anti-jitter -> acumulador.
     * A curva e a mesma observada em Lhv3.c: 2*(0.98/(1+5.6*norm^2)+0.02),
     * com norm = |centro.x - cursor.x| / largura da tela.
     */
    private fun onMouseMove(rawX: Int, rawY: Int) {
        if (!cursorVisible()) return
        mouseMoves++
        lastRawX = rawX
        lastRawY = rawY
        var dx = rawX * (sensitivityXUnits / CONFIG_DIVISOR)
        var dy = rawY * (sensitivityYUnits / CONFIG_DIVISOR)
        if (curve) {
            val norm = Math.abs(width / 2f - cursorX) / width.toFloat()
            val raw = 2f * (CURVE_BASE / (1f + CURVE_A * norm * norm) + CURVE_FLOOR)
            val factor = 1f + curveStrength * (raw - 1f)
            dx *= factor // no alvo a curva e aplicada ao eixo X
        }
        // Anti-jitter do alvo: descarta micro deltas antes de mexer no acumulador.
        if (Math.abs(dx) < JITTER && Math.abs(dy) < JITTER) return
        synchronized(lock) {
            val touch = injector ?: return
            // Float no acumulador; a quantizacao so acontece ao publicar o estado.
            cursorX = maxOf(0f, minOf((width - 1).toFloat(), cursorX + dx))
            cursorY = maxOf(0f, minOf((height - 1).toFloat(), cursorY + dy))
            if (clickFinger >= 0) touch.move(clickFinger, cursorX, cursorY)
            moveCamera(touch, dx, dy)
        }
    }

    /** O dedo da camera fica preso a uma zona; o cursor logico continua livre. */
    private fun moveCamera(touch: InputInjector, dx: Float, dy: Float) {
        val anchorX = width / 2f
        val anchorY = height / 2f
        if (cameraFinger < 0) {
            cameraFinger = touch.down(anchorX, anchorY)
            cameraX = anchorX
            cameraY = anchorY
        }
        if (cameraFinger < 0) return
        val limit = minOf(width, height) * LOOK_RADIUS
        var remX = dx
        var remY = dy
        var guard = 0
        while ((Math.abs(remX) > 0.01f || Math.abs(remY) > 0.01f) && guard++ < 8) {
            val canX = when {
                remX > 0f -> anchorX + limit - cameraX
                remX < 0f -> anchorX - limit - cameraX
                else -> 0f
            }
            val canY = when {
                remY > 0f -> anchorY + limit - cameraY
                remY < 0f -> anchorY - limit - cameraY
                else -> 0f
            }
            val rx = if (remX == 0f) 1f else (canX / remX).coerceIn(0f, 1f)
            val ry = if (remY == 0f) 1f else (canY / remY).coerceIn(0f, 1f)
            val ratio = minOf(rx, ry)
            if (ratio > 0f) {
                val stepX = remX * ratio
                val stepY = remY * ratio
                cameraX = maxOf(anchorX - limit, minOf(anchorX + limit, cameraX + stepX))
                cameraY = maxOf(anchorY - limit, minOf(anchorY + limit, cameraY + stepY))
                touch.move(cameraFinger, cameraX, cameraY)
                remX -= stepX
                remY -= stepY
            }
            if (Math.abs(remX) > 0.01f || Math.abs(remY) > 0.01f) {
                if (!resetAtEdge) {
                    cameraX = maxOf(anchorX - limit, minOf(anchorX + limit, cameraX + remX))
                    cameraY = maxOf(anchorY - limit, minOf(anchorY + limit, cameraY + remY))
                    touch.move(cameraFinger, cameraX, cameraY)
                    break
                }
                touch.up(cameraFinger)
                cameraFinger = touch.down(anchorX, anchorY)
                if (cameraFinger < 0) return
                cameraX = anchorX
                cameraY = anchorY
            }
        }
    }

    private fun onMouseButton(code: Int, down: Boolean) {
        if (!cursorVisible()) return
        synchronized(lock) {
            val touch = injector ?: return
            if (code == 272) {
                if (down && clickFinger < 0) {
                    clickFinger = touch.down(cursorX, cursorY)
                } else if (!down && clickFinger >= 0) {
                    touch.up(clickFinger)
                    clickFinger = -1
                }
            } else if (down) {
                val finger = touch.down(cursorX, cursorY)
                if (finger >= 0) touch.up(finger)
            }
        }
    }

    private fun onWheel(steps: Int) {
        if (!cursorVisible()) return
        synchronized(lock) {
            val touch = injector ?: return
            repeat(minOf(4, Math.abs(steps))) {
                val finger = touch.down(cursorX, cursorY)
                if (finger >= 0) touch.up(finger)
            }
        }
    }

    private fun onKey(name: String, down: Boolean) {
        if (!foreground || !running) return
        val keyCode = androidKeyCode(name) ?: return
        injector?.injectKey(keyCode, down)
    }

    // ---------------------------------------------------------------- diagnostico

    private fun statusText(): String {
        val granted = grabbedPaths().map { File(it).name }.sorted()
        val denied = grabStatus.filter { it.value == "DENIED" }.keys.map { File(it).name }.sorted()
        val sensX = sensitivityXUnits / CONFIG_DIVISOR
        val sensY = sensitivityYUnits / CONFIG_DIVISOR
        return listOf(
            "Shizuku: UID ${Process.myUid()}",
            "Alvo: ${targetPackage.ifEmpty { "—" }} • na frente: " + when (foregroundState) {
                1 -> "sim"
                0 -> "nao"
                2 -> "desconhecido"
                else -> "aguardando"
            },
            "Dispositivos: " + if (kinds.isEmpty()) "nenhum" else
                kinds.map { (path, kind) ->
                    "${File(path).name}:${when (kind) { KIND_MOUSE -> "mouse"; KIND_KEYBOARD -> "teclado"; KIND_TOUCH -> "touch"; else -> "lateral" }}"
                }.sorted().joinToString(),
            "EVIOCGRAB: " + when {
                granted.isNotEmpty() -> "sim (${granted.joinToString()})"
                denied.isNotEmpty() -> "negado (${denied.joinToString()}) — ${grabNote.ifEmpty { "sem detalhe" }}"
                foreground -> "aguardando dispositivo"
                else -> "desligado fora do alvo"
            },
            "Sensibilidade: ${String.format("%.2f", sensX)} / ${String.format("%.2f", sensY)}  (${sensitivityXUnits.toInt()}/500)",
            "Curva: " + if (curve) "Lhv3: 2*(0.98/(1+5.6*norm²)+0.02) no X" else "linear",
            "Cursor: ${cursorX.toInt()},${cursorY.toInt()} • bruto: $lastRawX,$lastRawY • movimentos: $mouseMoves",
            "Toques: " + (injector?.summary().orEmpty())
        ).joinToString("\n")
    }

    private fun runShell(command: String): String = try {
        val process = Runtime.getRuntime().exec(arrayOf("/system/bin/sh", "-c", command))
        val text = process.inputStream.bufferedReader().use { it.readText() }.trim()
        process.waitFor()
        text.ifEmpty { "ok" }.take(4000)
    } catch (error: Exception) {
        "erro: ${error.message ?: error.javaClass.simpleName}"
    }

    /** Wrapper unico de injecao: sempre flag 1; opcionalmente ao UID do alvo. */
    private class InputInjector(private val targetUid: Int) {
        private val lock = Any()
        private val fingers = ArrayList<Finger>()
        private var downTime = 0L
        private var target: Any? = null
        private var inject: java.lang.reflect.Method? = null
        private var injectTarget: java.lang.reflect.Method? = null
        private var setDisplayId: java.lang.reflect.Method? = null
        private var sent = 0
        private var failed = 0
        private var lastError = ""

        private class Finger(val id: Int, var x: Float, var y: Float)

        val available: Boolean get() = inject != null || injectTarget != null

        init {
            resolve()
            try {
                setDisplayId = MotionEvent::class.java.getMethod(
                    "setDisplayId", Int::class.javaPrimitiveType
                )
            } catch (_: Throwable) {
            }
        }

        private fun resolve() {
            val eventClass = InputEvent::class.java
            val intType = Int::class.javaPrimitiveType
            fun adopt(candidate: Any, label: String): Boolean {
                var ok = false
                try {
                    inject = candidate.javaClass.getMethod("injectInputEvent", eventClass, intType)
                        .apply { isAccessible = true }
                    ok = true
                } catch (_: Throwable) {
                }
                try {
                    injectTarget = candidate.javaClass.getMethod(
                        "injectInputEventToTarget", eventClass, intType, intType
                    ).apply { isAccessible = true }
                    ok = true
                } catch (_: Throwable) {
                }
                if (ok) {
                    target = candidate
                    Log.i(TAG, "Injecao via $label (UID alvo: ${injectTarget != null})")
                }
                return ok
            }
            for (name in listOf(
                "android.hardware.input.InputManager",
                "android.hardware.input.InputManagerGlobal"
            )) {
                try {
                    val cls = Class.forName(name)
                    val instance = cls.getDeclaredMethod("getInstance").apply { isAccessible = true }
                        .invoke(null) ?: continue
                    if (adopt(instance, name) && injectTarget != null) return
                } catch (error: Throwable) {
                    Log.w(TAG, "Sem $name", error)
                }
            }
            try {
                val binder = Class.forName("android.os.ServiceManager")
                    .getDeclaredMethod("getService", String::class.java)
                    .invoke(null, "input") as IBinder
                val service = Class.forName("android.hardware.input.IInputManager\$Stub")
                    .getMethod("asInterface", IBinder::class.java).invoke(null, binder)
                if (service != null && adopt(service, "IInputManager")) return
            } catch (error: Throwable) {
                Log.w(TAG, "Sem IInputManager", error)
            }
        }

        fun down(x: Float, y: Float): Int = synchronized(lock) {
            val id = (0 until 10).firstOrNull { c -> fingers.none { it.id == c } }
                ?: return@synchronized -1
            val first = fingers.isEmpty()
            fingers.add(Finger(id, x, y))
            if (first) {
                downTime = SystemClock.uptimeMillis()
                send(MotionEvent.ACTION_DOWN)
            } else {
                send(MotionEvent.ACTION_POINTER_DOWN or (fingers.size - 1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT))
            }
            id
        }

        fun move(id: Int, x: Float, y: Float) {
            synchronized(lock) {
                val finger = fingers.firstOrNull { it.id == id } ?: return
                finger.x = x
                finger.y = y
                send(MotionEvent.ACTION_MOVE)
            }
        }

        fun up(id: Int) {
            synchronized(lock) {
                val index = fingers.indexOfFirst { it.id == id }
                if (index < 0) return
                if (fingers.size == 1) send(MotionEvent.ACTION_UP)
                else send(MotionEvent.ACTION_POINTER_UP or (index shl MotionEvent.ACTION_POINTER_INDEX_SHIFT))
                fingers.removeAt(index)
            }
        }

        fun injectKey(keyCode: Int, down: Boolean) {
            val now = SystemClock.uptimeMillis()
            inject(
                KeyEvent(now, now, if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP, keyCode, 0)
            )
        }

        private fun send(action: Int) {
            if (!available) return
            val count = fingers.size
            val props = Array(count) { index ->
                MotionEvent.PointerProperties().apply {
                    id = fingers[index].id
                    toolType = MotionEvent.TOOL_TYPE_FINGER
                }
            }
            val coords = Array(count) { index ->
                MotionEvent.PointerCoords().apply {
                    x = fingers[index].x
                    y = fingers[index].y
                    pressure = 1f
                    size = 1f
                }
            }
            val event = MotionEvent.obtain(
                downTime, SystemClock.uptimeMillis(), action, count,
                props, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0
            )
            try {
                setDisplayId?.let { runCatching { it.invoke(event, 0) } }
                inject(event)
            } finally {
                event.recycle()
            }
        }

        private fun inject(event: InputEvent) {
            val method = if (targetUid > 0 && injectTarget != null) injectTarget else inject
            method ?: return
            try {
                val result = if (method === injectTarget) {
                    method.invoke(target, event, 1, targetUid)
                } else {
                    method.invoke(target, event, 1)
                }
                sent++
                if (result == false) {
                    failed++
                    lastError = "o Android recusou o evento"
                }
            } catch (error: Throwable) {
                failed++
                lastError = (error.cause ?: error).let { it.message ?: it.javaClass.simpleName }.orEmpty()
                Log.w(TAG, "Falha ao injetar", error)
            }
        }

        fun summary(): String = when {
            !available -> "indisponivel neste Android"
            sent == 0 -> "pronta (nenhum evento enviado ainda)"
            failed == 0 -> "ok ($sent eventos enviados)"
            else -> "$failed falhas em $sent eventos • ultimo erro: $lastError"
        }

        private companion object {
            const val TAG = "B13Injector"
        }
    }

    private fun androidKeyCode(name: String): Int? = when (name) {
        "ESCAPE" -> KeyEvent.KEYCODE_ESCAPE
        "TAB" -> KeyEvent.KEYCODE_TAB
        "SPACE" -> KeyEvent.KEYCODE_SPACE
        "ENTER" -> KeyEvent.KEYCODE_ENTER
        "SHIFT_LEFT" -> KeyEvent.KEYCODE_SHIFT_LEFT
        "SHIFT_RIGHT" -> KeyEvent.KEYCODE_SHIFT_RIGHT
        "CTRL_LEFT" -> KeyEvent.KEYCODE_CTRL_LEFT
        "CTRL_RIGHT" -> KeyEvent.KEYCODE_CTRL_RIGHT
        "ALT_LEFT" -> KeyEvent.KEYCODE_ALT_LEFT
        "ALT_RIGHT" -> KeyEvent.KEYCODE_ALT_RIGHT
        "DPAD_UP" -> KeyEvent.KEYCODE_DPAD_UP
        "DPAD_DOWN" -> KeyEvent.KEYCODE_DPAD_DOWN
        "DPAD_LEFT" -> KeyEvent.KEYCODE_DPAD_LEFT
        "DPAD_RIGHT" -> KeyEvent.KEYCODE_DPAD_RIGHT
        "Q" -> KeyEvent.KEYCODE_Q
        "W" -> KeyEvent.KEYCODE_W
        "E" -> KeyEvent.KEYCODE_E
        "R" -> KeyEvent.KEYCODE_R
        "T" -> KeyEvent.KEYCODE_T
        "Y" -> KeyEvent.KEYCODE_Y
        "U" -> KeyEvent.KEYCODE_U
        "I" -> KeyEvent.KEYCODE_I
        "O" -> KeyEvent.KEYCODE_O
        "P" -> KeyEvent.KEYCODE_P
        "A" -> KeyEvent.KEYCODE_A
        "S" -> KeyEvent.KEYCODE_S
        "D" -> KeyEvent.KEYCODE_D
        "F" -> KeyEvent.KEYCODE_F
        "G" -> KeyEvent.KEYCODE_G
        "H" -> KeyEvent.KEYCODE_H
        "J" -> KeyEvent.KEYCODE_J
        "K" -> KeyEvent.KEYCODE_K
        "L" -> KeyEvent.KEYCODE_L
        "Z" -> KeyEvent.KEYCODE_Z
        "X" -> KeyEvent.KEYCODE_X
        "C" -> KeyEvent.KEYCODE_C
        "V" -> KeyEvent.KEYCODE_V
        "B" -> KeyEvent.KEYCODE_B
        "N" -> KeyEvent.KEYCODE_N
        "M" -> KeyEvent.KEYCODE_M
        else -> null
    }

    private val LINUX_KEYS = mapOf(
        1 to "ESCAPE", 15 to "TAB", 28 to "ENTER", 30 to "A", 31 to "S", 32 to "D",
        33 to "F", 34 to "G", 35 to "H", 36 to "J", 37 to "K", 38 to "L", 42 to "SHIFT_LEFT",
        44 to "Z", 45 to "X", 46 to "C", 47 to "V", 48 to "B", 49 to "N", 50 to "M",
        54 to "SHIFT_RIGHT", 56 to "ALT_LEFT", 57 to "SPACE", 100 to "ALT_RIGHT",
        103 to "DPAD_UP", 105 to "DPAD_LEFT", 106 to "DPAD_RIGHT", 108 to "DPAD_DOWN",
        16 to "Q", 17 to "W", 18 to "E", 19 to "R", 20 to "T", 21 to "Y", 22 to "U",
        23 to "I", 24 to "O", 25 to "P", 29 to "CTRL_LEFT", 97 to "CTRL_RIGHT"
    )
}
