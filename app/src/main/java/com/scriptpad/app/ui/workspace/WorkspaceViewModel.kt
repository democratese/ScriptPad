package com.scriptpad.app.ui.workspace

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.scriptpad.app.data.ScreenplayRepository
import com.scriptpad.app.data.local.ScreenplayEntity
import com.scriptpad.app.data.local.ScriptElementEntity
import com.scriptpad.app.data.model.ElementType
import com.scriptpad.app.domain.ScriptAnalyzer
import com.scriptpad.app.domain.ScriptBreakdown
import com.scriptpad.app.ui.theme.IndexCardColors
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class WorkspaceTab(val label: String) {
    SCRIPT("Script"),
    CARDS("Index Cards"),
    BREAKDOWN("Breakdown")
}

data class WorkspaceUiState(
    val isLoading: Boolean = true,
    val screenplay: ScreenplayEntity? = null,
    val elements: List<ScriptElementEntity> = emptyList(),
    val breakdown: ScriptBreakdown = ScriptBreakdown(emptyList(), emptyList(), emptyList(), 0, 0),
    val focusedIndex: Int = 0,
    val focusRequestCounter: Int = 0,
    val scrollToIndex: Int? = null,
    val activeTab: WorkspaceTab = WorkspaceTab.SCRIPT,
    val autocompleteSuggestions: List<String> = emptyList(),
    val estimatedPages: Int = 1,
    val hasUnsavedChanges: Boolean = false,
    val statusMessage: String? = null
)

