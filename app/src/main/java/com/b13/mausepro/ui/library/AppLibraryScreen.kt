package com.b13.mausepro.ui.library

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawable.toBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.b13.mausepro.R
import com.b13.mausepro.games.GameInfo
import com.b13.mausepro.profiles.BackupRepository
import com.b13.mausepro.storage.AppDatabase
import com.b13.mausepro.ui.backup.BackupScreen
import com.b13.mausepro.ui.mapping.MappingEditorScreen
import com.b13.mausepro.ui.session.SessionLauncherScreen
import com.b13.mausepro.ui.shizuku.ShizukuStatusDot
import com.b13.mausepro.ui.shizuku.ShizukuStatusScreen
import com.b13.mausepro.ui.shizuku.ShizukuStatusViewModel
import com.b13.mausepro.ui.theme.AccentPurple
import com.b13.mausepro.ui.theme.SurfaceGraphite
import com.b13.mausepro.ui.theme.SurfaceGraphiteElevated
import com.b13.mausepro.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@Composable
fun AppLibraryScreen(
    initialRoute: LibraryRoute = LibraryRoute.Home,
    viewModel: AppLibraryViewModel = viewModel(),
    shizukuStatusViewModel: ShizukuStatusViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    val shizukuState by shizukuStatusViewModel.state.collectAsState()
    var route by remember { mutableStateOf(initialRoute) }

    when (val current = route) {
        is LibraryRoute.AddGame -> {
            AddGameScreen(
                apps = state.availableApps,
                onAppSelected = { game ->
                    viewModel.addGame(game)
                    route = LibraryRoute.Home
                },
                onClose = { route = LibraryRoute.Home },
            )
            return
        }
        is LibraryRoute.ShizukuStatus -> {
            ShizukuStatusScreen(onClose = { route = LibraryRoute.Home })
            return
        }
        is LibraryRoute.Backup -> {
            BackupScreen(onClose = { route = LibraryRoute.Home })
            return
        }
        is LibraryRoute.Editor -> {
            MappingEditorScreen(
                gamePackageName = current.packageName,
                gameName = current.gameName,
                onClose = { route = LibraryRoute.Home },
            )
            return
        }
        is LibraryRoute.SessionLauncher -> {
            SessionLauncherScreen(
                gamePackageName = current.packageName,
                gameName = current.gameName,
                onClose = { route = LibraryRoute.Home },
            )
            return
        }
        LibraryRoute.Home -> Unit
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { route = LibraryRoute.AddGame },
                containerColor = AccentPurple,
            ) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_game_title))
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .fillMaxSize()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.library_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Indicador discreto do status do Shizuku (seção 12): toca
                    // para abrir a tela pequena de status, sem poluir a biblioteca.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { route = LibraryRoute.ShizukuStatus },
                    ) {
                        ShizukuStatusDot(shizukuState)
                        Spacer(Modifier.width(6.dp))
                        Text("Shizuku", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                    }

                    Spacer(Modifier.width(16.dp))

                    Text(
                        "Backup",
                        color = TextSecondary,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.clickable { route = LibraryRoute.Backup },
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            SearchField(
                value = state.searchQuery,
                onValueChange = viewModel::onSearchQueryChanged,
            )

            Spacer(Modifier.height(16.dp))

            if (!state.isLoading && state.configuredApps.isEmpty() && state.availableApps.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.empty_library),
                        color = TextSecondary,
                    )
                }
                return@Scaffold
            }

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 110.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (state.configuredApps.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        SectionLabel(stringResource(R.string.configured_section))
                    }
                    items(state.configuredApps, key = { it.packageName }) { app ->
                        GameCard(
                            app,
                            onRemove = viewModel::removeGame,
                            onOpenEditor = { route = LibraryRoute.Editor(app.packageName, app.appName) },
                            onStartSession = { route = LibraryRoute.SessionLauncher(app.packageName, app.appName) },
                        )
                    }
                }

                if (state.availableApps.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        SectionLabel(stringResource(R.string.not_configured_section))
                    }
                    items(state.availableApps, key = { it.packageName }) { app ->
                        GameCard(app, onRemove = null, onOpenEditor = null, onStartSession = null)
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary,
        modifier = Modifier.padding(vertical = 6.dp),
    )
}

@Composable
private fun SearchField(value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(stringResource(R.string.search_hint), color = TextSecondary) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = TextSecondary) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = SurfaceGraphite,
            unfocusedContainerColor = SurfaceGraphite,
            focusedBorderColor = AccentPurple,
            unfocusedBorderColor = SurfaceGraphiteElevated,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
fun GameCard(
    game: GameInfo,
    onRemove: ((GameInfo) -> Unit)?,
    onOpenEditor: (() -> Unit)? = null,
    onStartSession: (() -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val json = BackupRepository(AppDatabase.getInstance(context)).exportGame(game.packageName)
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    java.io.OutputStreamWriter(stream).use { it.write(json) }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (game.isConfigured) SurfaceGraphiteElevated else SurfaceGraphite)
            .padding(10.dp)
            .fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            bitmap = remember(game.icon) { game.icon.toBitmap().asImageBitmap() },
            contentDescription = game.appName,
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(12.dp)),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = game.appName,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
        )

        if (game.isConfigured) {
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = { expanded = !expanded }) {
                Text("Opções", color = AccentPurple, style = MaterialTheme.typography.labelSmall)
            }
            if (expanded) {
                if (onStartSession != null) {
                    TextButton(onClick = onStartSession) {
                        Text("Iniciar jogo", color = AccentPurple, style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (onOpenEditor != null) {
                    TextButton(onClick = onOpenEditor) {
                        Text("Editar mapeamento", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelSmall)
                    }
                }
                TextButton(onClick = { exportLauncher.launch("${game.packageName}.b13profile.json") }) {
                    Text("Exportar perfil", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelSmall)
                }
                TextButton(onClick = { onRemove?.invoke(game) }) {
                    Text("Remover da biblioteca", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
