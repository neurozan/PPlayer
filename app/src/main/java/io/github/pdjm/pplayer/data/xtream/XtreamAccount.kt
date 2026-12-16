package io.github.pdjm.pplayer.data.xtream

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** The Xtream Codes account: API, channel lists, guide and streams all come from the same server. */
data class XtreamAccount(val server: String, val username: String, val password: String) {
    /**
     * Same server and username (the password may differ): the same channels. Another provider
     * clears favourites and pinned categories, whose ids would name other channels.
     */
    fun sameProvider(other: XtreamAccount): Boolean = server == other.server && username == other.username

    companion object {
        /** [expiresAt] (end of the subscription, epoch seconds) is stored with the account, never apart from it. */
        fun toJson(account: XtreamAccount, expiresAt: Long? = null): String = JsonObject().apply {
            addProperty("server", account.server)
            addProperty("username", account.username)
            addProperty("password", account.password)
            expiresAt?.let { addProperty("expiresAt", it) }
        }.toString()

        /** The subscription end stored with the account; null when unlimited or not said. */
        fun expiresAtFromJson(json: String): Long? = runCatching {
            JsonParser.parseString(json).asJsonObject.get("expiresAt")?.takeIf { it.isJsonPrimitive }?.asLong
        }.getOrNull()

        fun fromJson(json: String): XtreamAccount? = runCatching {
            val o = JsonParser.parseString(json).asJsonObject
            XtreamAccount(o.get("server").asString, o.get("username").asString, o.get("password").asString)
        }.getOrNull()
    }
}

/** Validation of what the user typed on the setup screen. */
object AccountInput {
    enum class Problem { SERVER_EMPTY, SERVER, USERNAME, PASSWORD }

    /**
     * Server address as the provider gives it: `host:port`, `http://host:port/`, sometimes with
     * `player_api.php` or `get.php` pasted along. Returns `scheme://host:port` (plus a path prefix
     * when the panel lives in a sub-folder), or null when it is not an address.
     */
    fun normalizeServer(input: String): String? {
        var text = input.trim()
        if (text.isEmpty() || text.any { it.isWhitespace() || it.isISOControl() }) return null
        if (!text.contains("://")) text = "http://$text"
        val url = text.toHttpUrlOrNull() ?: return null
        if (url.host.isEmpty()) return null
        val segments = url.pathSegments.filter { it.isNotEmpty() }.toMutableList()
        if (segments.lastOrNull()?.endsWith(".php") == true) segments.removeAt(segments.lastIndex)
        val base = HttpUrl.Builder().scheme(url.scheme).host(url.host).port(url.port)
        segments.forEach { base.addPathSegment(it) }
        return base.build().toString().trimEnd('/')
    }

    /** Checked in this order; username and password are used exactly as typed. */
    fun parse(server: String, username: String, password: String): Result<XtreamAccount> {
        if (server.isBlank()) return Result.failure(InputError(Problem.SERVER_EMPTY))
        val normalized = normalizeServer(server) ?: return Result.failure(InputError(Problem.SERVER))
        // Spaces around the username are dropped: phone keyboards add one after a suggestion
        val user = username.trim()
        if (user.isEmpty() || user.any { it.isISOControl() }) return Result.failure(InputError(Problem.USERNAME))
        if (password.isEmpty() || password.any { it.isISOControl() }) return Result.failure(InputError(Problem.PASSWORD))
        return Result.success(XtreamAccount(normalized, user, password))
    }

    class InputError(val problem: Problem) : IllegalArgumentException(problem.name)
}
