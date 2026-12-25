package com.scriptpad.app.ui.projects

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.scriptpad.app.data.ScreenplayRepository
import com.scriptpad.app.data.local.ScreenplaySummaryRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ProjectsViewModel(
    private val repository: ScreenplayRepository
) : ViewModel() {

    val screenplays: StateFlow<List<ScreenplaySummaryRow>> =
        repository.observeScreenplaySummaries()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        viewModelScope.launch {
            repository.seedSampleIfEmpty()
        }
    }

    fun clearMessage() {
        _message.value = null
    }

    fun createProject(
        title: String,
        author: String,
        draftDate: String,
        synopsis: String,
        onCreated: (Long) -> Unit
    ) {
        viewModelScope.launch {
            val id = repository.createScreenplay(
                title = title,
                author = author,
                draftDate = draftDate,
                synopsis = synopsis
            )
            onCreated(id)
        }
    }

    fun duplicateProject(id: Long) {
        viewModelScope.launch {
            repository.duplicateScreenplay(id)
            _message.value = "Screenplay duplicated"
        }
    }

    fun deleteProject(id: Long) {
        viewModelScope.launch {
            repository.deleteScreenplay(id)
            _message.value = "Screenplay deleted"
        }
    }

    fun importBackupJson(rawJson: String, onImported: (Long) -> Unit) {
        viewModelScope.launch {
            runCatching { repository.importBackupJson(rawJson) }
                .onSuccess { newId ->
                    _message.value = "Backup imported"
                    onImported(newId)
                }
                .onFailure { err ->
                    _message.value = "Import failed: ${err.localizedMessage ?: "Invalid backup file"}"
                }
        }
    }

    suspend fun getBackupJson(id: Long): String? = repository.exportBackupJson(id)

    class Factory(private val repository: ScreenplayRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ProjectsViewModel(repository) as T
        }
    }
}
