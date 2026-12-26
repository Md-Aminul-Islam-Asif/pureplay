package com.pureplay.app

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.ui.graphics.Color
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen

class MainActivity : ComponentActivity() {
    private var pip by mutableStateOf(false)
    var enterVideoPip: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { PurePlay(this, pip) }
    }

    @Suppress("DEPRECATION")
    override fun onResume() {
        super.onResume()
        val screen = windowManager.defaultDisplay
        val current = screen.mode
        val best = screen.supportedModes.filter {
            it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight
        }.maxByOrNull { it.refreshRate } ?: return
        window.attributes = window.attributes.apply {
            preferredDisplayModeId = best.modeId
            preferredRefreshRate = best.refreshRate
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        enterVideoPip?.invoke()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pip = isInPictureInPictureMode
    }
}

@Composable
fun PureTheme(theme: String, accent: Int, content: @Composable () -> Unit) {
    val mint = Color(accent)
    val base = when (theme) {
        "Light" -> lightColorScheme(primary = Color(mint.red * .44f, mint.green * .44f, mint.blue * .44f), secondaryContainer = mint.copy(alpha = .35f))
        "Black" -> darkColorScheme(primary = mint, onPrimary = Color.Black, background = Color.Black, surface = Color.Black)
        else -> darkColorScheme(primary = mint, onPrimary = Color.Black, background = Color(0xff101212), surface = Color(0xff101212))
    }
    MaterialTheme(colorScheme = base, content = content)
}

