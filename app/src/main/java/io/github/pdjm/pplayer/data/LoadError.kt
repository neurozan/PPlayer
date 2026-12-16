package io.github.pdjm.pplayer.data

import java.io.IOException

/** Why loading the channels or the guide failed, in terms the screens can explain. */
sealed class LoadError(message: String, cause: Throwable? = null) : IOException(message, cause) {
    /** Username or password refused, or the subscription is not active. */
    class InvalidCredentials : LoadError("account refused")

    /** No connection: host not found, refused, timed out, TLS failure. */
    class Unreachable(cause: Throwable?) : LoadError("unreachable", cause)

    /** The server answered, but not with usable data (web page, HTTP error, no channels or programmes). */
    class BadResponse(detail: String) : LoadError(detail)

    /** Anything else (saving on the device…). */
    class Other(cause: Throwable?) : LoadError("failed", cause)

    companion object {
        /** Maps a low-level failure (OkHttp, parsing, database) to a [LoadError]. */
        fun from(e: Throwable): LoadError = when (e) {
            is LoadError -> e
            // Malformed JSON and a cut answer are IOExceptions too: checked first
            is com.google.gson.stream.MalformedJsonException, is java.io.EOFException,
            is com.google.gson.JsonParseException, is IllegalStateException,
            is org.xmlpull.v1.XmlPullParserException -> BadResponse("not an IPTV response")
            is IOException -> Unreachable(e)
            else -> Other(e)
        }
    }
}
