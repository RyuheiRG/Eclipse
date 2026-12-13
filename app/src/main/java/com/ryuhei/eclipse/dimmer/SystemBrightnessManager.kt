package com.ryuhei.eclipse.dimmer

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.merge

/**
 * Lectura y escritura segura del brillo físico del dispositivo.
 *
 * Nunca lanza excepciones por falta de permiso: [setBrightness] devuelve
 * false si el usuario no ha concedido WRITE_SETTINGS.
 */
class SystemBrightnessManager(context: Context) {

    private val appContext = context.applicationContext
    private val contentResolver = appContext.contentResolver

    // Emisión local inmediata para que el slider no espere al ContentObserver.
    private val localBrightness = MutableStateFlow(readBrightness())
    private val localAutoBrightness = MutableStateFlow(readAutoBrightness())

    fun getCurrentBrightness(): Int = readBrightness()

    fun isAutoBrightnessEnabled(): Boolean = readAutoBrightness()

    /**
     * Escribe el brillo físico en el rango 0..255.
     *
     * Si el brillo automático está activo, se pasa a manual para que el
     * cambio se aplique de inmediato. Devuelve false sin lanzar si falta
     * el permiso o el fabricante rechaza la escritura.
     */
    fun setBrightness(value: Int): Boolean {
        if (!Settings.System.canWrite(appContext)) return false

        val safeValue = value.coerceIn(MIN_BRIGHTNESS, MAX_BRIGHTNESS)
        val success = runCatching {
            val modeSwitched = if (isAutoBrightnessEnabled()) {
                val switched = Settings.System.putInt(
                    contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
                if (switched) {
                    localAutoBrightness.value = false
                }
                switched
            } else {
                true
            }

            val brightnessWritten = Settings.System.putInt(
                contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                safeValue
            )

            modeSwitched && brightnessWritten
        }.getOrDefault(false)

        if (success) {
            localBrightness.value = safeValue
        }
        return success
    }

    /**
     * Flujo del brillo del sistema respaldado por un ContentObserver.
     * Se limpia con [awaitClose] al dejar de recolectar.
     */
    fun observeBrightness(): Flow<Int> = merge(
        localBrightness,
        callbackFlow {
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    trySend(readBrightness())
                }
            }
            // Si el fabricante rechaza el registro, no se propaga la excepción:
            // el flujo queda con la lectura inicial y sin observador.
            runCatching {
                contentResolver.registerContentObserver(
                    Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS),
                    false,
                    observer
                )
            }
            trySend(readBrightness())
            awaitClose {
                runCatching { contentResolver.unregisterContentObserver(observer) }
            }
        }
    ).distinctUntilChanged()

    /** Flujo del modo automático, útil para avisar cuando se pasa a manual. */
    fun observeAutoBrightness(): Flow<Boolean> = merge(
        localAutoBrightness,
        callbackFlow {
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    trySend(readAutoBrightness())
                }
            }
            runCatching {
                contentResolver.registerContentObserver(
                    Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS_MODE),
                    false,
                    observer
                )
            }
            trySend(readAutoBrightness())
            awaitClose {
                runCatching { contentResolver.unregisterContentObserver(observer) }
            }
        }
    ).distinctUntilChanged()

    private fun readBrightness(): Int = runCatching {
        Settings.System.getInt(
            contentResolver,
            Settings.System.SCREEN_BRIGHTNESS,
            DEFAULT_BRIGHTNESS
        )
    }.getOrDefault(DEFAULT_BRIGHTNESS)
        .coerceIn(MIN_BRIGHTNESS, MAX_BRIGHTNESS)

    private fun readAutoBrightness(): Boolean = runCatching {
        Settings.System.getInt(
            contentResolver,
            Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        ) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
    }.getOrDefault(false)

    companion object {
        const val MIN_BRIGHTNESS = 0
        const val MAX_BRIGHTNESS = 255
        const val DEFAULT_BRIGHTNESS = 128
    }
}
