package com.ryuhei.eclipse.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

/*
 * Eclipse es una app nocturna: usamos siempre el esquema oscuro.
 * No se usa color dinámico para garantizar el mismo contraste en todos
 * los dispositivos, incluso con el overlay activo.
 */
private val EclipseColorScheme = darkColorScheme(
    primary = EclipseAmber,
    onPrimary = EclipseOnAmber,
    primaryContainer = EclipseAmberContainer,
    onPrimaryContainer = EclipseOnAmberContainer,
    secondary = EclipseMuted,
    onSecondary = EclipseBlack,
    secondaryContainer = EclipseAmberContainer,
    onSecondaryContainer = EclipseOnAmberContainer,
    tertiary = EclipseGreen,
    onTertiary = EclipseBlack,
    background = EclipseBlack,
    onBackground = EclipseText,
    surface = EclipseSurface,
    onSurface = EclipseText,
    surfaceVariant = EclipseSurfaceVariant,
    onSurfaceVariant = EclipseMuted,
    outline = EclipseOutline,
    error = EclipseRed,
    onError = EclipseOnRed
)

@Composable
fun EclipseTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = EclipseColorScheme,
        typography = Typography,
        content = content
    )
}
