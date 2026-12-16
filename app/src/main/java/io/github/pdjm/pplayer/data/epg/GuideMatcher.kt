package io.github.pdjm.pplayer.data.epg

import io.github.pdjm.pplayer.data.Names

/**
 * Pairs the provider's channels with the channels of an XMLTV guide.
 *
 * 1. Same guide id (`tvg-id` / `epg_channel_id` equal to the XMLTV `<channel id>`, any case).
 * 2. Otherwise the same name once normalized ([Names.matchKey]): `PT: RTP 1 HD` and `RTP1`.
 *    A name shared by several guide channels is ambiguous and paired with none of them.
 */
class GuideMatcher(channels: Collection<Channel>) {
    data class Channel(val id: Long, val name: String, val epgId: String?)

    private val byEpgId = HashMap<String, MutableList<Long>>()
    private val byName = HashMap<String, MutableList<Long>>()

    /** Channel id → guide channel id, filled as guide channels are offered. */
    private val exact = HashMap<Long, String>()
    private val ambiguousNames = HashSet<String>()
    private val nameOwner = HashMap<String, String>()

    init {
        for (c in channels) {
            c.epgId?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.let { byEpgId.getOrPut(it) { ArrayList(1) } += c.id }
            Names.matchKey(c.name).takeIf { it.isNotEmpty() }?.let { byName.getOrPut(it) { ArrayList(1) } += c.id }
        }
    }

    /**
     * Offers one guide channel. Returns true when at least one provider channel may use its
     * programmes (the parser keeps only those).
     */
    fun offer(guideId: String, displayNames: Collection<String>): Boolean {
        var used = false
        byEpgId[guideId.trim().lowercase()]?.forEach { channelId ->
            exact.putIfAbsent(channelId, guideId)
            used = true
        }
        for (key in displayNames.map(Names::matchKey).filter { it.isNotEmpty() }.toSet()) {
            val owner = nameOwner[key]
            if (owner != null && owner != guideId) {
                ambiguousNames += key
                continue
            }
            nameOwner[key] = guideId
            if (byName.containsKey(key)) used = true
        }
        return used
    }

    /** Final pairing: exact ids first, then unambiguous names. */
    fun result(): Map<Long, String> {
        val byNameMatch = HashMap<Long, String>()
        for ((key, guideId) in nameOwner) {
            if (key in ambiguousNames) continue
            byName[key]?.forEach { channelId -> if (channelId !in exact) byNameMatch.putIfAbsent(channelId, guideId) }
        }
        return exact + byNameMatch
    }
}
