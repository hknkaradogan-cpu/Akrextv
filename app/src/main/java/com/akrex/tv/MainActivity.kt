package com.akrex.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.graphics.toArgb
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.akrex.tv.ui.AkrexRoot
import com.akrex.tv.ui.theme.AkrexColors
import com.akrex.tv.ui.theme.AkrexTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AkrexColors.Black.toArgb()),
        )
        super.onCreate(savedInstanceState)
        setContent {
            AkrexTheme { AkrexRoot() }
        }
    }
}
