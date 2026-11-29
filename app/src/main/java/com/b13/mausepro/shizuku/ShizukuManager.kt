package com.b13.mausepro.shizuku

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku

/**
 * Módulo exclusivo para Shizuku (seção 12 do prompt mestre).
 *
 * Responsável por: verificar instalação, verificar se o serviço está em
 * execução (binder vivo), solicitar e verificar autorização, tratar
 * desconexão/reconexão e expor mensagens de erro compreensíveis. Nada aqui
 * depende da UI principal — a UI apenas observa [state] e [lastErrorMessage].
 *
 * IMPORTANTE: possuir o binder vivo e a permissão concedida não significa
 * que toda e qualquer injeção de evento será possível (seção 12) — isso é
 * responsabilidade do módulo `input`, que vem na V5, e que deve validar caso
 * a caso o que o Shizuku realmente consegue fazer no aparelho do usuário.
 */
enum class ShizukuState {
    NOT_INSTALLED,
    NOT_RUNNING,
    RUNNING_PERMISSION_DENIED,
    RUNNING_PERMISSION_GRANTED,
}

object ShizukuManager {

    private const val SHIZUKU_PACKAGE_NAME = "moe.shizuku.privileged.api"
    private const val SHIZUKU_DOWNLOAD_URL = "https://shizuku.rikka.app/download/"
    const val PERMISSION_REQUEST_CODE = 9100

    private val _state = MutableStateFlow(ShizukuState.NOT_INSTALLED)
    val state: StateFlow<ShizukuState> = _state.asStateFlow()

    private val _lastErrorMessage = MutableStateFlow<String?>(null)
    val lastErrorMessage: StateFlow<String?> = _lastErrorMessage.asStateFlow()

    private var listenersRegistered = false
    private var appContext: Context? = null

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        // Binder ficou disponível (Shizuku acabou de iniciar, ou o app acabou
        // de ser aberto com o serviço já rodando).
        refresh()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        // Tratamento de desconexão (seção 12): o binder morreu, por exemplo
        // porque o usuário parou o serviço Shizuku manualmente.
        _lastErrorMessage.value =
            "O serviço Shizuku foi desconectado. Abra o app Shizuku novamente para reconectar."
        _state.value = ShizukuState.NOT_RUNNING
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { _, grantResult ->
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                _lastErrorMessage.value = null
                _state.value = ShizukuState.RUNNING_PERMISSION_GRANTED
            } else {
                _lastErrorMessage.value = "Permissão negada no Shizuku. Toque em \"Autorizar\" novamente."
                _state.value = ShizukuState.RUNNING_PERMISSION_DENIED
            }
        }

    /** Chamado uma única vez, em [com.b13.mausepro.B13Application]. */
    fun initialize(context: Context) {
        appContext = context.applicationContext
        if (!listenersRegistered) {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
            listenersRegistered = true
        }
        refresh()
    }

    /** Reavalia o estado atual (instalação → binder → permissão), nessa ordem. */
    fun refresh() {
        val context = appContext ?: return

        if (!isShizukuInstalled(context)) {
            _state.value = ShizukuState.NOT_INSTALLED
            _lastErrorMessage.value = "Shizuku não está instalado neste dispositivo."
            return
        }

        if (!Shizuku.pingBinder()) {
            _state.value = ShizukuState.NOT_RUNNING
            _lastErrorMessage.value =
                "Shizuku está instalado, mas o serviço não está em execução. Abra o app " +
                    "Shizuku e inicie o serviço (via ADB sem fio, cabo, ou root, conforme seu aparelho)."
            return
        }

        if (Shizuku.isPreV11()) {
            _state.value = ShizukuState.NOT_RUNNING
            _lastErrorMessage.value = "Versão do Shizuku é muito antiga (pré-v11) e não é suportada."
            return
        }

        _lastErrorMessage.value = null
        _state.value = if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            ShizukuState.RUNNING_PERMISSION_GRANTED
        } else {
            ShizukuState.RUNNING_PERMISSION_DENIED
        }
    }

    fun isShizukuInstalled(context: Context): Boolean =
        try {
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE_NAME, 0)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }

    /** Dispara o diálogo de autorização do próprio Shizuku. */
    fun requestPermission() {
        if (_state.value != ShizukuState.RUNNING_PERMISSION_DENIED) {
            refresh()
        }
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            _state.value = ShizukuState.RUNNING_PERMISSION_GRANTED
            return
        }
        Shizuku.requestPermission(PERMISSION_REQUEST_CODE)
    }

    /** Intent para abrir o app Shizuku (se instalado) ou a página de download (se não). */
    fun openShizukuOrDownloadIntent(context: Context): Intent {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE_NAME)
        return launchIntent ?: Intent(Intent.ACTION_VIEW, Uri.parse(SHIZUKU_DOWNLOAD_URL))
    }

    fun teardown() {
        if (listenersRegistered) {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(permissionResultListener)
            listenersRegistered = false
        }
    }
}
