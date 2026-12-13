package com.ryuhei.eclipse.permissions

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat

/**
 * Snapshot del estado de los permisos especiales que Eclipse necesita.
 */
data class PermissionStatus(
    val writeSettingsGranted: Boolean,
    val overlayGranted: Boolean,
    val notificationsGranted: Boolean
) {
    val allGranted: Boolean
        get() = writeSettingsGranted && overlayGranted && notificationsGranted
}

/**
 * Único punto de verdad para comprobar y solicitar los permisos de Eclipse.
 *
 * Ninguna comprobación lanza excepciones: si un permiso falta, la UI debe
 * redirigir al usuario a la pantalla de Ajustes correspondiente.
 */
object PermissionManager {

    /** Lee el estado actual de todos los permisos. */
    fun currentStatus(context: Context): PermissionStatus = PermissionStatus(
        writeSettingsGranted = canWriteSettings(context),
        overlayGranted = canDrawOverlays(context),
        notificationsGranted = canPostNotifications(context)
    )

    /** a) Modificar ajustes del sistema (brillo). */
    fun canWriteSettings(context: Context): Boolean =
        runCatching { Settings.System.canWrite(context) }.getOrDefault(false)

    /** b) Mostrar sobre otras apps (overlay). */
    fun canDrawOverlays(context: Context): Boolean =
        runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)

    /**
     * c) Notificaciones: solo es un permiso en runtime desde Android 13 (API 33).
     *
     * Si el fabricante lanza al consultar el permiso, se trata como no concedido:
     * la UI vuelve a pedirlo en lugar de cerrarse.
     */
    fun canPostNotifications(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
        } else {
            true
        }

    /** Indica si hay que lanzar el diálogo de permiso de notificaciones. */
    fun areNotificationsRuntimePermissionRequired(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /** Intent exacto para la pantalla de "Modificar ajustes del sistema". */
    fun writeSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }

    /** Intent exacto para la pantalla de "Mostrar sobre otras apps". */
    fun overlayPermissionIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
            data = Uri.parse("package:${context.packageName}")
        }

    /** Intent a los ajustes de la app, usado como respaldo si algo falla. */
    fun appDetailsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
}
