package com.ryuhei.eclipse.dimmer

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import com.ryuhei.eclipse.MainActivity
import com.ryuhei.eclipse.R
import com.ryuhei.eclipse.permissions.PermissionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Mosaico de Ajustes Rápidos de Eclipse.
 *
 * - Se suscribe a [DimmerStateHolder] solo mientras el mosaico es visible.
 * - Activo (sin pausa) → STATE_ACTIVE con el porcentaje del filtro.
 * - Activo y pausado → STATE_INACTIVE con "Pausado".
 * - Apagado → STATE_INACTIVE con "Apagado".
 * - Sin permiso de superposición, abre la app para concederlo en lugar de
 *   intentar iniciar el servicio (que fallaría).
 */
class EclipseTileService : TileService() {

    private var tileScope: CoroutineScope? = null
    private var listeningJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()

        listeningJob?.cancel()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        tileScope = scope
        listeningJob = scope.launch {
            DimmerStateHolder.state.collect { state -> renderTile(state) }
        }
    }

    override fun onStopListening() {
        listeningJob?.cancel()
        listeningJob = null
        tileScope?.cancel()
        tileScope = null
        super.onStopListening()
    }

    override fun onTileAdded() {
        super.onTileAdded()
        // Estado inmediato aunque la escucha aún no haya emitido.
        renderTile(DimmerStateHolder.state.value)
    }

    override fun onDestroy() {
        listeningJob?.cancel()
        listeningJob = null
        tileScope?.cancel()
        tileScope = null
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()

        // Sin superposición no se puede mostrar el filtro: guiamos al usuario.
        if (!PermissionManager.canDrawOverlays(this)) {
            openApp()
            return
        }

        val current = DimmerStateHolder.state.value
        when {
            !current.isActive -> startDimmer()
            current.isPaused -> DimmerStateHolder.setPaused(false)
            else -> stopService(Intent(this, DimmerForegroundService::class.java))
        }

        // Refresco inmediato sin esperar a la próxima emisión del flujo.
        renderTile(DimmerStateHolder.state.value)
    }

    // ---------------------------------------------------------------------
    // Estado visual
    // ---------------------------------------------------------------------

    private fun renderTile(state: DimmerState) {
        val tile = qsTile ?: return

        tile.icon = Icon.createWithResource(this, R.drawable.ic_eclipse_tile)
        tile.label = getString(R.string.app_name)
        tile.state = if (state.isActive && !state.isPaused) {
            Tile.STATE_ACTIVE
        } else {
            Tile.STATE_INACTIVE
        }

        // El subtítulo del mosaico existe desde Android 10 (API 29).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                !state.isActive -> getString(R.string.tile_subtitle_off)
                state.isPaused -> getString(R.string.tile_subtitle_paused)
                else -> {
                    val percent = (state.opacity * 100f).roundToInt()
                    getString(R.string.tile_subtitle_filter, percent)
                }
            }
        }

        tile.updateTile()
    }

    // ---------------------------------------------------------------------
    // Acciones
    // ---------------------------------------------------------------------

    private fun startDimmer() {
        runCatching {
            ContextCompat.startForegroundService(
                this,
                Intent(this, DimmerForegroundService::class.java)
            )
        }.onFailure {
            // Restricciones de segundo plano o permiso revocado: abrimos la app.
            openApp()
        }
    }

    /**
     * Abre MainActivity para conceder permisos. En Android 14+ se usa la
     * variante con PendingIntent, obligatoria desde API 34. En versiones
     * anteriores solo existe la variante con Intent, por eso se suprime el
     * aviso de deprecación: la llamada está protegida por la comprobación de SDK.
     */
    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                REQUEST_OPEN_APP,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            startActivityAndCollapse(intent)
        }
    }

    private companion object {
        const val REQUEST_OPEN_APP = 2001
    }
}
