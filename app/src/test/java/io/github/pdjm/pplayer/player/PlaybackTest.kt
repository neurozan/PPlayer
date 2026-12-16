package io.github.pdjm.pplayer.player

import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackTest {
    @Test
    fun `player error codes decide playback failures`() {
        assertEquals(PlaybackError.NETWORK, PlaybackErrors.fromCode(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED))
        assertEquals(PlaybackError.NETWORK, PlaybackErrors.fromCode(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS))
        assertEquals(PlaybackError.NETWORK, PlaybackErrors.fromCode(PlaybackException.ERROR_CODE_DECODING_FAILED))
        assertEquals(PlaybackError.UNKNOWN, PlaybackErrors.fromCode(PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED))
        assertEquals(PlaybackError.UNSUPPORTED_FORMAT, PlaybackErrors.fromCode(PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED))
        assertEquals(PlaybackError.UNSUPPORTED_FORMAT, PlaybackErrors.fromCode(PlaybackException.ERROR_CODE_DECODER_INIT_FAILED))
    }
}
