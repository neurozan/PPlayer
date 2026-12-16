package io.github.pdjm.pplayer.data.epg

import android.util.Xml
import androidx.room.withTransaction
import io.github.pdjm.pplayer.data.db.AppDatabase
import io.github.pdjm.pplayer.data.Settings
import io.github.pdjm.pplayer.data.db.ProgramEntity
import io.github.pdjm.pplayer.data.Http
import io.github.pdjm.pplayer.data.LoadError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.util.zip.GZIPInputStream

/** Programme guide: download, parse and store the programmes of the provider's channels only. */
class GuideRepository(
    private val db: AppDatabase,
    private val client: OkHttpClient,
) {
    sealed interface SyncState {
        data object Idle : SyncState
        data class Running(val programmes: Int) : SyncState
        data class Failed(val error: LoadError) : SyncState
    }

    private val _state = MutableStateFlow<SyncState>(SyncState.Idle)
    val state: StateFlow<SyncState> = _state.asStateFlow()

    /** Emits whenever the stored programmes change, for whatever shows them (Room tells). */
    val changes: Flow<Unit> = db.programs().changes().map { }

    /**
     * Programmes overlapping [from, to) for these guide channels, with the user's correction
     * [shiftSeconds] applied. Stored times are the guide's own: changing the correction only
     * changes what is shown, nothing is downloaded again.
     */
    suspend fun programmes(guideIds: Collection<String>, from: Long, to: Long, shiftSeconds: Long): Map<String, List<ProgramEntity>> {
        if (guideIds.isEmpty()) return emptyMap()
        val result = HashMap<String, MutableList<ProgramEntity>>()
        // SQLite limits bound parameters (999 on older Android)
        for (chunk in guideIds.distinct().chunked(500)) {
            for (p in db.programs().between(chunk, from - shiftSeconds, to - shiftSeconds)) {
                result.getOrPut(p.guideId) { ArrayList() } += p.copy(start = p.start + shiftSeconds, stop = p.stop + shiftSeconds)
            }
        }
        return result
    }

    /**
     * Downloads the guide at [url] and replaces the stored programmes (times as the guide gives
     * them; the correction is applied when reading, [programmes]). Only the programmes of guide
     * channels paired with a channel of the list are kept, read into memory first: the guide on
     * screen stays until the new one is complete. Blocking I/O: call from Dispatchers.IO.
     */
    suspend fun sync(url: String) {
        _state.value = SyncState.Running(0)
        try {
            store(url, System.currentTimeMillis() / 1000)
            _state.value = SyncState.Idle
        } catch (e: CancellationException) {
            _state.value = SyncState.Idle
            throw e
        } catch (e: Exception) {
            val error = LoadError.from(e)
            _state.value = SyncState.Failed(error)
            throw error
        }
    }

    private suspend fun store(url: String, now: Long) {
        val matcher = GuideMatcher(db.channels().matchInfo().map { GuideMatcher.Channel(it.id, it.name, it.epgId) })
        // Widened by the largest correction, so that any correction finds its programmes
        val maxShift = Settings.MAX_SHIFT_MINUTES * 60L
        val windowStart = now - KEEP_PAST_SECONDS - maxShift
        val windowEnd = now + KEEP_FUTURE_SECONDS + maxShift
        val read = ArrayList<ProgramEntity>()
        // Logos of the guide channels some channel may use
        val logos = HashMap<String, String>()
        val handler = object : XmltvParser.Handler {
            override fun onChannel(id: String, displayNames: List<String>, icon: String?): Boolean =
                matcher.offer(id, displayNames).also { used -> if (used && icon != null) logos[id] = icon }

            override fun onProgramme(channelId: String, start: Long, stop: Long, title: String) {
                if (stop <= windowStart || start >= windowEnd) return
                // Held in memory until the end: a guide beyond it is refused, the stored one stays
                if (read.size >= MAX_PROGRAMMES) throw LoadError.BadResponse("guide too large")
                read += ProgramEntity(guideId = channelId, start = start, stop = stop, title = title)
                if (read.size % 1_000 == 0) _state.value = SyncState.Running(read.size)
            }
        }
        Http.cancellable { calls ->
            Http.get(client, url, calls = calls).use { response ->
                val xml = decompressIfNeeded(response.body.byteStream())
                XmltvParser(::newPullParser).parse(InputStreamReader(xml, Charsets.UTF_8), handler)
            }
        }
        // Every guide channel is known now: a name shared by several pairs with none
        val pairing = matcher.result()
        val paired = pairing.values.toSet()
        val programmes = read.filter { it.guideId in paired }
        if (programmes.isEmpty()) throw LoadError.BadResponse("no programme for the channels of the list")
        db.withTransaction {
            val channels = db.channels()
            channels.clearPairing()
            for ((channelId, guideId) in pairing) channels.setPairing(channelId, guideId, logos[guideId])
            db.programs().deleteAll()
            db.programs().insertAll(programmes)
        }
    }

    suspend fun clear() {
        db.withTransaction {
            db.programs().deleteAll()
            db.channels().clearPairing()
        }
    }

    companion object {
        /** Kept before now: the programme on air started up to a few hours ago */
        const val KEEP_PAST_SECONDS = 6L * 3600
        /**
         * Kept ahead: a day. Only now and next are shown and the guide is downloaded every 12 h;
         * a day without downloads leaves the rows empty until the next one.
         */
        const val KEEP_FUTURE_SECONDS = 24L * 3600
        /** Programmes kept at most (about 60 MB in memory while reading): a larger guide is refused */
        const val MAX_PROGRAMMES = 300_000

        /**
         * An own guide address as typed, or null when unusable: http(s) only, with a host, no
         * control characters and no fragment. The query (tokens) is kept as it is.
         */
        fun guideAddress(text: String): String? {
            val trimmed = text.trim()
            if (trimmed.any { it.isISOControl() || it.isWhitespace() } || '#' in trimmed) return null
            val url = trimmed.toHttpUrlOrNull() ?: return null
            return trimmed.takeIf { url.host.isNotEmpty() }
        }

        /** Guides are often gzip-compressed files (`.xml.gz`) served without Content-Encoding. */
        fun decompressIfNeeded(input: InputStream): InputStream {
            val buffered = BufferedInputStream(input, 64 * 1024)
            buffered.mark(2)
            val b1 = buffered.read()
            val b2 = buffered.read()
            buffered.reset()
            return if (b1 == 0x1f && b2 == 0x8b) GZIPInputStream(buffered, 64 * 1024) else buffered
        }

        private fun newPullParser(): XmlPullParser = Xml.newPullParser().apply {
            runCatching { setFeature("http://xmlpull.org/v1/doc/features.html#relaxed", true) }
        }
    }
}
