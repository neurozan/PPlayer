package io.github.pdjm.livetv.player

import androidx.media3.common.PlaybackException

/**
 * Playback failures as the user sees them. Only [NETWORK] is retried, a few times and spaced out:
 * Xtream panels have flood protection, and a refused stream (too many connections) needs time to
 * free its slot.
 */
enum class PlaybackError {
    /** Generic open failure, lost connection, stream ended, or stalled or frozen playback. */
    NETWORK,
    /** No decoder for this video */
    UNSUPPORTED_FORMAT,
    UNKNOWN,
}

object PlaybackErrors {
    /** Wait before each automatic retry, and how many follow one another without a moving picture. */
    const val RETRY_DELAY_MS = 15_000L
    const val MAX_RETRIES = 4

    /** Opening without a moving picture this long: the stream will not come (the connection gives up after 30 s). */
    const val OPEN_TIMEOUT_MS = 40_000L

    /** Once playing, no progress this long (buffering or a frozen picture): the stream is lost. */
    const val STUCK_TIMEOUT_MS = 20_000L

    /** End of stream that lasts this long is the provider closing the channel, not an HLS reload. */
    const val LIVE_END_CONFIRM_MS = 3_000L

    /** The provider closing the channel reopens it at once, at most once in this time; then it is a failure. */
    const val REOPEN_INTERVAL_MS = 60_000L

    /** ExoPlayer's error code ([PlaybackException.errorCode]) as the user sees it. */
    fun fromCode(code: Int): PlaybackError = when (code) {
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED -> PlaybackError.UNSUPPORTED_FORMAT
        // Also what a provider's HTML error page gives (served with 200): not the device's fault
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
        PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED -> PlaybackError.UNKNOWN
        // A connection, a timeout, a broken piece of the stream: worth another try
        else -> PlaybackError.NETWORK
    }
}
