package io.github.pdjm.pplayer.data.xtream

import io.github.pdjm.pplayer.data.Calls
import io.github.pdjm.pplayer.data.Http
import io.github.pdjm.pplayer.data.LoadError
import io.github.pdjm.pplayer.data.db.CategoryEntity
import io.github.pdjm.pplayer.data.db.ChannelEntity
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

/** Reads the channel list of a [XtreamAccount]. Blocking: call from a background dispatcher. */
class XtreamClient(private val client: OkHttpClient) {

    fun load(account: XtreamAccount, calls: Calls): Catalog {
        val info = checkAccount(account, calls)
        val categories = fetch(XtreamUrls.api(account, "get_live_categories"), calls) { XtreamParser.readCategories(it) }
        val channels = fetch(XtreamUrls.api(account, "get_live_streams"), calls) { XtreamParser.readLiveStreams(it) }
        if (channels.isEmpty()) throw LoadError.BadResponse("no live channels")
        return Catalog(withMissingCategories(categories, channels), channels, info.expiresAt)
    }

    /** Checks the account before anything is downloaded: clearer errors than a failing list. */
    private fun checkAccount(account: XtreamAccount, calls: Calls): XtreamParser.Account {
        val info = fetch(XtreamUrls.api(account), calls, XtreamParser::readAccount)
        if (!info.active) throw LoadError.InvalidCredentials()
        return info
    }

    private fun <T> fetch(url: String, calls: Calls, read: (java.io.Reader) -> T): T =
        Http.get(client, url, authFailureIsCredentials = true, calls = calls).use { response ->
            val body = response.body
            try {
                read(body.charStream())
            } catch (e: Exception) {
                throw LoadError.from(e)
            }
        }

    companion object {
        /** Channels filed under a category the provider did not list still need one to be shown. */
        fun withMissingCategories(categories: List<CategoryEntity>, channels: List<ChannelEntity>): List<CategoryEntity> {
            val known = categories.mapTo(HashSet()) { it.id }
            val missing = channels.asSequence().map { it.categoryId }.filter { it !in known }.distinct().toList()
            if (missing.isEmpty()) return categories
            return categories + missing.mapIndexed { i, id -> CategoryEntity(id, id, categories.size + i) }
        }
    }
}

/** Xtream Codes addresses. They embed the credentials: never logged. */
object XtreamUrls {
    fun api(account: XtreamAccount, action: String? = null): String =
        "${account.server}/player_api.php".toHttpUrl().newBuilder()
            .addQueryParameter("username", account.username)
            .addQueryParameter("password", account.password)
            .apply { if (action != null) addQueryParameter("action", action) }
            .build().toString()

    fun guide(account: XtreamAccount): String =
        "${account.server}/xmltv.php".toHttpUrl().newBuilder()
            .addQueryParameter("username", account.username)
            .addQueryParameter("password", account.password)
            .build().toString()

    /** `server/live/user/pass/123.ts` (or `.m3u8` for HLS). */
    fun stream(account: XtreamAccount, streamId: Long, extension: String): String =
        "${account.server}/".toHttpUrl().newBuilder()
            .addPathSegment("live")
            .addPathSegment(account.username)
            .addPathSegment(account.password)
            .addPathSegment("$streamId.$extension")
            .build().toString()
}
