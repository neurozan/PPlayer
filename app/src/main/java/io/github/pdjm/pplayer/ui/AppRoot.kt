package io.github.pdjm.pplayer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toAndroidRect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.pdjm.pplayer.R
import io.github.pdjm.pplayer.player.PlaybackController
import io.github.pdjm.pplayer.ui.components.AppIcons
import io.github.pdjm.pplayer.ui.screens.MainScreen
import io.github.pdjm.pplayer.ui.screens.PlayerScreen
import io.github.pdjm.pplayer.ui.screens.SettingsScreen
import io.github.pdjm.pplayer.ui.screens.SetupScreen

@Composable
fun AppRoot(appViewModel: AppViewModel, playback: PlaybackController, onExit: () -> Unit) {
    val activeScreen by appViewModel.screen.collectAsStateWithLifecycle()
    val playing = playback.chosen.collectAsStateWithLifecycle().value
    val home: HomeViewModel = viewModel()
    // Scroll positions of the main screen survive the full screen and the settings
    val saved = rememberSaveableStateHolder()
    // The channel on screen: the picture above the list or the full screen (one player and one
    // surface, VideoLayer, for both and for the small window). What plays is decided by the
    // PlaybackController; AppViewModel tells it which screen is shown.
    val watching = playing != null && (activeScreen == Screen.Home || activeScreen == Screen.Player)
    val tv = rememberIsTv()
    val tablet = tv || LocalConfiguration.current.smallestScreenWidthDp >= TABLET_DP
    val settings: SettingsViewModel = viewModel()
    val options by settings.values.collectAsStateWithLifecycle()

    BackHandler {
        if (!appViewModel.back()) onExit()
    }

    // On while a channel really plays: paused or failed, the screen may sleep
    val playerState by playback.playerState.collectAsStateWithLifecycle()
    val session by playback.ui.collectAsStateWithLifecycle()
    val playingNow = watching && playerState.active && !playerState.paused && session.error == null
    KeepScreenOn(playingNow)
    // TVs, with the setting: the refresh rate of the channel on screen (kept in the settings)
    MatchRefreshRate(options.matchFrameRate, playerState.frameRate.takeIf { watching })
    // One video surface beneath the screens, never replaced while the channel is on screen
    val slot = remember { VideoSlot() }
    // Where the picture is, for the small window's animation: the preview, or the full screen
    val fullScreen = activeScreen == Screen.Player
    val windowSize = LocalWindowInfo.current.containerSize
    val video by remember(fullScreen, windowSize) {
        derivedStateOf { if (fullScreen) centred16by9(windowSize) else slot.bounds?.roundToIntRect()?.toAndroidRect() }
    }
    // Leaving the app while a channel plays (opened, not still opening): it goes on in a small window.
    // Not on TVs: there the window is only moved or closed through system menus, so Home stops the channel.
    val inWindow = rememberPictureInPicture(allowed = !tv && playingNow && playerState.loaded, video = video)
    ScreenOrientation(
        fullScreen = fullScreen, tablet = tablet,
        followTurns = watching && !inWindow, onTurned = appViewModel::fullScreen,
    )

    // Only whether the preview has a place yet: its moves are followed by the layer's layout alone
    val slotKnown by remember { derivedStateOf { slot.bounds != null } }
    val fill = inWindow || fullScreen
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (watching && (fill || slotKnown)) VideoLayer(playback.player, slot, fill)
        if (inWindow) {
            WindowPlayer(playerState, session.error)
        } else {
            // Transparent: the picture shows through where the preview leaves room for it
            Surface(Modifier.fillMaxSize(), color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface) {
                CompositionLocalProvider(LocalVideoSlot provides slot) {
                    when (val screen = activeScreen) {
                        Screen.Loading -> LoadingScreen()
                        is Screen.Setup -> SetupScreen(appViewModel, screen.mode)
                        Screen.Home -> saved.SaveableStateProvider("home") {
                            MainScreen(appViewModel, home, playback)
                        }
                        Screen.Settings -> SettingsScreen(appViewModel, home)
                        Screen.Player -> PlayerScreen(appViewModel, playback, home)
                    }
                }
            }
        }
    }
}

/** Loading screen: the mark and a short text. */
@Composable
private fun LoadingScreen() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(32.dp)) {
            Icon(AppIcons.Live, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(80.dp))
            CircularProgressIndicator()
            Text(stringResource(R.string.loading), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
