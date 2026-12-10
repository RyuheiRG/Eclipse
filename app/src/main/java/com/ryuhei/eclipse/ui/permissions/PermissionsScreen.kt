package com.ryuhei.eclipse.ui.permissions

import android.Manifest
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ryuhei.eclipse.R
import com.ryuhei.eclipse.permissions.PermissionManager
import com.ryuhei.eclipse.permissions.PermissionStatus
import com.ryuhei.eclipse.ui.theme.EclipseTheme

/**
 * Pantalla de bienvenida de la Fase 1: explica y solicita los permisos
 * especiales que Eclipse necesita. Mientras falte alguno, muestra tarjetas
 * con una acción directa a los Ajustes de Android.
 */
@Composable
fun PermissionsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var status by remember { mutableStateOf(PermissionManager.currentStatus(context)) }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        // Se relee el estado real, no solo el booleano del callback.
        status = PermissionManager.currentStatus(context)
    }

    // Al volver de Ajustes de Android, la activity se reanuda: revalidamos.
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                status = PermissionManager.currentStatus(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (status.allGranted) {
        PermissionsReady(modifier = modifier)
    } else {
        PendingPermissions(
            status = status,
            onRequestWriteSettings = {
                context.openSystemSettings(PermissionManager.writeSettingsIntent(context))
            },
            onRequestOverlay = {
                context.openSystemSettings(PermissionManager.overlayPermissionIntent(context))
            },
            onRequestNotifications = {
                if (PermissionManager.areNotificationsRuntimePermissionRequired()) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onOpenAppSettings = {
                context.openSystemSettings(PermissionManager.appDetailsIntent(context))
            },
            modifier = modifier
        )
    }
}

@Composable
private fun PendingPermissions(
    status: PermissionStatus,
    onRequestWriteSettings: () -> Unit,
    onRequestOverlay: () -> Unit,
    onRequestNotifications: () -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            EclipseMark()
            Spacer(Modifier.height(20.dp))

            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.permissions_tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(32.dp))
            Text(
                text = stringResource(R.string.permissions_pending_heading),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.permissions_pending_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(20.dp))

            if (!status.writeSettingsGranted) {
                PermissionCard(
                    icon = Icons.Filled.Settings,
                    iconDescription = stringResource(R.string.permission_write_settings_icon),
                    title = stringResource(R.string.permission_write_settings_title),
                    description = stringResource(R.string.permission_write_settings_description),
                    actionLabel = stringResource(R.string.permission_write_settings_action),
                    onAction = onRequestWriteSettings
                )
                Spacer(Modifier.height(16.dp))
            }

            if (!status.overlayGranted) {
                PermissionCard(
                    icon = Icons.Filled.Lock,
                    iconDescription = stringResource(R.string.permission_overlay_icon),
                    title = stringResource(R.string.permission_overlay_title),
                    description = stringResource(R.string.permission_overlay_description),
                    actionLabel = stringResource(R.string.permission_overlay_action),
                    onAction = onRequestOverlay
                )
                Spacer(Modifier.height(16.dp))
            }

            if (!status.notificationsGranted) {
                PermissionCard(
                    icon = Icons.Filled.Notifications,
                    iconDescription = stringResource(R.string.permission_notifications_icon),
                    title = stringResource(R.string.permission_notifications_title),
                    description = stringResource(R.string.permission_notifications_description),
                    actionLabel = stringResource(R.string.permission_notifications_action),
                    onAction = onRequestNotifications,
                    secondaryActionLabel = stringResource(R.string.permission_notifications_settings),
                    onSecondaryAction = onOpenAppSettings
                )
            }

            Spacer(Modifier.height(28.dp))
            Text(
                text = stringResource(R.string.permissions_footer),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    iconDescription: String,
    title: String,
    description: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
        )
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = iconDescription,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                PendingPill()
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Button(
                onClick = onAction,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge
                )
            }

            if (secondaryActionLabel != null && onSecondaryAction != null) {
                TextButton(
                    onClick = onSecondaryAction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        text = secondaryActionLabel,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun PendingPill() {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Text(
            text = stringResource(R.string.permissions_status_pending),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun PermissionsReady(modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 32.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = stringResource(R.string.permissions_ready_icon),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(96.dp)
            )
            Spacer(Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.permissions_ready_title),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.permissions_ready_message),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(28.dp))
            EclipseMark(modifier = Modifier.size(72.dp))
        }
    }
}

/** Marca visual de Eclipse: un disco ámbar parcialmente eclipsado. */
@Composable
private fun EclipseMark(modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    val background = MaterialTheme.colorScheme.background

    Canvas(modifier = modifier.size(112.dp)) {
        drawCircle(
            color = primary.copy(alpha = 0.16f),
            radius = size.minDimension * 0.52f
        )
        drawCircle(
            color = primary,
            radius = size.minDimension * 0.42f
        )
        drawCircle(
            color = background,
            radius = size.minDimension * 0.38f,
            center = center + Offset(
                x = size.minDimension * 0.10f,
                y = -size.minDimension * 0.06f
            )
        )
    }
}

/**
 * Abre un Intent de Ajustes. Si el OEM no soporta la pantalla concreta,
 * cae de forma segura en los detalles de la app en lugar de lanzar.
 */
private fun Context.openSystemSettings(intent: Intent) {
    runCatching { startActivity(intent) }
        .onFailure {
            runCatching { startActivity(PermissionManager.appDetailsIntent(this)) }
        }
}

@Preview(showBackground = true, backgroundColor = 0xFF07070A)
@Composable
private fun PermissionsReadyPreview() {
    EclipseTheme {
        PermissionsReady()
    }
}
