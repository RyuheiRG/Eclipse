package com.ryuhei.eclipse.dimmer

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Estado inmutable del filtro Eclipse.
 *
 * La opacidad NUNCA puede superar [MAX_OPACITY]: por encima del 80 % Android 12+
 * puede bloquear los toques por seguridad y dejar el teléfono inutilizable.
 */
data class DimmerState(
    val isActive: Boolean = false,
    val isPaused: Boolean = false,
    val opacity: Float = INITIAL_OPACITY,
    val warmth: Float = INITIAL_WARMTH
) {
    companion object {
        const val MIN_OPACITY = 0.0f
        const val MAX_OPACITY = 0.80f
        const val INITIAL_OPACITY = 0.40f
        const val INITIAL_WARMTH = 0.15f
    }
}

/**
 * Único punto de verdad del filtro, compartido entre UI y servicio.
 * MutableStateFlow.update es atómico, así que es seguro actualizarlo
 * desde el hilo principal del servicio.
 */
object DimmerStateHolder {

    private val _state = MutableStateFlow(DimmerState())
    val state: StateFlow<DimmerState> = _state.asStateFlow()

    /** Ajusta la opacidad dentro del rango seguro 0.0f..0.80f. */
    fun setOpacity(value: Float) {
        _state.update { current ->
            current.copy(
                opacity = value.coerceIn(DimmerState.MIN_OPACITY, DimmerState.MAX_OPACITY)
            )
        }
    }

    /** Ajusta el tinte cálido dentro de 0.0f (neutro)..1.0f (ámbar máximo). */
    fun setWarmth(value: Float) {
        _state.update { current ->
            current.copy(warmth = value.coerceIn(0.0f, 1.0f))
        }
    }

    fun setPaused(paused: Boolean) {
        _state.update { current -> current.copy(isPaused = paused) }
    }

    fun togglePaused() {
        _state.update { current -> current.copy(isPaused = !current.isPaused) }
    }

    /** Marca el servicio como activo; al desactivarlo se limpia la pausa. */
    fun setActive(active: Boolean) {
        _state.update { current ->
            current.copy(
                isActive = active,
                isPaused = if (active) current.isPaused else false
            )
        }
    }
}
