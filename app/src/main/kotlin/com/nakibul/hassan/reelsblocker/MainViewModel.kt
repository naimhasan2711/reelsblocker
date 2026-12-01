package com.nakibul.hassan.reelsblocker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nakibul.hassan.reelsblocker.core.domain.repository.PreferencesRepository
import com.nakibul.hassan.reelsblocker.core.model.AppPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Null until preferences are read, so the splash screen stays up instead of flashing a screen. */
@HiltViewModel
class MainViewModel
@Inject
constructor(preferences: PreferencesRepository) : ViewModel() {
    val preferences: StateFlow<AppPreferences?> =
        preferences.preferences
            .map<AppPreferences, AppPreferences?> { it }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)
}
