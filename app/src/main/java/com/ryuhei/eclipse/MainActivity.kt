package com.ryuhei.eclipse

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.ryuhei.eclipse.ui.dimmer.DimmerControlScreen
import com.ryuhei.eclipse.ui.permissions.PermissionsScreen
import com.ryuhei.eclipse.ui.theme.EclipseTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Tema siempre oscuro: forzamos iconos claros en las barras del sistema
        // para que el contraste no dependa del modo claro/oscuro del dispositivo.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            EclipseTheme {
                PermissionsScreen(
                    grantedContent = { DimmerControlScreen() }
                )
            }
        }
    }
}
