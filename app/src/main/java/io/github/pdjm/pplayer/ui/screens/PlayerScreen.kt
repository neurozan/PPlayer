package io.github.pdjm.pplayer.ui.screens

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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyEvent
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.pdjm.pplayer.player.LivePlayer
import io.github.pdjm.pplayer.player.PlaybackController
import io.github.pdjm.pplayer.ui.AppViewModel
import io.github.pdjm.pplayer.ui.HomeViewModel
import io.github.pdjm.pplayer.ui.description
import io.github.pdjm.pplayer.ui.heading
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

    // The remote (TV): only OK takes the focus into the controls, and it is back on the picture when they
    // hide, so up and down change channel there. Touch screens focus nothing.
    val keys = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val screenFocus = remember { FocusRequester() }
    val controlsFocus = remember { FocusRequester() }
    val retryFocus = remember { FocusRequester() }
    var screenFocused by remember { mutableStateOf(false) }
    var intoControls by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // The next or previous channel of the list on the main screen (or of the channel's category)
    fun zap(step: Int) {
        scope.launch {
            // The channel chosen now, not the one drawn: quick presses follow each other
            val current = playback.chosen.value ?: return@launch
            val next = home.nextChannel(current, step) ?: return@launch
            playback.choose(next)
            intoControls = false
            showControls()
        }
    }

    fun onKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        // Moving between the buttons keeps them shown
        if (overlay == PlayerOverlay.CONTROLS) lastInteraction++
        // A key held down repeats: one press is one channel (each opens a stream) or one pause
        val held = event.nativeKeyEvent.repeatCount > 0
        when (event.key) {
            Key.ChannelUp -> if (!held) zap(1)
            Key.ChannelDown -> if (!held) zap(-1)
            // Up and down on the picture; in the controls they move between the buttons
            Key.DirectionUp -> if (!screenFocused) return false else if (!held) zap(1)
            Key.DirectionDown -> if (!screenFocused) return false else if (!held) zap(-1)
            Key.MediaPlayPause -> if (!held) { playback.togglePause(); showControls() }
            Key.MediaPlay -> { if (state.paused) playback.togglePause(); showControls() }
            Key.MediaPause -> { if (!state.paused) playback.togglePause(); showControls() }
            else -> return false
        }
        return true
    }

    // Read only while the banner can be seen: with the controls hidden nothing queries the guide
    val nowNext = if (guideActive && overlay == PlayerOverlay.CONTROLS && session.error == null) {
        rememberNowNext(channel, home)
    } else null

    // Not while paused ("Go live" stays in reach); a panel open is not the controls
    HideControlsLater(overlay == PlayerOverlay.CONTROLS, lastInteraction, hold = session.error != null || state.paused) {
        overlay = PlayerOverlay.HIDDEN
        intoControls = false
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

    val controlsVisible = overlay != PlayerOverlay.HIDDEN && session.error == null
    LaunchedEffect(controlsVisible, intoControls, session.error != null, keys) {
        runCatching {
            when {
                session.error != null && keys -> retryFocus.requestFocus()
                controlsVisible && intoControls && keys -> controlsFocus.requestFocus()
                else -> screenFocus.requestFocus()
            }
        }
    }

    // Only for watching: channels are chosen on the main screen.
    // No background: the picture is drawn beneath, over the whole window (VideoLayer)
    Box(
        Modifier
            .fillMaxSize()
            .focusRequester(screenFocus)
            .onFocusChanged { screenFocused = it.isFocused }
            .onKeyEvent { onKey(it) }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                when {
                    // The remote's OK on the picture: into the controls (shown if they were not)
                    keys -> { intoControls = true; showControls() }
                    overlay == PlayerOverlay.CONTROLS -> overlay = PlayerOverlay.HIDDEN
                    else -> showControls()
                }
            },
    ) {
        // Not while paused: the stream is closed on purpose then
        if (state.waiting && session.error == null) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(48.dp))
        }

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
                focus = controlsFocus,
            )
        }

        session.error?.let { error ->
            PlaybackErrorOverlay(
                heading = stringResource(error.heading()),
                body = stringResource(error.description()),
                retrying = session.retrying,
                onRetry = playback::retryNow,
                onClose = app::stopWatching,
                retryFocus = retryFocus,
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
