package io.github.pdjm.pplayer.ui

import android.os.Build
import android.view.Display
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlin.math.abs
import kotlin.math.roundToInt

/** A display mode: its id, resolution and refresh rate. */
internal data class ScreenMode(val id: Int, val width: Int, val height: Int, val hz: Float)

/**
 * The mode to show [fps] smoothly: same resolution as [current], a refresh rate that is a whole
 * multiple of the frame rate. The closest multiple first (59.94 Hz for 59.94 fps), then the highest
 * up to 60 Hz (50 Hz rather than 25 for 25 fps). Null: keep the current one (already a multiple, or
 * no mode fits).
 */
internal fun modeFor(fps: Float, current: ScreenMode, modes: List<ScreenMode>): ScreenMode? {
    if (fps <= 0f || offBy(current.hz, fps) <= MAX_OFF) return null
    val fitting = modes.filter { it.width == current.width && it.height == current.height && offBy(it.hz, fps) <= MAX_OFF }
    return fitting.filter { it.hz <= 60.5f }.minWithOrNull(compareBy<ScreenMode>({ offBy(it.hz, fps) }, { -it.hz }))
        ?: fitting.minWithOrNull(compareBy<ScreenMode>({ offBy(it.hz, fps) }, { it.hz }))
}

/** How far [hz] is from a whole multiple of [fps], in ten-thousandths (0: every frame shown for the same time). */
private fun offBy(hz: Float, fps: Float): Int {
    val times = (hz / fps).roundToInt()
    if (times < 1) return Int.MAX_VALUE
    return (abs(hz / fps - times) / times * 10_000).roundToInt()
}

/** 0.3 % off at most: 60 Hz still counts for 29.97 fps (a frame repeated every 17 s) */
private const val MAX_OFF = 30

/**
 * With [enabled], the TV switches to the refresh rate that suits [fps] (the screen may go black for
 * a moment). Asked of this window only: the system puts its own rate back when the app leaves.
 * Turned off, the window asks for nothing again.
 */
@Composable
internal fun MatchRefreshRate(enabled: Boolean, fps: Float?) {
    val activity = LocalActivity.current ?: return
    LaunchedEffect(enabled, fps) {
        val window = activity.window
        val wanted = window.attributes.preferredDisplayModeId
        if (!enabled) {
            if (wanted != 0) window.attributes = window.attributes.apply { preferredDisplayModeId = 0 }
            return@LaunchedEffect
        }
        if (fps == null) return@LaunchedEffect
        val display = displayOf(activity) ?: return@LaunchedEffect
        val target = modeFor(fps, display.mode.toScreenMode(), display.supportedModes.map { it.toScreenMode() })
            ?: return@LaunchedEffect
        if (target.id != wanted) window.attributes = window.attributes.apply { preferredDisplayModeId = target.id }
    }
}

@Suppress("DEPRECATION")
private fun displayOf(activity: android.app.Activity): Display? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) activity.display else activity.windowManager.defaultDisplay

private fun Display.Mode.toScreenMode() = ScreenMode(modeId, physicalWidth, physicalHeight, refreshRate)
