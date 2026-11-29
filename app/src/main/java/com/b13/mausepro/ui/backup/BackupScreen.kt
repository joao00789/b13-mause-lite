package com.b13.mausepro.ui.backup

import android.app.Application
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.b13.mausepro.profiles.BackupRepository
import com.b13.mausepro.storage.AppDatabase
import com.b13.mausepro.ui.theme.AccentPurple
import com.b13.mausepro.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.*

private class BackupViewModel(application: Application) : AndroidViewModel(application) {
    val repository = BackupRepository(AppDatabase.getInstance(application))
    var statusMessage by mutableStateOf<String?>(null)
        private set

    fun setStatus(message: String) {
        statusMessage = message
    }
}

/**
 * Backup completo (seção 14): exporta todos os perfis/mapas num único
 * arquivo JSON versionado, e permite restaurar a partir de um arquivo
 * assim. Validação de arquivo inválido mostra o motivo em vez de travar.
 */
@Composable
fun BackupScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val viewModel: BackupViewModel = viewModel()
    val scope = rememberCoroutineScope()

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val json = viewModel.repository.exportFullBackup()
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    OutputStreamWriter(stream).use { it.write(json) }
                }
            }.onSuccess {
                viewModel.setStatus("Backup exportado com sucesso.")
            }.onFailure {
                viewModel.setStatus("Falha ao exportar: ${it.message}")
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val json = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BufferedReader(InputStreamReader(stream)).readText()
                } ?: throw IllegalStateException("Não foi possível ler o arquivo selecionado.")
                viewModel.repository.importBackup(json)
            }.onSuccess { imported ->
                viewModel.setStatus("Backup restaurado: ${imported.size} jogo(s).")
            }.onFailure {
                // Seção 14: "validar arquivos importados antes de aplicá-los" — qualquer
                // problema vira uma mensagem legível, nunca uma falha silenciosa.
                viewModel.setStatus("Arquivo inválido: ${it.message}")
            }
        }
    }

    val importSingleProfileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val json = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BufferedReader(InputStreamReader(stream)).readText()
                } ?: throw IllegalStateException("Não foi possível ler o arquivo selecionado.")
                viewModel.repository.importProfile(json)
            }.onSuccess { imported ->
                viewModel.setStatus("Perfil de \"${imported.profile.appName}\" importado.")
            }.onFailure {
                viewModel.setStatus("Arquivo inválido: ${it.message}")
            }
        }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .fillMaxSize(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground)
                }
                Text("Backup e restauração", color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleLarge)
            }

            Spacer(Modifier.height(24.dp))

            Button(
                onClick = {
                    val stamp = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.getDefault()).format(Date())
                    exportLauncher.launch("b13-backup-$stamp.json")
                },
                colors = ButtonDefaults.buttonColors(containerColor = AccentPurple),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Exportar backup completo")
            }

            Spacer(Modifier.height(12.dp))

            OutlinedButton(
                onClick = { importLauncher.launch(arrayOf("application/json")) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Restaurar backup completo")
            }

            Spacer(Modifier.height(12.dp))

            OutlinedButton(
                onClick = { importSingleProfileLauncher.launch(arrayOf("application/json")) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Importar perfil de um jogo")
            }

            Spacer(Modifier.height(16.dp))

            viewModel.statusMessage?.let {
                Text(it, color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