@OptIn(FlowPreview::class)
class WorkspaceViewModel(
    private val screenplayId: Long,
    private val repository: ScreenplayRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(WorkspaceUiState())
    val uiState: StateFlow<WorkspaceUiState> = _uiState.asStateFlow()

    private var saveJob: Job? = null
    private var localTempIdCounter = -1L
    private var isInitializedFromDb = false

    init {
        viewModelScope.launch {
            repository.observeScreenplay(screenplayId).collectLatest { screenplay ->
                _uiState.update { it.copy(screenplay = screenplay) }
            }
        }
        viewModelScope.launch {
            val loaded = repository.getElements(screenplayId)
            val initialElements = loaded.ifEmpty {
                listOf(
                    ScriptElementEntity(
                        id = nextTempId(),
                        screenplayId = screenplayId,
                        position = 0,
                        type = ElementType.SCENE_HEADING,
                        text = "INT. ",
                        sceneColorHex = IndexCardColors.first()
                    )
                )
            }
            isInitializedFromDb = true
            updateElementsState(initialElements, focusedIndex = 0, scheduleSave = false)
        }
    }

    private fun nextTempId(): Long = localTempIdCounter--

    fun selectTab(tab: WorkspaceTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun showStatusMessage(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    fun consumeScrollRequest() {
        _uiState.update { it.copy(scrollToIndex = null) }
    }

    fun focusBlock(index: Int) {
        val current = _uiState.value.elements
        if (index !in current.indices) return
        val el = current[index]
        val suggestions = ScriptAnalyzer.autocompleteSuggestions(el.type, el.text, current)
        _uiState.update {
            it.copy(
                focusedIndex = index,
                autocompleteSuggestions = suggestions
            )
        }
    }

    fun jumpToElementIndex(index: Int) {
        val current = _uiState.value.elements
        if (index !in current.indices) return
        val el = current[index]
        val suggestions = ScriptAnalyzer.autocompleteSuggestions(el.type, el.text, current)
        _uiState.update {
            it.copy(
                activeTab = WorkspaceTab.SCRIPT,
                focusedIndex = index,
                focusRequestCounter = it.focusRequestCounter + 1,
                scrollToIndex = index,
                autocompleteSuggestions = suggestions
            )
        }
    }

    fun onBlockTextChanged(index: Int, newText: String) {
        val current = _uiState.value.elements
        if (index !in current.indices) return
        val target = current[index]

        // Detect Enter key (newline) to split or create next screenplay block automatically
        if (newText.contains('\n')) {
            val parts = newText.split('\n', limit = 2)
            val before = formatForType(parts[0], target.type)
            val after = parts.getOrElse(1) { "" }
            val nextType = target.type.nextOnEnter()

            val updatedList = current.toMutableList()
            updatedList[index] = target.copy(text = before)
            val newBlock = ScriptElementEntity(
                id = nextTempId(),
                screenplayId = screenplayId,
                position = index + 1,
                type = nextType,
                text = formatForType(after, nextType),
                sceneColorHex = if (nextType == ElementType.SCENE_HEADING) {
                    IndexCardColors[updatedList.count { it.type == ElementType.SCENE_HEADING } % IndexCardColors.size]
                } else null
            )
            updatedList.add(index + 1, newBlock)
            updateElementsState(
                elements = reindex(updatedList),
                focusedIndex = index + 1,
                requestFocus = true,
                scrollTo = index + 1,
                scheduleSave = true
            )
            return
        }

        val formatted = formatForType(newText, target.type)
        val updatedList = current.toMutableList()
        updatedList[index] = target.copy(text = formatted)
        updateElementsState(
            elements = updatedList,
            focusedIndex = index,
            scheduleSave = true
        )
    }

    fun changeBlockType(index: Int, newType: ElementType) {
        val current = _uiState.value.elements
        if (index !in current.indices) return
        val target = current[index]
        if (target.type == newType) return

        val updatedList = current.toMutableList()
        val formattedText = formatForType(target.text, newType)
        val color = if (newType == ElementType.SCENE_HEADING && target.sceneColorHex == null) {
            IndexCardColors[current.count { it.type == ElementType.SCENE_HEADING } % IndexCardColors.size]
        } else {
            target.sceneColorHex
        }
        updatedList[index] = target.copy(
            type = newType,
            text = formattedText,
            sceneColorHex = color
        )
        updateElementsState(
            elements = updatedList,
            focusedIndex = index,
            scheduleSave = true
        )
    }

    fun cycleFocusedBlockType() {
        val state = _uiState.value
        val idx = state.focusedIndex
        if (idx !in state.elements.indices) return
        changeBlockType(idx, state.elements[idx].type.nextOnTab())
    }

    fun insertNextBlockAfterFocused() {
        val state = _uiState.value
        val current = state.elements
        val idx = state.focusedIndex.coerceIn(0, (current.size - 1).coerceAtLeast(0))
        val nextType = current.getOrNull(idx)?.type?.nextOnEnter() ?: ElementType.SCENE_HEADING
        val updatedList = current.toMutableList()
        val insertPos = if (current.isEmpty()) 0 else idx + 1
        updatedList.add(
            insertPos,
            ScriptElementEntity(
                id = nextTempId(),
                screenplayId = screenplayId,
                position = insertPos,
                type = nextType,
                text = "",
                sceneColorHex = if (nextType == ElementType.SCENE_HEADING) {
                    IndexCardColors[current.count { it.type == ElementType.SCENE_HEADING } % IndexCardColors.size]
                } else null
            )
        )
        updateElementsState(
            elements = reindex(updatedList),
            focusedIndex = insertPos,
            requestFocus = true,
            scrollTo = insertPos,
            scheduleSave = true
        )
    }

    fun deleteBlock(index: Int) {
        val current = _uiState.value.elements
        if (index !in current.indices) return
        if (current.size == 1) {
            // Keep at least one block, just clear its text
            val updated = listOf(current[0].copy(text = ""))
            updateElementsState(updated, focusedIndex = 0, scheduleSave = true)
            return
        }
        val updatedList = current.toMutableList()
        updatedList.removeAt(index)
        val newFocus = (index - 1).coerceAtLeast(0)
        updateElementsState(
            elements = reindex(updatedList),
            focusedIndex = newFocus,
            requestFocus = true,
            scheduleSave = true
        )
    }

    fun applyAutocompleteSuggestion(suggestion: String) {
        val state = _uiState.value
        val idx = state.focusedIndex
        if (idx !in state.elements.indices) return
        val current = state.elements.toMutableList()
        val target = current[idx]
        current[idx] = target.copy(text = formatForType(suggestion, target.type))
        updateElementsState(
            elements = current,
            focusedIndex = idx,
            scheduleSave = true
        )
    }

    fun reorderScene(fromSceneIndex: Int, toSceneIndex: Int) {
        val current = _uiState.value.elements
        val reordered = ScriptAnalyzer.reorderScene(current, fromSceneIndex, toSceneIndex)
        if (reordered != current) {
            updateElementsState(
                elements = reordered,
                focusedIndex = 0,
                scheduleSave = true
            )
        }
    }

    fun updateSceneCardMeta(elementIndex: Int, heading: String, summary: String, colorHex: Long?) {
        val current = _uiState.value.elements
        if (elementIndex !in current.indices) return
        val target = current[elementIndex]
        val updatedList = current.toMutableList()
        updatedList[elementIndex] = target.copy(
            text = heading.uppercase(),
            sceneSummary = summary,
            sceneColorHex = colorHex
        )
        updateElementsState(
            elements = updatedList,
            focusedIndex = _uiState.value.focusedIndex,
            scheduleSave = true
        )
    }

    fun addSceneCard(heading: String, summary: String, colorHex: Long) {
        val current = _uiState.value.elements.toMutableList()
        val headingPos = current.size
        current.add(
            ScriptElementEntity(
                id = nextTempId(),
                screenplayId = screenplayId,
                position = headingPos,
                type = ElementType.SCENE_HEADING,
                text = heading.uppercase().ifBlank { "INT. NEW SCENE - DAY" },
                sceneColorHex = colorHex,
                sceneSummary = summary
            )
        )
        current.add(
            ScriptElementEntity(
                id = nextTempId(),
                screenplayId = screenplayId,
                position = headingPos + 1,
                type = ElementType.ACTION,
                text = ""
            )
        )
        updateElementsState(
            elements = reindex(current),
            focusedIndex = headingPos,
            scheduleSave = true
        )
    }

    fun updateTitlePage(
        title: String,
        credit: String,
        author: String,
        draftDate: String,
        contactInfo: String,
        synopsis: String
    ) {
        val current = _uiState.value.screenplay ?: return
        val updated = current.copy(
            title = title.ifBlank { "Untitled Screenplay" },
            credit = credit.ifBlank { "Written by" },
            author = author,
            draftDate = draftDate,
            contactInfo = contactInfo,
            synopsis = synopsis
        )
        viewModelScope.launch {
            repository.updateScreenplayMetadata(updated)
            _uiState.update { it.copy(statusMessage = "Title page saved") }
        }
    }

    fun flushPendingSave() {
        if (!isInitializedFromDb) return
        saveJob?.cancel()
        val snapshot = _uiState.value.elements
        viewModelScope.launch {
            repository.saveElements(screenplayId, snapshot)
            _uiState.update { it.copy(hasUnsavedChanges = false) }
        }
    }

    suspend fun exportBackupJson(): String? {
        flushPendingSaveSync()
        return repository.exportBackupJson(screenplayId)
    }

    private suspend fun flushPendingSaveSync() {
        saveJob?.cancel()
        if (isInitializedFromDb) {
            repository.saveElements(screenplayId, _uiState.value.elements)
            _uiState.update { it.copy(hasUnsavedChanges = false) }
        }
    }

    private fun updateElementsState(
        elements: List<ScriptElementEntity>,
        focusedIndex: Int,
        requestFocus: Boolean = false,
        scrollTo: Int? = null,
        scheduleSave: Boolean
    ) {
        val safeFocus = focusedIndex.coerceIn(0, (elements.size - 1).coerceAtLeast(0))
        val breakdown = ScriptAnalyzer.analyze(elements)
        val totalEighths = breakdown.scenes.sumOf { it.estimatedEighths }
        val estimatedPages = if (totalEighths == 0) {
            (elements.size / 12).coerceAtLeast(1)
        } else {
            ((totalEighths + 7) / 8).coerceAtLeast(1)
        }
        val activeEl = elements.getOrNull(safeFocus)
        val suggestions = if (activeEl != null) {
            ScriptAnalyzer.autocompleteSuggestions(activeEl.type, activeEl.text, elements)
        } else {
            emptyList()
        }

        _uiState.update {
            it.copy(
                isLoading = false,
                elements = elements,
                breakdown = breakdown,
                focusedIndex = safeFocus,
                focusRequestCounter = if (requestFocus) it.focusRequestCounter + 1 else it.focusRequestCounter,
                scrollToIndex = scrollTo ?: it.scrollToIndex,
                autocompleteSuggestions = suggestions,
                estimatedPages = estimatedPages,
                hasUnsavedChanges = if (scheduleSave) true else it.hasUnsavedChanges
            )
        }

        if (scheduleSave) {
            saveJob?.cancel()
            saveJob = viewModelScope.launch {
                delay(400)
                repository.saveElements(screenplayId, elements)
                _uiState.update { it.copy(hasUnsavedChanges = false) }
            }
        }
    }

    private fun formatForType(text: String, type: ElementType): String {
        return if (type.isAllCaps) text.uppercase() else text
    }

    private fun reindex(list: List<ScriptElementEntity>): List<ScriptElementEntity> =
        list.mapIndexed { idx, el -> el.copy(position = idx) }

    override fun onCleared() {
        super.onCleared()
        // Save job is launched on viewModelScope; flush synchronously before leaving screen via DisposableEffect
    }

    class Factory(
        private val screenplayId: Long,
        private val repository: ScreenplayRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return WorkspaceViewModel(screenplayId, repository) as T
        }
    }
}
