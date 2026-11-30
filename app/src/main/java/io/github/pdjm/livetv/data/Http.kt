package io.github.pdjm.livetv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Network calls of one blocking job, so a cancelled coroutine can stop them: OkHttp's blocking
 * reads do not notice coroutine cancellation, [cancelAll] makes them fail at once.
 */
class Calls {
    private val active = ArrayList<Call>()
    private var cancelled = false

    @Synchronized
    fun track(call: Call) {
        if (cancelled) call.cancel() else active += call
    }

    @Synchronized
    fun cancelAll() {
        cancelled = true
        active.forEach { it.cancel() }
        active.clear()
    }
}

object Http {
    /**
     * Same User-Agent as the player (LivePlayer): many IPTV panels reject unknown clients, and the
     * API, the guide and the stream must look like the same client.
     */
    const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    /**
     * OkHttp defaults otherwise: redirects are followed (plain http providers keep working, and
     * http to https too), a failed connection is retried, no overall call timeout (downloads are
     * large and are stopped through [Calls]). One exception: a request that started on https is
     * never continued over http, since Xtream addresses carry the credentials.
     */
    fun client(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("User-Agent", USER_AGENT).build())
        }
        .addNetworkInterceptor { chain ->
            if (chain.call().request().url.isHttps && !chain.request().url.isHttps) {
                throw IOException("Redirect from https to http refused")
            }
            chain.proceed(chain.request())
        }
        .build()

    /**
     * GET that fails with a [LoadError] on any HTTP error. 401/403 on an API call mean refused
     * credentials ([authFailureIsCredentials]); on a guide they are plain HTTP errors.
     */
    fun get(client: OkHttpClient, url: String, authFailureIsCredentials: Boolean = false, calls: Calls? = null): Response {
        val call = client.newCall(Request.Builder().url(url).build())
        calls?.track(call)
        val response = try {
            call.execute()
        } catch (e: Exception) {
            throw LoadError.from(e)
        }
        if (!response.isSuccessful) {
            val code = response.code
            response.close()
            if (authFailureIsCredentials && (code == 401 || code == 403)) throw LoadError.InvalidCredentials()
            throw LoadError.BadResponse("HTTP $code")
        }
        return response
    }

    /**
     * Runs blocking network work on the IO threads; cancelling the calling coroutine cancels its
     * [Calls] (a download stops within moments) and the caller gets a CancellationException,
     * not the network error the cancelled call produces.
     */
    suspend fun <T> cancellable(block: (Calls) -> T): T = coroutineScope {
        val calls = Calls()
        val watcher = launch {
            try {
                awaitCancellation()
            } finally {
                calls.cancelAll()
            }
        }
        try {
            withContext(Dispatchers.IO) { block(calls) }
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            throw e
        } finally {
            watcher.cancel()
        }
    }
}
