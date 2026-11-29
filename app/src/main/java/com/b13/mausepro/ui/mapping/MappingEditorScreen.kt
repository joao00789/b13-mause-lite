package com.b13.mausepro.ui.mapping

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.b13.mausepro.mapping.ControlType
import com.b13.mausepro.ui.theme.AccentPurple
import com.b13.mausepro.ui.theme.BorderSubtle
import com.b13.mausepro.ui.theme.SurfaceGraphite
import com.b13.mausepro.ui.theme.SurfaceGraphiteElevated
import com.b13.mausepro.ui.theme.TextSecondary
import kotlin.math.roundToInt

/**
 * Editor visual de mapeamento (seção 6). A barra superior tem só
 * EDITAR / SALVAR / OCULTAR / CONFIGURAÇÕES — o resto (ferramenta de
 * criação, trava, restaurar) fica atrás do botão de configurações.
 *
 * Limitação conhecida: o retângulo abaixo representa a proporção da tela
 * do jogo, mas não é uma captura real da tela dele. Mostrar a tela de
 * verdade exigiria MediaProjection, que pede uma autorização própria a
 * cada sessão — fica como evolução futura, documentada aqui em vez de
 * fingida como pronta.
 */
@Composable
fun MappingEditorScreen(
    gamePackageName: String,
    gameName: String,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val viewModel: MappingEditorViewModel = viewModel(
        factory = MappingEditorViewModelFactory(context.applicationContext as Application, gamePackageName)
    )

    val markers by viewModel.markers.collectAsState()
    val mode by viewModel.mode.collectAsState()
    val tool by viewModel.tool.collectAsState()
    val selectedKey by viewModel.selectedKey.collectAsState()
    val hidden by viewModel.hidden.collectAsState()
    val locked by viewModel.locked.collectAsState()
    val hasUnsavedChanges by viewModel.hasUnsavedChanges.collectAsState()

    var showSettings by remember { mutableStateOf(false) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {

            // Barra superior compacta (seção 6): EDITAR, SALVAR, OCULTAR, CONFIGURAÇÕES
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceGraphite)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground)
                    }
                    Text(gameName, color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleMedium)
                }

                Row {
                    TopBarAction(
                        icon = Icons.Filled.Edit,
                        label = "Editar",
                        active = mode == EditorMode.EDIT,
                        onClick = viewModel::toggleEditMode,
                    )
                    TopBarAction(
                        icon = Icons.Filled.Save,
                        label = "Salvar",
                        active = hasUnsavedChanges,
                        onClick = viewModel::save,
                    )
                    TopBarAction(
                        icon = if (hidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        label = "Ocultar",
                        active = hidden,
                        onClick = viewModel::toggleHidden,
                    )
                    TopBarAction(
                        icon = Icons.Filled.Settings,
                        label = "Config.",
                        active = showSettings,
                        onClick = { showSettings = !showSettings },
                    )
                }
            }

            if (showSettings) {
                AdvancedSettingsRow(
                    tool = tool,
                    locked = locked,
                    onToolChange = viewModel::setTool,
                    onToggleLocked = viewModel::toggleLocked,
                    onRestore = viewModel::restoreFromDatabase,
                )
            }

            // Canvas proporcional à tela do jogo.
            Box(
                modifier = Modifier
                    .padding(20.dp)
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .align(Alignment.CenterHorizontally)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF050507))
                    .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                    .onSizeChanged { canvasSize = it }
                    .pointerInput(mode, tool, locked) {
                        detectTapGestures(
                            onDoubleTap = { offset ->
                                if (canvasSize.width > 0 && canvasSize.height > 0) {
                                    viewModel.onDoubleTapAt(
                                        offset.x / canvasSize.width,
                                        offset.y / canvasSize.height,
                                    )
                                }
                            }
                        )
                    },
            ) {
                if (!hidden) {
                    markers.forEach { item ->
                        MarkerDot(
                            item = item,
                            isSelected = item.localKey == selectedKey,
                            canvasSize = canvasSize,
                            editMode = mode == EditorMode.EDIT,
                            locked = locked,
                            onSelect = { viewModel.selectMarker(item.localKey) },
                            onDrag = { dx, dy ->
                                if (canvasSize.width > 0 && canvasSize.height > 0) {
                                    viewModel.onMarkerDragged(item.localKey, dx / canvasSize.width, dy / canvasSize.height)
                                }
                            },
                        )
                    }
                }

                if (markers.isEmpty()) {
                    Text(
                        if (mode == EditorMode.EDIT) {
                            "Toque em Config. > Criar, depois dê um duplo toque na tela para adicionar um marcador."
                        } else {
                            "Nenhum marcador ainda. Toque em Editar para começar."
                        },
                        color = TextSecondary,
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            val selectedItem = markers.firstOrNull { it.localKey == selectedKey }
            if (selectedItem != null && mode == EditorMode.EDIT) {
                MarkerInspector(
                    item = selectedItem,
                    onLabelChange = { viewModel.updateSelected(label = it) },
                    onSizeChange = { viewModel.updateSelected(sizeDp = it) },
                    onOpacityChange = { viewModel.updateSelected(opacity = it) },
                    onTypeChange = { viewModel.updateSelected(controlType = it) },
                    onSensitivityChange = { viewModel.updateSelected(sensitivity = it) },
                    onDelete = viewModel::deleteSelected,
                )
            }
        }
    }
}

