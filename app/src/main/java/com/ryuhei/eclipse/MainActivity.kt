package com.ryuhei.eclipse

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.ryuhei.eclipse.ui.permissions.PermissionsScreen
import com.ryuhei.eclipse.ui.theme.EclipseTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            EclipseTheme {
                PermissionsScreen()
            }
        }
    }
}
