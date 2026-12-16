package io.github.pdjm.pplayer.player

import kotlin.math.abs

/**
 * A stream's frame rate, from the times of its frames: MPEG-TS streams (most live IPTV) do not state
 * it, and the TV's refresh rate is chosen from it. The middle of [WINDOW] gaps between frames, so a
 * frame dropped now and then (a longer gap) does not change it; snapped to a standard rate.
 * Frames arrive on the player's thread, [reset] comes from the app's.
 */
internal class FrameRateMeter {
    private val gaps = LongArray(WINDOW)
    private var count = 0
    private var lastUs = NONE
    private var rate: Float? = null

    /** A frame shown at [presentationTimeUs]; the rate once known (null before, or an unusual rate). */
    @Synchronized
    fun onFrame(presentationTimeUs: Long): Float? {
        if (rate != null || count == WINDOW) return rate
        val gap = if (lastUs == NONE) 0L else presentationTimeUs - lastUs
        lastUs = presentationTimeUs
        // A jump in the stream is not a gap between frames
        if (gap in 1..MAX_GAP_US) {
            gaps[count++] = gap
            if (count == WINDOW) rate = snap(1_000_000f / gaps.sorted()[WINDOW / 2])
        }
        return rate
    }

    @Synchronized
    fun reset() {
        count = 0
        lastUs = NONE
        rate = null
    }

    internal companion object {
        const val WINDOW = 30
        const val MAX_GAP_US = 200_000L
        private const val NONE = Long.MIN_VALUE
        private val STANDARD = floatArrayOf(23.976f, 24f, 25f, 29.97f, 30f, 48f, 50f, 59.94f, 60f)

        /** The standard rate within 1.5 % of [fps], if any. */
        fun snap(fps: Float): Float? = STANDARD.minBy { abs(it - fps) }.takeIf { abs(it - fps) / it < 0.015f }
    }
}