@Composable
private fun TopBarAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 4.dp)) {
        IconButton(onClick = onClick) {
            Icon(icon, contentDescription = label, tint = if (active) AccentPurple else TextSecondary)
        }
    }
}

@Composable
private fun AdvancedSettingsRow(
    tool: EditorTool,
    locked: Boolean,
    onToolChange: (EditorTool) -> Unit,
    onToggleLocked: () -> Unit,
    onRestore: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceGraphiteElevated)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterChip(
            selected = tool == EditorTool.CREATE,
            onClick = { onToolChange(if (tool == EditorTool.CREATE) EditorTool.SELECT else EditorTool.CREATE) },
            label = { Text("Criar (duplo toque)") },
        )
        FilterChip(
            selected = locked,
            onClick = onToggleLocked,
            label = { Text(if (locked) "Edição bloqueada" else "Bloquear edição") },
        )
        TextButton(onClick = onRestore) {
            Text("Restaurar mapa", color = TextSecondary)
        }
    }
}

@Composable
private fun MarkerDot(
    item: MarkerUiItem,
    isSelected: Boolean,
    canvasSize: IntSize,
    editMode: Boolean,
    locked: Boolean,
    onSelect: () -> Unit,
    onDrag: (Float, Float) -> Unit,
) {
    val sizeDp = item.entity.sizeDp.dp
    val xPx = (item.entity.normalizedX * canvasSize.width)
    val yPx = (item.entity.normalizedY * canvasSize.height)

    Box(
        modifier = Modifier
            .offset { Offset(xPx, yPx).let { androidx.compose.ui.unit.IntOffset(it.x.roundToInt(), it.y.roundToInt()) } }
            .size(sizeDp)
            .clip(CircleShape)
            .background(AccentPurple.copy(alpha = item.entity.opacity))
            .border(if (isSelected) 2.dp else 0.dp, Color.White, CircleShape)
            .pointerInput(editMode, locked) {
                if (editMode && !locked) {
                    detectDragGestures(
                        onDragStart = { onSelect() },
                        onDrag = { change, drag ->
                            change.consume()
                            onDrag(drag.x, drag.y)
                        },
                    )
                }
            }
            .pointerInput(editMode) {
                detectTapGestures(onTap = { if (editMode) onSelect() })
            },
        contentAlignment = Alignment.Center,
    ) {
        if (item.entity.label.isNotBlank()) {
            Text(item.entity.label, color = Color.White, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun MarkerInspector(
    item: MarkerUiItem,
    onLabelChange: (String) -> Unit,
    onSizeChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onTypeChange: (ControlType) -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onDelete: () -> Unit,
) {
    var typeMenuExpanded by remember { mutableStateOf(false) }
    val currentType = remember(item.entity.controlType) {
        runCatching { ControlType.valueOf(item.entity.controlType) }.getOrDefault(ControlType.SIMPLE_BUTTON)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceGraphite)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("Marcador selecionado", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Excluir marcador", tint = Color(0xFFE05050))
            }
        }

        Spacer(Modifier.height(8.dp))

        // Tipo de controle (seção 9): decide se o toque vira um botão
        // rápido/contínuo ou um arraste contínuo (direcional, câmera, drag).
        Box {
            OutlinedButton(onClick = { typeMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Tipo: ${currentType.displayName}")
            }
            DropdownMenu(expanded = typeMenuExpanded, onDismissRequest = { typeMenuExpanded = false }) {
                ControlType.values().forEach { type ->
                    DropdownMenuItem(
                        text = { Text(type.displayName) },
                        onClick = { onTypeChange(type); typeMenuExpanded = false },
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = item.entity.label,
            onValueChange = onLabelChange,
            label = { Text("Associação (ex: A, X, DPAD_UP)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(8.dp))
        Text("Tamanho", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
        Slider(value = item.entity.sizeDp, onValueChange = onSizeChange, valueRange = 32f..96f)

        Text("Opacidade", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
        Slider(value = item.entity.opacity, onValueChange = onOpacityChange, valueRange = 0.3f..1f)

        if (currentType == ControlType.CAMERA) {
            Text("Sensibilidade da câmera", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
            Slider(value = item.entity.sensitivity, onValueChange = onSensitivityChange, valueRange = 0.2f..3f)
        }
    }
}
