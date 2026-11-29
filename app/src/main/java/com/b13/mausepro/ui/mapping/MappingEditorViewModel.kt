package com.b13.mausepro.ui.mapping

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.b13.mausepro.input.KeyCodeResolver
import com.b13.mausepro.mapping.ControlType
import com.b13.mausepro.mapping.MappingRepository
import com.b13.mausepro.storage.AppDatabase
import com.b13.mausepro.storage.MarkerEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class EditorMode { VIEW, EDIT }
enum class EditorTool { SELECT, CREATE }

/** Item local do editor: [localKey] negativo = ainda não salvo no Room. */
data class MarkerUiItem(val localKey: Long, val entity: MarkerEntity)

/**
 * Editor visual de mapeamento (seção 6) com o sistema de dois toques
 * (seção 7). Edições ficam em memória até SALVAR; RESTAURAR descarta e
 * recarrega do banco.
 */
class MappingEditorViewModel(
    application: Application,
    private val gamePackageName: String,
) : AndroidViewModel(application) {

    private val repository = MappingRepository(AppDatabase.getInstance(application).markerDao())

    private var localKeyCounter = -1L

    private val _markers = MutableStateFlow<List<MarkerUiItem>>(emptyList())
    val markers: StateFlow<List<MarkerUiItem>> = _markers.asStateFlow()

    private val _mode = MutableStateFlow(EditorMode.VIEW)
    val mode: StateFlow<EditorMode> = _mode.asStateFlow()

    private val _tool = MutableStateFlow(EditorTool.SELECT)
    val tool: StateFlow<EditorTool> = _tool.asStateFlow()

    private val _selectedKey = MutableStateFlow<Long?>(null)
    val selectedKey: StateFlow<Long?> = _selectedKey.asStateFlow()

    private val _hidden = MutableStateFlow(false)
    val hidden: StateFlow<Boolean> = _hidden.asStateFlow()

    private val _locked = MutableStateFlow(false)
    val locked: StateFlow<Boolean> = _locked.asStateFlow()

    private val _hasUnsavedChanges = MutableStateFlow(false)
    val hasUnsavedChanges: StateFlow<Boolean> = _hasUnsavedChanges.asStateFlow()

    init {
        loadFromDatabase()
    }

    private fun loadFromDatabase() {
        viewModelScope.launch {
            val saved = repository.restore(gamePackageName)
            _markers.value = saved.map { MarkerUiItem(it.id, it) }
            _selectedKey.value = null
            _hasUnsavedChanges.value = false
        }
    }

    fun toggleEditMode() {
        _mode.value = if (_mode.value == EditorMode.VIEW) EditorMode.EDIT else EditorMode.VIEW
        if (_mode.value == EditorMode.VIEW) _selectedKey.value = null
    }

    fun setTool(tool: EditorTool) {
        _tool.value = tool
    }

    fun toggleHidden() {
        _hidden.value = !_hidden.value
    }

    fun toggleLocked() {
        _locked.value = !_locked.value
    }

    /** SISTEMA DE DOIS TOQUES (seção 7): duplo-toque cria um marcador ali. */
    fun onDoubleTapAt(normalizedX: Float, normalizedY: Float) {
        if (_mode.value != EditorMode.EDIT || _tool.value != EditorTool.CREATE || _locked.value) return
        val newItem = MarkerUiItem(
            localKey = localKeyCounter--,
            entity = MarkerEntity(
                gamePackageName = gamePackageName,
                controlType = ControlType.SIMPLE_BUTTON.name,
                normalizedX = normalizedX,
                normalizedY = normalizedY,
            ),
        )
        _markers.value = _markers.value + newItem
        _selectedKey.value = newItem.localKey
        _tool.value = EditorTool.SELECT // evita criar vários sem querer (seção 7: "evitar criação duplicada acidental")
        _hasUnsavedChanges.value = true
    }

    fun onMarkerDragged(localKey: Long, deltaNormalizedX: Float, deltaNormalizedY: Float) {
        if (_mode.value != EditorMode.EDIT || _locked.value) return
        _markers.value = _markers.value.map { item ->
            if (item.localKey == localKey) {
                item.copy(
                    entity = item.entity.copy(
                        normalizedX = (item.entity.normalizedX + deltaNormalizedX).coerceIn(0f, 1f),
                        normalizedY = (item.entity.normalizedY + deltaNormalizedY).coerceIn(0f, 1f),
                    )
                )
            } else item
        }
        _hasUnsavedChanges.value = true
    }

    fun selectMarker(localKey: Long) {
        if (_mode.value != EditorMode.EDIT) return
        _selectedKey.value = localKey
    }

    fun deleteSelected() {
        val key = _selectedKey.value ?: return
        _markers.value = _markers.value.filterNot { it.localKey == key }
        _selectedKey.value = null
        _hasUnsavedChanges.value = true
    }

    fun updateSelected(
        label: String? = null,
        sizeDp: Float? = null,
        opacity: Float? = null,
        controlType: ControlType? = null,
        sensitivity: Float? = null,
    ) {
        val key = _selectedKey.value ?: return
        _markers.value = _markers.value.map { item ->
            if (item.localKey == key) {
                val newLabel = label ?: item.entity.label
                // Se o texto digitado bater com um KEYCODE_* real do Android
                // (ex: "A", "DPAD_UP"), guarda o keyCode real; senão, o toque
                // é tratado como um tap de tela normal (androidKeyCode nulo).
                val resolvedKeyCode = if (label != null) KeyCodeResolver.resolve(newLabel) else item.entity.androidKeyCode
                item.copy(
                    entity = item.entity.copy(
                        label = newLabel,
                        androidKeyCode = resolvedKeyCode,
                        sizeDp = sizeDp ?: item.entity.sizeDp,
                        opacity = opacity ?: item.entity.opacity,
                        controlType = (controlType ?: ControlType.valueOf(item.entity.controlType)).name,
                        sensitivity = sensitivity ?: item.entity.sensitivity,
                    )
                )
            } else item
        }
        _hasUnsavedChanges.value = true
    }

    fun save() {
        viewModelScope.launch {
            repository.saveAll(gamePackageName, _markers.value.map { it.entity })
            loadFromDatabase() // recarrega com os ids reais gerados pelo Room
        }
    }

    fun restoreFromDatabase() = loadFromDatabase()
}

class MappingEditorViewModelFactory(
    private val application: Application,
    private val gamePackageName: String,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        MappingEditorViewModel(application, gamePackageName) as T
}
