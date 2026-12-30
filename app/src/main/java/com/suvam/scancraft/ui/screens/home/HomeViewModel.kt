package com.suvam.scancraft.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.suvam.scancraft.data.local.db.ContainerWithMeta
import com.suvam.scancraft.data.local.db.DocumentFolderEntity
import com.suvam.scancraft.data.local.prefs.AppSettingsState
import com.suvam.scancraft.data.local.prefs.SettingsDataStore
import com.suvam.scancraft.data.repository.DocumentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class DocSortMode(val label: String) {
    MODIFIED("Last Modified"),
    CREATED("Creation Date"),
    NAME("Name (A-Z)")
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    val repository: DocumentRepository,
    settingsDataStore: SettingsDataStore
) : ViewModel() {

    val containers: StateFlow<List<ContainerWithMeta>> = repository.observeContainers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val folders: StateFlow<List<DocumentFolderEntity>> = repository.observeFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<AppSettingsState> = settingsDataStore.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettingsState())

    fun createContainer(name: String, folderId: String? = null, onCreated: (String) -> Unit = {}) {
        viewModelScope.launch {
            val c = repository.createContainer(name, folderId)
            onCreated(c.id)
        }
    }

    fun renameContainer(id: String, name: String) {
        viewModelScope.launch { repository.renameContainer(id, name) }
    }

    fun deleteContainers(ids: Collection<String>) {
        viewModelScope.launch { ids.forEach { repository.deleteContainer(it) } }
    }

    fun moveContainerToFolder(id: String, folderId: String?) {
        viewModelScope.launch { repository.moveContainerToFolder(id, folderId) }
    }

    fun createFolder(name: String) {
        viewModelScope.launch { repository.createFolder(name) }
    }

    fun renameFolder(id: String, name: String) {
        viewModelScope.launch { repository.renameFolder(id, name) }
    }

    fun deleteFolder(id: String) {
        viewModelScope.launch { repository.deleteFolder(id) }
    }
}
