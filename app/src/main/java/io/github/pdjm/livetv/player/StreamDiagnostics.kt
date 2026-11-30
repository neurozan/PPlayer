package io.github.pdjm.livetv.player

import android.util.Log

/**
 * Playback diagnostics written to logcat under the `LiveTvDiag` tag, to find out why a channel
 * does not play: stream format, failures, video codec and decoder (hardware/software).
 *
 * IPTV stream URLs embed the account credentials: callers never pass an address.
 *
 *   adb logcat -s LiveTvDiag
 */
object StreamDiagnostics {
    const val TAG = "LiveTvDiag"

    fun log(engine: String, message: String) {
        Log.i(TAG, "[$engine] $message")
    }

    fun warn(engine: String, message: String) {
        Log.w(TAG, "[$engine] $message")
    }
}
