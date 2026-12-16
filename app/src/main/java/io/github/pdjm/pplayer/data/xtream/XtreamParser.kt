package io.github.pdjm.pplayer.data.xtream

import com.google.gson.Strictness
import io.github.pdjm.pplayer.data.LoadError
import io.github.pdjm.pplayer.data.Names
import io.github.pdjm.pplayer.data.db.CategoryEntity
import io.github.pdjm.pplayer.data.db.ChannelEntity
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.Reader

/**
 * Streaming readers for the Xtream Codes API answers. Panels disagree on types (ids as numbers or
 * strings, `null`, booleans): every scalar is read loosely as text. Lists are read item by item,
 * never as a whole document, so large accounts stay cheap in memory.
 */
object XtreamParser {
    private val TITLE_ROW = Regex("""#{3,}.*#{3,}""")

    /**
     * [expiresAt]: end of the subscription in epoch seconds, null when unlimited or not given.
     */
    data class Account(
        val authenticated: Boolean,
        val status: String?,
        val expiresAt: Long?,
    ) {
        /** Accepted and active (a status the panel leaves out counts as active). */
        val active: Boolean
            get() = authenticated && status.let { it.isNullOrBlank() || it.trim().equals("active", ignoreCase = true) }
    }

    /** `player_api.php` without action: `{"user_info": {...}, "server_info": {...}}`. */
    fun readAccount(reader: Reader): Account {
        val json = JsonReader(reader).apply { setStrictness(Strictness.LENIENT) }
        if (json.peek() != JsonToken.BEGIN_OBJECT) throw LoadError.BadResponse("not an account")
        var account: Account? = null
        json.beginObject()
        while (json.hasNext()) {
            if (json.nextName() == "user_info" && json.peek() == JsonToken.BEGIN_OBJECT) {
                val fields = readFlatObject(json)
                account = Account(
                    authenticated = fields["auth"].let { it == "1" || it == "true" },
                    status = fields["status"],
                    expiresAt = fields["exp_date"]?.toLongOrNull()?.takeIf { it > 0 },
                )
            } else {
                json.skipValue()
            }
        }
        json.endObject()
        return account ?: throw LoadError.BadResponse("not an account")
    }

    /** `action=get_live_categories`: `[{"category_id": "1", "category_name": "News"}, ...]`. */
    fun readCategories(reader: Reader): List<CategoryEntity> {
        val result = ArrayList<CategoryEntity>()
        val seen = HashSet<String>()
        forEachObject(reader) { fields ->
            val id = fields["category_id"]?.trim() ?: return@forEachObject
            if (!seen.add(id)) return@forEachObject
            val name = fields["category_name"]?.trim().orEmpty().ifEmpty { id }
            result += CategoryEntity(id, name, result.size)
        }
        return result
    }

    /** `action=get_live_streams`: one object per channel. */
    fun readLiveStreams(reader: Reader): List<ChannelEntity> {
        val result = ArrayList<ChannelEntity>()
        val seen = HashSet<Long>()
        forEachObject(reader) { fields ->
            // Some panels mix films into the live list: only live entries are kept
            val type = fields["stream_type"]
            if (type != null && type != "live" && type != "created_live" && type != "radio_streams") return@forEachObject
            val id = fields["stream_id"]?.toLongOrNull() ?: return@forEachObject
            // A nameless entry is dropped before it claims its stream id
            val name = fields["name"]?.trim().orEmpty()
            if (name.isEmpty()) return@forEachObject
            // A title row at the top of a category (`##### VODAFONE #####`) is not a channel
            if (TITLE_ROW.matches(name)) return@forEachObject
            if (!seen.add(id)) return@forEachObject
            result += ChannelEntity(
                id = id,
                name = name,
                logo = fields["stream_icon"]?.trim()?.takeIf { it.startsWith("http", ignoreCase = true) },
                categoryId = fields["category_id"]?.trim() ?: UNCATEGORIZED_ID,
                epgId = fields["epg_channel_id"]?.trim()?.takeIf { it.isNotEmpty() },
                guideId = null,
                position = result.size,
                searchName = Names.searchKey(name),
                number = fields["num"]?.trim()?.removeSuffix(".0")?.toIntOrNull()?.takeIf { it > 0 },
            )
        }
        return result
    }

    /**
     * Calls [block] for each object of a top-level array. Some panels answer an object (`{}`)
     * instead of an empty array: nothing then.
     */
    private fun forEachObject(reader: Reader, block: (Map<String, String>) -> Unit) {
        val json = JsonReader(reader).apply { setStrictness(Strictness.LENIENT) }
        when (json.peek()) {
            JsonToken.BEGIN_ARRAY -> Unit
            JsonToken.BEGIN_OBJECT -> return
            else -> throw LoadError.BadResponse("not a list")
        }
        json.beginArray()
        while (json.hasNext()) {
            if (json.peek() == JsonToken.BEGIN_OBJECT) block(readFlatObject(json)) else json.skipValue()
        }
        json.endArray()
    }

    /** Scalars of one object as text; nested values are skipped. */
    private fun readFlatObject(json: JsonReader): Map<String, String> {
        val fields = HashMap<String, String>(16)
        json.beginObject()
        while (json.hasNext()) {
            val name = json.nextName()
            when (json.peek()) {
                JsonToken.STRING, JsonToken.NUMBER -> fields[name] = json.nextString()
                JsonToken.BOOLEAN -> fields[name] = json.nextBoolean().toString()
                else -> json.skipValue()
            }
        }
        json.endObject()
        return fields
    }
}
