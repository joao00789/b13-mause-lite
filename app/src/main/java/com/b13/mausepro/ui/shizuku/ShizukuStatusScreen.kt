package com.b13.mausepro.ui.shizuku

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.b13.mausepro.shizuku.ShizukuState
import com.b13.mausepro.ui.theme.AccentPurple
import com.b13.mausepro.ui.theme.SurfaceGraphite
import com.b13.mausepro.ui.theme.SurfaceGraphiteElevated
import com.b13.mausepro.ui.theme.TextSecondary

/**
 * Tela pequena de status do Shizuku (seção 12 do prompt mestre): mostra o
 * estado atual (instalado / rodando / permissão) e a ação correspondente.
 */
@Composable
fun ShizukuStatusScreen(
    onClose: () -> Unit,
    viewModel: ShizukuStatusViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()

    LaunchedEffect(Unit) { viewModel.refresh() }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .fillMaxSize()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground)
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    "Status do Shizuku",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            Spacer(Modifier.height(20.dp))

            StatusCard(state = state)

            if (errorMessage != null) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = errorMessage ?: "",
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            Spacer(Modifier.height(20.dp))

            when (state) {
                ShizukuState.NOT_INSTALLED -> {
                    Button(onClick = viewModel::openShizukuApp, colors = ButtonDefaults.buttonColors(containerColor = AccentPurple)) {
                        Text("Instalar Shizuku")
                    }
                }
                ShizukuState.NOT_RUNNING -> {
                    Button(onClick = viewModel::openShizukuApp, colors = ButtonDefaults.buttonColors(containerColor = AccentPurple)) {
                        Text("Abrir Shizuku")
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = viewModel::refresh) {
                        Text("Verificar novamente", color = TextSecondary)
                    }
                }
                ShizukuState.RUNNING_PERMISSION_DENIED -> {
                    Button(onClick = viewModel::requestPermission, colors = ButtonDefaults.buttonColors(containerColor = AccentPurple)) {
                        Text("Autorizar")
                    }
                }
                ShizukuState.RUNNING_PERMISSION_GRANTED -> {
                    Text(
                        "Tudo certo. O B13 já pode usar o Shizuku.",
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusCard(state: ShizukuState) {
    val (label, color) = when (state) {
        ShizukuState.NOT_INSTALLED -> "Não instalado" to TextSecondary
        ShizukuState.NOT_RUNNING -> "Instalado, serviço parado" to Color(0xFFE0A030)
        ShizukuState.RUNNING_PERMISSION_DENIED -> "Rodando, sem permissão" to Color(0xFFE0A030)
        ShizukuState.RUNNING_PERMISSION_GRANTED -> "Conectado e autorizado" to Color(0xFF4CAF50)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceGraphite)
            .padding(16.dp)
            .fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(12.dp))
        Column {
            Text(label, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
            Text("Shizuku", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
        }
    }
}

/**
 * Pequeno indicador reutilizável para a barra superior da biblioteca:
 * um ponto colorido que reflete o estado atual sem abrir a tela cheia.
 */
@Composable
fun ShizukuStatusDot(state: ShizukuState, modifier: Modifier = Modifier) {
    val color = when (state) {
        ShizukuState.NOT_INSTALLED -> TextSecondary
        ShizukuState.NOT_RUNNING, ShizukuState.RUNNING_PERMISSION_DENIED -> Color(0xFFE0A030)
        ShizukuState.RUNNING_PERMISSION_GRANTED -> Color(0xFF4CAF50)
    }
    Box(
        modifier = modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(color)
    )
}
