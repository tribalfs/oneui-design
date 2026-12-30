package dev.oneuiproject.oneuiexample.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.oneuiproject.oneuiexample.data.SettingsRepo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    settingsRepo: SettingsRepo
) : ViewModel() {

    val isCtrlKeyPressed = MutableStateFlow(false)

    val isDrawerMode = settingsRepo.isDrawerModeFlow()
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)
}

