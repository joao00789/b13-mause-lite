package com.b13.mausepro.ui.library

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.b13.mausepro.games.GameInfo
import com.b13.mausepro.games.InstalledAppsRepository
import com.b13.mausepro.profiles.GameProfileRepository
import com.b13.mausepro.storage.AppDatabase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

data class AppLibraryUiState(
    val isLoading: Boolean = true,
    val searchQuery: String = "",
    val configuredApps: List<GameInfo> = emptyList(),
    val availableApps: List<GameInfo> = emptyList(),
)

class AppLibraryViewModel(application: Application) : AndroidViewModel(application) {

    private val installedAppsRepository = InstalledAppsRepository(application)
    private val gameProfileRepository = GameProfileRepository(
        AppDatabase.getInstance(application).gameProfileDao()
    )

    private val searchQuery = MutableStateFlow("")
    private val allApps = MutableStateFlow<List<GameInfo>>(emptyList())
    private val isLoading = MutableStateFlow(true)

    val uiState: StateFlow<AppLibraryUiState> =
        combine(allApps, searchQuery, isLoading) { apps, query, loading ->
            val filtered = if (query.isBlank()) {
                apps
            } else {
                apps.filter { it.appName.contains(query, ignoreCase = true) }
            }
            AppLibraryUiState(
                isLoading = loading,
                searchQuery = query,
                configuredApps = filtered.filter { it.isConfigured },
                availableApps = filtered.filter { !it.isConfigured },
            )
        }.let { flow ->
            val state = MutableStateFlow(AppLibraryUiState())
            viewModelScope.launch { flow.collect { state.value = it } }
            state.asStateFlow()
        }

    init {
        viewModelScope.launch {
            gameProfileRepository.observeConfiguredPackages()
                .map { it.map { entity -> entity.packageName }.toSet() }
                .collect { configuredPackages ->
                    isLoading.value = true
                    allApps.value = installedAppsRepository.listLaunchableApps(configuredPackages)
                    isLoading.value = false
                }
        }
    }

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
    }

    fun addGame(game: GameInfo) {
        viewModelScope.launch {
            gameProfileRepository.addGame(game.packageName, game.appName)
        }
    }

    fun removeGame(game: GameInfo) {
        viewModelScope.launch {
            gameProfileRepository.removeGame(game.packageName)
        }
    }
}
