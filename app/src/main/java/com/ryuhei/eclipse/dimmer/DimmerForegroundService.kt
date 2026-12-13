package com.ryuhei.eclipse.dimmer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.ryuhei.eclipse.MainActivity
import com.ryuhei.eclipse.R
import com.ryuhei.eclipse.data.DimmerPreferencesRepository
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
 * Servicio en primer plano que mantiene la capa oscura de Eclipse.
 *
 * Reglas de seguridad aplicadas:
 * - No se añade ninguna vista sin [Settings.canDrawOverlays].
 * - La ventana es 100 % pasiva: sin foco y sin toques.
 * - La opacidad efectiva nunca supera [DimmerState.MAX_OPACITY].
 * - Al pausar se oculta la vista (GONE), no se destruye el servicio.
 * - La notificación permite pausar/reanudar y apagar en un toque.
 */
class DimmerForegroundService : Service() {

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var notificationManager: NotificationManager? = null
    private var preferencesRepository: DimmerPreferencesRepository? = null
    private var serviceScope: CoroutineScope? = null
    private var prepareJob: Job? = null
    private var preferencesLoadJob: Job? = null

    private var isObservingState = false
    private var isForegroundStarted = false
    private var preferencesLoaded = false
    private var isStopping = false
    private var lastNotifiedPaused: Boolean? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as? WindowManager
        notificationManager = getSystemService(NotificationManager::class.java)
        preferencesRepository = DimmerPreferencesRepository(applicationContext)
        serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        preferencesLoadJob = serviceScope?.launch { loadPreferencesIfNeeded() }
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Nunca dibujamos el overlay sin el permiso explícito del usuario.
        if (!PermissionManager.canDrawOverlays(this)) {
            stopSelfSafely()
            return START_NOT_STICKY
        }

        when (intent?.action) {
            ACTION_STOP -> {
                stopSelfSafely()
                return START_NOT_STICKY
            }

            ACTION_TOGGLE_PAUSE -> DimmerStateHolder.togglePaused()
        }

        if (!startForegroundSafely()) {
            stopSelfSafely()
            return START_NOT_STICKY
        }

        prepareOverlayAndState()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        prepareJob?.cancel()
        prepareJob = null
        preferencesLoadJob?.cancel()
        preferencesLoadJob = null
        serviceScope?.cancel()
        serviceScope = null
        isObservingState = false

        overlayView?.let { view ->
            try {
                windowManager?.removeView(view)
            } catch (e: IllegalArgumentException) {
                // La vista ya no estaba adjunta: no hay nada que limpiar.
            }
        }
        overlayView = null
        windowManager = null

