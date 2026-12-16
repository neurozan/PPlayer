package io.github.pdjm.pplayer.data

import com.google.gson.stream.MalformedJsonException
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

class LoadErrorTest {
    @Test
    fun `network and TLS failures are unreachable`() {
        assertTrue(LoadError.from(UnknownHostException("host")) is LoadError.Unreachable)
        assertTrue(LoadError.from(SocketTimeoutException("timeout")) is LoadError.Unreachable)
        assertTrue(LoadError.from(SSLHandshakeException("Chain validation failed")) is LoadError.Unreachable)
    }

    @Test
    fun `an answer that is not data is a bad response`() {
        assertTrue(LoadError.from(MalformedJsonException("<html>")) is LoadError.BadResponse)
        assertTrue(LoadError.from(IllegalStateException("Expected BEGIN_ARRAY")) is LoadError.BadResponse)
    }
}
