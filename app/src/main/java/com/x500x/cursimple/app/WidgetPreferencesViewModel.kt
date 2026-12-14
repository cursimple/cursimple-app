package com.x500x.cursimple.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.widget.WidgetPreferencesRepository
import com.x500x.cursimple.core.data.widget.WidgetThemePreferences
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class WidgetPreferencesViewModel(
    private val repository: WidgetPreferencesRepository,
    private val refreshWidgetPresentation: suspend () -> Unit,
) : ViewModel() {
    val state: StateFlow<WidgetThemePreferences> = repository.themePreferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, WidgetThemePreferences())

    fun setWidgetThemeAccent(accent: ThemeAccent) {
        viewModelScope.launch {
            repository.setWidgetThemeAccent(accent)
            refreshWidgetPresentation()
        }
    }

    fun setWidgetThemeCustomColor(argb: Int) {
        viewModelScope.launch {
            repository.setWidgetThemeCustomColor(argb)
            refreshWidgetPresentation()
        }
    }

    fun followAppThemeAccent() {
        viewModelScope.launch {
            repository.followAppThemeAccent()
            refreshWidgetPresentation()
        }
    }

    fun setWidgetBackgroundImageUri(uri: String) {
        viewModelScope.launch {
            repository.setWidgetBackgroundImageUri(uri)
            refreshWidgetPresentation()
        }
    }

    fun setWidgetBackgroundImageTransparencyPercent(percent: Int) {
        viewModelScope.launch {
            repository.setWidgetBackgroundImageTransparencyPercent(percent)
            refreshWidgetPresentation()
        }
    }

    fun clearWidgetBackgroundImage() {
        viewModelScope.launch {
            repository.clearWidgetBackgroundImage()
            refreshWidgetPresentation()
        }
    }

    fun setWidgetOpenAppOnDoubleClickEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setWidgetOpenAppOnDoubleClickEnabled(enabled)
            refreshWidgetPresentation()
        }
    }

    fun setOpenTodayWidgetInDayView(enabled: Boolean) {
        viewModelScope.launch { repository.setOpenTodayWidgetInDayView(enabled) }
    }

    fun setWidgetShowEvents(enabled: Boolean) {
        viewModelScope.launch {
            repository.setWidgetShowEvents(enabled)
            refreshWidgetPresentation()
        }
    }

    fun setWidgetBackgroundOpacityPercent(percent: Int) {
        viewModelScope.launch {
            repository.setWidgetBackgroundOpacityPercent(percent)
            refreshWidgetPresentation()
        }
    }

    fun setWidgetFrostedGlassEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setWidgetFrostedGlassEnabled(enabled)
            refreshWidgetPresentation()
        }
    }

    fun setWidgetThemeMode(mode: com.x500x.cursimple.core.data.widget.WidgetThemeMode) {
        viewModelScope.launch {
            repository.setWidgetThemeMode(mode)
            refreshWidgetPresentation()
        }
    }

    fun resetWidgetThemePreferences() {
        viewModelScope.launch {
            repository.resetWidgetThemePreferences()
            refreshWidgetPresentation()
        }
    }
}

class WidgetPreferencesViewModelFactory(
    private val repository: WidgetPreferencesRepository,
    private val refreshWidgetPresentation: suspend () -> Unit,
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(WidgetPreferencesViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return WidgetPreferencesViewModel(repository, refreshWidgetPresentation) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