        if (isForegroundStarted) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            isForegroundStarted = false
        }
        notificationManager = null
        preferencesRepository = null
        preferencesLoaded = false
        lastNotifiedPaused = null

        DimmerStateHolder.setActive(false)
        super.onDestroy()
    }

    // ---------------------------------------------------------------------
    // Preparación y overlay
    // ---------------------------------------------------------------------

    /**
     * Carga primero las preferencias guardadas y solo después monta el overlay.
     * Si el servicio arranca desde fuera de la app, el primer frame ya usa los
     * últimos valores del usuario en lugar de los valores por defecto.
     */
    private fun prepareOverlayAndState() {
        if (overlayView != null) {
            if (!isStopping) {
                startObservingState()
                DimmerStateHolder.setActive(true)
            }
            return
        }
        if (prepareJob?.isActive == true) return

        val scope = serviceScope ?: return
        prepareJob = scope.launch {
            preferencesLoadJob?.join()
            if (isStopping) return@launch

            if (!ensureOverlayAttached()) {
                stopSelfSafely()
                return@launch
            }
            startObservingState()
            DimmerStateHolder.setActive(true)
        }
    }

    private suspend fun loadPreferencesIfNeeded() {
        if (preferencesLoaded) return

        val repository = preferencesRepository
        if (repository != null) {
            val stored = runCatching { repository.load() }.getOrNull()
            if (isStopping) return
            if (stored != null) {
                DimmerStateHolder.setOpacity(stored.opacity)
                DimmerStateHolder.setWarmth(stored.warmth)
            }
        }
        preferencesLoaded = true
    }

    private fun ensureOverlayAttached(): Boolean {
        if (overlayView != null) return true

        val manager = windowManager ?: return false
        val view = View(this)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            title = "EclipseOverlay"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        return try {
            manager.addView(view, params)
            overlayView = view
            renderState(DimmerStateHolder.state.value)
            true
        } catch (e: SecurityException) {
            false
        } catch (e: IllegalArgumentException) {
            false
        }
    }

    private fun startObservingState() {
        if (isObservingState) return
        val scope = serviceScope ?: return
        isObservingState = true
        scope.launch {
            DimmerStateHolder.state.collect { state ->
                renderState(state)
            }
        }
    }

    /**
     * Actualiza la MISMA View ya montada. Nunca se remueve ni se recrea al
     * cambiar opacidad, tinte o pausa, evitando parpadeos.
     */
    private fun renderState(state: DimmerState) {
        val view = overlayView
        if (view != null) {
            val effectiveAlpha =
                if (state.isPaused) 0f
                else state.opacity.coerceIn(DimmerState.MIN_OPACITY, DimmerState.MAX_OPACITY)

            view.visibility = if (state.isPaused) View.GONE else View.VISIBLE
            view.setBackgroundColor(overlayColor(effectiveAlpha, state.warmth))
        }

        if (isForegroundStarted && lastNotifiedPaused != state.isPaused) {
            lastNotifiedPaused = state.isPaused
            notificationManager?.notify(NOTIFICATION_ID, buildNotification(state.isPaused))
        }
    }

    /** Mezcla negro puro con un ámbar cálido y aplica el alpha efectivo. */
    private fun overlayColor(alpha: Float, warmth: Float): Int {
        val safeWarmth = warmth.coerceIn(0f, 1f)
        val safeAlpha = alpha
            .coerceIn(DimmerState.MIN_OPACITY, DimmerState.MAX_OPACITY)
            .times(ALPHA_MAX)
            .roundToInt()
            .coerceIn(0, ALPHA_MAX)

        val red = (WARM_RED * safeWarmth).roundToInt().coerceIn(0, 255)
        val green = (WARM_GREEN * safeWarmth).roundToInt().coerceIn(0, 255)
        val blue = (WARM_BLUE * safeWarmth).roundToInt().coerceIn(0, 255)

        return Color.argb(safeAlpha, red, green, blue)
    }

    // ---------------------------------------------------------------------
    // Notificación
    // ---------------------------------------------------------------------

    private fun createNotificationChannel() {
        // Un fallo del fabricante creando el canal no debe impedir el servicio:
        // la notificación se publica igual en el canal por defecto.
        runCatching {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_description)
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
                lockscreenVisibility = NotificationCompat.VISIBILITY_SECRET
            }
            notificationManager?.createNotificationChannel(channel)
        }
    }

    private fun startForegroundSafely(): Boolean {
        val notification = buildNotification(DimmerStateHolder.state.value.isPaused)
        val foregroundType =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }

        return try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                foregroundType
            )
            isForegroundStarted = true
            lastNotifiedPaused = DimmerStateHolder.state.value.isPaused
            true
        } catch (e: IllegalStateException) {
            // El sistema no permite arrancar el FGS en este momento.
            false
        } catch (e: SecurityException) {
            // Falta un permiso requerido por el tipo de servicio.
            false
        }
    }

    private fun buildNotification(isPaused: Boolean): Notification {
        val pauseResumeLabel = getString(
            if (isPaused) R.string.notification_action_resume
            else R.string.notification_action_pause
        )
        val statusText = getString(
            if (isPaused) R.string.notification_text_paused
            else R.string.notification_text_active
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_eclipse_notification)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(statusText)
            .setContentIntent(mainActivityPendingIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(
                R.drawable.ic_eclipse_notification,
                pauseResumeLabel,
                servicePendingIntent(ACTION_TOGGLE_PAUSE, REQUEST_TOGGLE_PAUSE)
            )
            .addAction(
                R.drawable.ic_eclipse_notification,
                getString(R.string.notification_action_stop),
                servicePendingIntent(ACTION_STOP, REQUEST_STOP)
            )
            .build()
    }

    private fun mainActivityPendingIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            setPackage(packageName)
        }
        return PendingIntent.getActivity(
            this,
            REQUEST_OPEN_APP,
            intent,
            PENDING_INTENT_FLAGS
        )
    }

    private fun servicePendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, DimmerForegroundService::class.java).apply {
            this.action = action
            setPackage(packageName)
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PENDING_INTENT_FLAGS
        )
    }

    private fun stopSelfSafely() {
        isStopping = true
        prepareJob?.cancel()
        DimmerStateHolder.setActive(false)
        stopSelf()
    }

    companion object {
        const val ACTION_TOGGLE_PAUSE = "com.ryuhei.eclipse.action.TOGGLE_PAUSE"
        const val ACTION_STOP = "com.ryuhei.eclipse.action.STOP"

        private const val CHANNEL_ID = "eclipse_dimmer_channel"
        private const val NOTIFICATION_ID = 1001

        private const val REQUEST_OPEN_APP = 100
        private const val REQUEST_TOGGLE_PAUSE = 101
        private const val REQUEST_STOP = 102

        private val PENDING_INTENT_FLAGS =
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        private const val ALPHA_MAX = 255

        // Tinte ámbar objetivo al 100 % de warmth (negro cálido, no naranja).
        private const val WARM_RED = 58f
        private const val WARM_GREEN = 34f
        private const val WARM_BLUE = 10f
    }
}
