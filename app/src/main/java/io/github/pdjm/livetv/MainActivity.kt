package io.github.pdjm.livetv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import io.github.pdjm.livetv.ui.AppRoot
import io.github.pdjm.livetv.ui.AppViewModel
import io.github.pdjm.livetv.ui.theme.LiveTvTheme

class MainActivity : ComponentActivity() {
    private val appViewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Same layout on every Android version (Android 15 forces edge-to-edge): screens pad for the bars
        enableEdgeToEdge()
        setContent {
            LiveTvTheme {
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
