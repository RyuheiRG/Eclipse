package com.ryuhei.eclipse.ui.dimmer

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ryuhei.eclipse.data.DimmerPreferencesRepository
import com.ryuhei.eclipse.dimmer.DimmerForegroundService
import com.ryuhei.eclipse.dimmer.DimmerState
import com.ryuhei.eclipse.dimmer.DimmerStateHolder
import com.ryuhei.eclipse.dimmer.SystemBrightnessManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Estado único que consume la pantalla principal de Eclipse. */
data class DimmerUiState(
    val isActive: Boolean = false,
    val isPaused: Boolean = false,
    val opacity: Float = DimmerState.INITIAL_OPACITY,
    val warmth: Float = DimmerState.INITIAL_WARMTH,
    val hardwareBrightness: Int = SystemBrightnessManager.DEFAULT_BRIGHTNESS,
    val isAutoBrightnessEnabled: Boolean = false,
    val autoBrightnessOverridden: Boolean = false
)

/**
 * ViewModel principal de Eclipse.
 *
 * Combina el estado del filtro, el brillo físico y el modo automático en un
 * único StateFlow. La persistencia se hace con DataStore y la inyección es
 * manual mediante [Factory], sin librerías externas.
 */
class DimmerViewModel(
    private val preferencesRepository: DimmerPreferencesRepository,
    private val brightnessManager: SystemBrightnessManager
) : ViewModel() {

    private val autoBrightnessOverridden = MutableStateFlow(false)

    private var opacitySaveJob: Job? = null
    private var warmthSaveJob: Job? = null

    val uiState: StateFlow<DimmerUiState> = combine(
        DimmerStateHolder.state,
        brightnessManager.observeBrightness(),
        brightnessManager.observeAutoBrightness(),
        autoBrightnessOverridden
    ) { dimmerState, brightness, autoEnabled, autoOverridden ->
        DimmerUiState(
            isActive = dimmerState.isActive,
            isPaused = dimmerState.isPaused,
            opacity = dimmerState.opacity,
            warmth = dimmerState.warmth,
            hardwareBrightness = brightness,
            isAutoBrightnessEnabled = autoEnabled,
            autoBrightnessOverridden = autoOverridden
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DimmerStateHolder.state.value.let { dimmer ->
            DimmerUiState(
                isActive = dimmer.isActive,
                isPaused = dimmer.isPaused,
                opacity = dimmer.opacity,
                warmth = dimmer.warmth,
                hardwareBrightness = brightnessManager.getCurrentBrightness(),
                isAutoBrightnessEnabled = brightnessManager.isAutoBrightnessEnabled()
            )
        }
    )

    init {
        // Carga inicial de los últimos valores persistidos.
        viewModelScope.launch {
            val stored = runCatching { preferencesRepository.load() }.getOrNull()
                ?: return@launch
            DimmerStateHolder.setOpacity(stored.opacity)
            DimmerStateHolder.setWarmth(stored.warmth)
        }
    }

    fun toggleService(context: Context) {
        val appContext = context.applicationContext

        if (DimmerStateHolder.state.value.isActive) {
            appContext.stopService(Intent(appContext, DimmerForegroundService::class.java))
            return
        }

        // Persistimos el estado actual antes de arrancar el servicio para que
        // su carga desde DataStore no sobrescriba cambios recientes del slider.
        opacitySaveJob?.cancel()
        warmthSaveJob?.cancel()
        val current = DimmerStateHolder.state.value

        viewModelScope.launch {
            preferencesRepository.saveOpacity(current.opacity)
            preferencesRepository.saveWarmth(current.warmth)
            runCatching {
                ContextCompat.startForegroundService(
                    appContext,
                    Intent(appContext, DimmerForegroundService::class.java)
                )
            }
        }
    }

    fun togglePause() {
        DimmerStateHolder.togglePaused()
    }

    fun onSystemBrightnessChange(value: Int) {
        val autoWasEnabled = brightnessManager.isAutoBrightnessEnabled()
        if (brightnessManager.setBrightness(value) && autoWasEnabled) {
            autoBrightnessOverridden.value = true
        }
    }

    fun onOpacityChange(value: Float) {
        val safeValue = value.coerceIn(DimmerState.MIN_OPACITY, DimmerState.MAX_OPACITY)
        DimmerStateHolder.setOpacity(safeValue)

        opacitySaveJob?.cancel()
        opacitySaveJob = viewModelScope.launch {
            delay(SAVE_DEBOUNCE_MS)
            preferencesRepository.saveOpacity(safeValue)
        }
    }

    fun onWarmthChange(value: Float) {
        val safeValue = value.coerceIn(0f, 1f)
        DimmerStateHolder.setWarmth(safeValue)

        warmthSaveJob?.cancel()
        warmthSaveJob = viewModelScope.launch {
            delay(SAVE_DEBOUNCE_MS)
            preferencesRepository.saveWarmth(safeValue)
        }
    }

    fun applyPreset(opacity: Float, warmth: Float, context: Context) {
        val safeOpacity = opacity.coerceIn(DimmerState.MIN_OPACITY, DimmerState.MAX_OPACITY)
        val safeWarmth = warmth.coerceIn(0f, 1f)
        DimmerStateHolder.setOpacity(safeOpacity)
        DimmerStateHolder.setWarmth(safeWarmth)

        opacitySaveJob?.cancel()
        warmthSaveJob?.cancel()

        val appContext = context.applicationContext
        viewModelScope.launch {
            preferencesRepository.saveOpacity(safeOpacity)
            preferencesRepository.saveWarmth(safeWarmth)

            if (!DimmerStateHolder.state.value.isActive) {
                runCatching {
                    ContextCompat.startForegroundService(
                        appContext,
                        Intent(appContext, DimmerForegroundService::class.java)
                    )
                }
            }
        }
    }

    /** Inyección manual: sin Dagger ni Hilt. */
    class Factory(
        private val context: Context
    ) : ViewModelProvider.Factory {

        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(DimmerViewModel::class.java)) {
                "ViewModel no soportado: ${modelClass.name}"
            }
            val appContext = context.applicationContext
            return DimmerViewModel(
                preferencesRepository = DimmerPreferencesRepository(appContext),
                brightnessManager = SystemBrightnessManager(appContext)
            ) as T
        }
    }

    private companion object {
        const val SAVE_DEBOUNCE_MS = 200L
    }
}
