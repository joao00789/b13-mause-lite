package com.b13.mausepro.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.b13.mausepro.R
import com.b13.mausepro.games.GameInfo
import com.b13.mausepro.ui.theme.AccentPurple
import com.b13.mausepro.ui.theme.SurfaceGraphite
import com.b13.mausepro.ui.theme.SurfaceGraphiteElevated
import com.b13.mausepro.ui.theme.TextSecondary

/**
 * Tela ADICIONAR JOGO (seção 5 do prompt mestre): lista os apps ainda não
 * configurados, com ícone original, nome e pesquisa; tocar em um item o
 * adiciona à biblioteca.
 */
@Composable
fun AddGameScreen(
    apps: List<GameInfo>,
    onAppSelected: (GameInfo) -> Unit,
    onClose: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query) {
        if (query.isBlank()) apps else apps.filter { it.appName.contains(query, ignoreCase = true) }
    }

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
                    stringResource(R.string.add_game_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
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

            Spacer(Modifier.height(16.dp))

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 110.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(filtered, key = { it.packageName }) { app ->
                    SelectableGameCard(app, onClick = { onAppSelected(app) })
                }
            }
        }
    }
}

@Composable
private fun SelectableGameCard(game: GameInfo, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceGraphite)
            .clickable(onClick = onClick)
            .padding(10.dp)
            .fillMaxWidth(),
    ) {
        GameCard(game = game, onRemove = null)
    }
}
