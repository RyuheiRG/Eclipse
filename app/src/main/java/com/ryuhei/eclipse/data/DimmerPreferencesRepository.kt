package com.ryuhei.eclipse.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ryuhei.eclipse.dimmer.DimmerState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.eclipseDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "eclipse_prefs"
)

/** Valores persistidos del filtro, ya saneados a sus rangos seguros. */
data class DimmerPreferences(
    val opacity: Float = DimmerState.INITIAL_OPACITY,
    val warmth: Float = DimmerState.INITIAL_WARMTH
)

/**
 * Persistencia local de Eclipse con Preferences DataStore.
 * No hay red, cuentas ni telemetría: todo vive en el dispositivo.
 */
class DimmerPreferencesRepository(context: Context) {

    private val dataStore = context.applicationContext.eclipseDataStore

    val preferences: Flow<DimmerPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { stored ->
            DimmerPreferences(
                opacity = (stored[OPACITY_KEY] ?: DimmerState.INITIAL_OPACITY)
                    .coerceIn(DimmerState.MIN_OPACITY, DimmerState.MAX_OPACITY),
                warmth = (stored[WARMTH_KEY] ?: DimmerState.INITIAL_WARMTH)
                    .coerceIn(0f, 1f)
            )
        }

    /** Lectura puntual para arranques del servicio fuera de la UI. */
    suspend fun load(): DimmerPreferences = preferences.first()

    suspend fun saveOpacity(value: Float) {
        val safeValue = value.coerceIn(DimmerState.MIN_OPACITY, DimmerState.MAX_OPACITY)
        writeSafely { stored ->
            stored[OPACITY_KEY] = safeValue
        }
    }

    suspend fun saveWarmth(value: Float) {
        val safeValue = value.coerceIn(0f, 1f)
        writeSafely { stored ->
            stored[WARMTH_KEY] = safeValue
        }
    }

    /**
     * Escritura tolerante a fallos: un disco lleno, un fichero corrupto o una
     * restricción del fabricante no deben cerrar la app. Si la escritura falla,
     * el ajuste se descarta y se reintentará en el siguiente cambio; el estado
     * en memoria (DimmerStateHolder) no se ve afectado.
     */
    private suspend fun writeSafely(transform: suspend (MutablePreferences) -> Unit) {
        try {
            dataStore.edit(transform)
        } catch (e: CancellationException) {
            // La cancelación del scope debe propagarse, no silenciarse.
            throw e
        } catch (e: Exception) {
            // Sin persistencia, pero sin crash.
        }
    }

    private companion object {
        val OPACITY_KEY = floatPreferencesKey("opacity")
        val WARMTH_KEY = floatPreferencesKey("warmth")
    }
}
