package io.github.pdjm.livetv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.pdjm.livetv.player.LivePlayer
import io.github.pdjm.livetv.ui.AppViewModel
import io.github.pdjm.livetv.ui.HomeViewModel
import io.github.pdjm.livetv.player.PlaybackController
import io.github.pdjm.livetv.ui.heading
import io.github.pdjm.livetv.ui.description
import kotlinx.coroutines.delay

private enum class PlayerOverlay { HIDDEN, CONTROLS, TRACKS, MORE, INFO }

@Composable
fun PlayerScreen(app: AppViewModel, playback: PlaybackController, home: HomeViewModel) {
    val chosen = playback.chosen.collectAsStateWithLifecycle().value
    val session by playback.ui.collectAsStateWithLifecycle()
    val state by playback.playerState.collectAsStateWithLifecycle()
    val guideActive by home.guideActive.collectAsStateWithLifecycle()

    val channel = chosen ?: return

    var overlay by remember { mutableStateOf(PlayerOverlay.CONTROLS) }
    var lastInteraction by remember { mutableIntStateOf(0) }

    fun showControls() {
        overlay = PlayerOverlay.CONTROLS
        lastInteraction++
    }

    // Read only while the banner can be seen: with the controls hidden nothing queries the guide
    val nowNext = if (guideActive && overlay == PlayerOverlay.CONTROLS && session.error == null) {
        rememberNowNext(channel, home)
    } else null

    // Not while paused ("Go live" stays in reach); a panel open is not the controls
    HideControlsLater(overlay == PlayerOverlay.CONTROLS, lastInteraction, hold = session.error != null || state.paused) {
        overlay = PlayerOverlay.HIDDEN
    }
    LaunchedEffect(state.tracks) {
        if (overlay == PlayerOverlay.TRACKS && !hasTrackChoice(state.tracks)) showControls()
    }
    // Information panel: read again every second while open (the stream may still be opening)
    var info by remember { mutableStateOf<LivePlayer.StreamInfo?>(null) }
    LaunchedEffect(overlay == PlayerOverlay.INFO, channel.id) {
        if (overlay != PlayerOverlay.INFO) return@LaunchedEffect
        while (true) {
            info = playback.player.streamInfo()
            delay(1_000)
        }
    }

    FullScreenPlayerWindow()

    // A panel or menu closes first; otherwise Back leaves the full screen at once, controls shown or not
    BackHandler {
        when (overlay) {
            PlayerOverlay.TRACKS, PlayerOverlay.MORE, PlayerOverlay.INFO -> showControls()
            PlayerOverlay.CONTROLS, PlayerOverlay.HIDDEN -> app.back()
        }
    }

    // Only for watching: channels are chosen on the main screen.
    // No background: the picture is drawn beneath, over the whole window (VideoLayer)
    Box(
        Modifier
            .fillMaxSize()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                if (overlay == PlayerOverlay.CONTROLS) overlay = PlayerOverlay.HIDDEN else showControls()
            },
    ) {
        // Not while paused: the stream is closed on purpose then
        if (state.waiting && session.error == null) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(48.dp))
        }

        val controlsVisible = overlay != PlayerOverlay.HIDDEN && session.error == null
        // nowNext is only read with the controls shown and no error
        AnimatedVisibility(
            visible = nowNext?.now != null || nowNext?.next != null,
            enter = fadeIn(),
            exit = fadeOut(),
            // Clear of the camera, like the controls under it
            modifier = Modifier.align(Alignment.BottomStart)
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .padding(start = 20.dp, bottom = 96.dp),
        ) {
            if (nowNext != null) ProgrammeBanner(nowNext)
        }

        AnimatedVisibility(controlsVisible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            PlayerControls(
                title = channel.name,
                number = channel.number,
                paused = state.paused,
                muted = state.muted,
                resize = state.resize,
                tracksOpen = overlay == PlayerOverlay.TRACKS,
                tracks = state.tracks,
                infoOpen = overlay == PlayerOverlay.INFO,
                info = info,
                onClose = { app.fullScreen(false) },
                onPause = { playback.togglePause(); showControls() },
                onMute = { playback.setMuted(!state.muted); showControls() },
                onTracks = {
                    if (overlay == PlayerOverlay.TRACKS) showControls() else overlay = PlayerOverlay.TRACKS
                },
                onPickTrack = { track, type ->
                    playback.selectTrack(track, type)
                    showControls()
                },
                moreOpen = overlay == PlayerOverlay.MORE,
                onMore = { overlay = if (overlay == PlayerOverlay.MORE) PlayerOverlay.CONTROLS else PlayerOverlay.MORE },
                onResize = {
                    playback.toggleFill()
                    showControls()
                },
                onInfo = { overlay = PlayerOverlay.INFO },
            )
        }

        session.error?.let { error ->
            PlaybackErrorOverlay(
                heading = stringResource(error.heading()),
                body = stringResource(error.description()),
                retrying = session.retrying,
                onRetry = playback::retryNow,
                onClose = app::stopWatching,
            )
        }
    }
}

/**
 * Full screen without the system bars (a swipe from the edge shows them for a moment).
 * Orientation and screen-on are set by the app root, for the list and the full screen alike.
 */
@Composable
private fun FullScreenPlayerWindow() {
    val view = LocalView.current
    val activity = LocalActivity.current
    DisposableEffect(Unit) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}
