package com.b13.mausepro.ui.session

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.b13.mausepro.overlay.OverlayPermissionHelper
import com.b13.mausepro.session.GameSessionService
import com.b13.mausepro.session.UsageAccessHelper
import com.b13.mausepro.ui.theme.AccentPurple
import com.b13.mausepro.ui.theme.TextSecondary

/**
 * Fluxo "INICIAR JOGO" (seção 11): confirma as duas permissões especiais
 * necessárias (sobreposição + acesso a uso — nunca Acessibilidade, seção 2)
 * e então inicia o [GameSessionService].
 */
@Composable
fun SessionLauncherScreen(
    gamePackageName: String,
    gameName: String,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var overlayGranted by remember { mutableStateOf(OverlayPermissionHelper.isGranted(context)) }
    var usageGranted by remember { mutableStateOf(UsageAccessHelper.isGranted(context)) }

    val overlayLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        overlayGranted = OverlayPermissionHelper.isGranted(context)
    }
    val usageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        usageGranted = UsageAccessHelper.isGranted(context)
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
                Text(gameName, color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleLarge)
            }

            Spacer(Modifier.height(24.dp))

            PermissionRow(
                title = "Sobreposição (painel flutuante)",
                granted = overlayGranted,
                onRequest = { overlayLauncher.launch(OverlayPermissionHelper.requestIntent(context)) },
            )

            Spacer(Modifier.height(12.dp))

            PermissionRow(
                title = "Acesso a uso (saber qual jogo está em 1º plano)",
                granted = usageGranted,
                onRequest = { usageLauncher.launch(UsageAccessHelper.requestIntent()) },
            )

            Spacer(Modifier.height(8.dp))
            Text(
                "Essas duas permissões substituem o Acessibilidade, que o B13 nunca usa (seção 2 do prompt mestre).",
                color = TextSecondary,
                style = MaterialTheme.typography.labelSmall,
            )

            Spacer(Modifier.height(32.dp))

            Button(
                onClick = {
                    GameSessionService.start(context, gamePackageName, gameName)
                    onClose()
                },
                enabled = overlayGranted && usageGranted,
                colors = ButtonDefaults.buttonColors(containerColor = AccentPurple),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("INICIAR JOGO")
            }
        }
    }
}

@Composable
private fun PermissionRow(title: String, granted: Boolean, onRequest: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(title, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
        if (granted) {
            Text("OK", color = Color(0xFF4CAF50))
        } else {
            TextButton(onClick = onRequest) {
                Text("Conceder", color = AccentPurple)
            }
        }
    }
}
