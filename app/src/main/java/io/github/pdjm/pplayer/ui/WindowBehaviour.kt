package io.github.pdjm.pplayer.ui

import android.app.PictureInPictureParams
import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Build
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer
import io.github.pdjm.pplayer.player.LivePlayer
import io.github.pdjm.pplayer.player.PlaybackError
import io.github.pdjm.pplayer.ui.components.AppIcons

// How the app behaves as a window: orientation, screen kept on and the picture-in-picture
// window. AppRoot decides when; these do it.

/**
 * The screen turns with the device (as the system's auto-rotate allows). Phones: turning sideways
 * opens the full screen and upright again closes it ([onTurned], only while [followTurns]); the
 * full-screen button turns a phone held upright to landscape. Tablets turn freely.
 */
@Composable
internal fun ScreenOrientation(fullScreen: Boolean, tablet: Boolean, followTurns: Boolean, onTurned: (Boolean) -> Unit) {
    val activity = LocalActivity.current ?: return
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val report by rememberUpdatedState(onTurned)
    LaunchedEffect(fullScreen, tablet) {
        activity.requestedOrientation = if (fullScreen && !tablet && !landscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    // Only a change counts: the button and Back are not undone by the way the phone is held
    LaunchedEffect(landscape) {
        if (!tablet && followTurns) report(landscape)
    }
}

/** Over the picture in the small window: a spinner while it reconnects, or a short failure notice. */
@Composable
internal fun WindowPlayer(state: LivePlayer.State, error: PlaybackError?) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when {
            error != null -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(8.dp),
            ) {
                Icon(AppIcons.Warning, null, tint = Color.White, modifier = Modifier.size(28.dp))
                Text(
                    stringResource(error.heading()),
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                )
            }
            state.waiting -> CircularProgressIndicator(Modifier.size(32.dp))
        }
    }
}

/**
 * Picture-in-picture while [allowed] (a channel playing on screen), entered as the user leaves the
 * app: by the system from Android 12, by hand before. [video]: where the picture is in the window;
 * the system's animation then starts from it, instead of covering the window until the app has
 * drawn itself again in the small size. Closing the window stops the app as usual (stream
 * closed). Returns whether the app is in the window now.
 */
@Composable
internal fun rememberPictureInPicture(allowed: Boolean, video: Rect?): Boolean {
    val activity = LocalActivity.current as? ComponentActivity ?: return false
    val supported = remember(activity) { activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) }
    var inWindow by remember { mutableStateOf(activity.isInPictureInPictureMode) }
    val canEnter by rememberUpdatedState(allowed && supported)
    val hint by rememberUpdatedState(video)
    DisposableEffect(activity) {
        val modeChanged = Consumer<PictureInPictureModeChangedInfo> { inWindow = it.isInPictureInPictureMode }
        val leaving = Runnable {
            if (canEnter && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                runCatching { activity.enterPictureInPictureMode(pictureInPictureParams(hint).build()) }
            }
        }
        activity.addOnPictureInPictureModeChangedListener(modeChanged)
        activity.addOnUserLeaveHintListener(leaving)
        onDispose {
            activity.removeOnPictureInPictureModeChangedListener(modeChanged)
            activity.removeOnUserLeaveHintListener(leaving)
        }
    }
    // Not while in the window: new parameters (a reconnection, the smaller size) make the system
    // place the window again; they are sent again on the way back
    if (supported && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !inWindow) {
        LaunchedEffect(allowed, video) {
            runCatching {
                activity.setPictureInPictureParams(
                    pictureInPictureParams(video).setAutoEnterEnabled(allowed).setSeamlessResizeEnabled(false).build(),
                )
            }
        }
    }
    return inWindow
}

private fun pictureInPictureParams(video: Rect?) = PictureInPictureParams.Builder()
    .setAspectRatio(Rational(16, 9))
    .apply { if (video != null && !video.isEmpty) setSourceRectHint(video) }

/** The 16:9 picture centred in a window of [size] (the full screen, picture fitted). */
internal fun centred16by9(size: IntSize): Rect {
    val width = minOf(size.width, size.height * 16 / 9)
    val height = width * 9 / 16
    val left = (size.width - width) / 2
    val top = (size.height - height) / 2
    return Rect(left, top, left + width, top + height)
}

@Composable
internal fun KeepScreenOn(on: Boolean) {
    val view = LocalView.current
    DisposableEffect(on) {
        view.keepScreenOn = on
        onDispose { view.keepScreenOn = false }
    }
}

/** Smallest width from which the device counts as a tablet (no fixed orientation). */
internal const val TABLET_DP = 600

/** An Android TV or Google TV: the remote, no turning; laid out like a tablet held sideways. */
@Composable
internal fun rememberIsTv(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        val ui = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        ui?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    }
}
