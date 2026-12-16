package io.github.pdjm.pplayer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import io.github.pdjm.pplayer.ui.AppRoot
import io.github.pdjm.pplayer.ui.AppViewModel
import io.github.pdjm.pplayer.ui.theme.PPlayerTheme

class MainActivity : ComponentActivity() {
    private val appViewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Same layout on every Android version (Android 15 forces edge-to-edge): screens pad for the bars
        enableEdgeToEdge()
        setContent {
            PPlayerTheme {
                AppRoot(appViewModel, container.playback, onExit = { finish() })
            }
        }
    }

    override fun onStart() {
        super.onStart()
        container.foreground.value = true
    }

    override fun onStop() {
        container.foreground.value = false
        super.onStop()
    }
}
