package com.suvam.scancraft.ui.screens.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.suvam.scancraft.data.local.prefs.AppSettingsState
import com.suvam.scancraft.data.local.prefs.SettingsDataStore
import com.suvam.scancraft.data.repository.DocumentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class ToolsViewModel @Inject constructor(
    val repository: DocumentRepository,
    settingsDataStore: SettingsDataStore
) : ViewModel() {
    val settings: StateFlow<AppSettingsState> = settingsDataStore.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettingsState())
}
