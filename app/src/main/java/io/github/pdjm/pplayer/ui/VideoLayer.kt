package io.github.pdjm.pplayer.ui

import android.view.SurfaceView
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.SubtitleView
import io.github.pdjm.pplayer.player.LivePlayer
import kotlin.math.roundToInt

/** Where the picture goes on the main screen: the preview reports its place here. */
@Stable
class VideoSlot {
    /**
     * In the app root's coordinates. Kept when the preview leaves the screen: coming back, the
     * picture is in place before the preview has measured itself again.
     */
    var bounds by mutableStateOf<Rect?>(null)
}

val LocalVideoSlot = staticCompositionLocalOf { VideoSlot() }

/** The preview's place for the picture, drawn beneath it by [VideoLayer]. */
fun Modifier.videoSlot(slot: VideoSlot): Modifier = onGloballyPositioned { slot.bounds = it.boundsInRoot() }

/**
 * The one video surface of the app, beneath every screen: the whole window when [fill] (full
 * screen, picture-in-picture), otherwise the place of the preview ([slot]). Going from one to the
 * other only resizes the surface, so the decoder keeps going and the picture goes on at once. The
 * screens above leave it uncovered (no background over the picture).
 *
 * The surface takes the picture's shape: fitted in its place, or covering the window (cropped) in
 * the Fill mode. Subtitles are drawn over it.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun VideoLayer(player: LivePlayer, slot: VideoSlot, fill: Boolean) {
    val playerState = player.state.collectAsStateWithLifecycle()
    val aspect by remember { derivedStateOf { playerState.value.videoAspect } }
    val cover by remember(fill) { derivedStateOf { fill && playerState.value.resize == LivePlayer.ResizeMode.FILL } }
    Box(
        Modifier
            .fillMaxSize()
            .layout { measurable, constraints ->
                // Read here: the preview moving only moves the surface, nothing is composed again
                val bounds = slot.bounds.takeUnless { fill }
                val width = bounds?.width?.roundToInt()?.coerceAtLeast(1) ?: constraints.maxWidth
                val height = bounds?.height?.roundToInt()?.coerceAtLeast(1) ?: constraints.maxHeight
                val placeable = measurable.measure(Constraints.fixed(width, height))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.place(bounds?.left?.roundToInt() ?: 0, bounds?.top?.roundToInt() ?: 0)
                }
            }
            .background(Color.Black),
    ) {
        AndroidView(
            factory = { context -> SurfaceView(context).also { player.attach(it.holder) } },
            modifier = Modifier.fillMaxSize().layout { measurable, constraints ->
                // Never 0: a 0 × 0 place without a picture size would divide 0 by 0
                val width = constraints.maxWidth.coerceAtLeast(1)
                val height = constraints.maxHeight.coerceAtLeast(1)
                val picture = aspect.takeIf { it > 0f } ?: (width.toFloat() / height)
                // Fitted: limited by the side where the place is narrower than the picture; covering: the other
                val wider = width.toFloat() / height > picture
                val (w, h) = if (wider != cover) (height * picture).roundToInt() to height else width to (width / picture).roundToInt()
                val placeable = measurable.measure(Constraints.fixed(w.coerceAtLeast(1), h.coerceAtLeast(1)))
                layout(width, height) { placeable.place((width - w) / 2, (height - h) / 2) }
            },
            onRelease = { view -> player.detach(view.holder) },
        )
        AndroidView(
            factory = { context ->
                SubtitleView(context).also {
                    // The size and colours chosen in Android's caption settings
                    it.setUserDefaultStyle()
                    it.setUserDefaultTextSize()
                    player.attachSubtitles(it)
                }
            },
            modifier = Modifier.fillMaxSize(),
            onRelease = player::detachSubtitles,
        )
    }
}
