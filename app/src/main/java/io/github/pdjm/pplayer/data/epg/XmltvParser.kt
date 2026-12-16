package io.github.pdjm.pplayer.data.epg

import io.github.pdjm.pplayer.data.LoadError
import org.xmlpull.v1.XmlPullParser
import java.io.Reader
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

/**
 * Streaming XMLTV reader (pull parser): guides reach hundreds of megabytes, so nothing is kept
 * but the current element.
 *
 * ```
 * <channel id="rtp1.pt"><display-name>RTP 1</display-name><icon src="https://…/rtp1.png"/></channel>
 * <programme start="20260101200000 +0000" stop="20260101210000 +0000" channel="rtp1.pt">
 *   <title>Telejornal</title>
 * </programme>
 * ```
 */
class XmltvParser(private val newParser: () -> XmlPullParser) {

    interface Handler {
        /** A `<channel>` and its logo (the first http(s) `<icon>`); return false to skip its programmes. */
        fun onChannel(id: String, displayNames: List<String>, icon: String?): Boolean

        fun onProgramme(channelId: String, start: Long, stop: Long, title: String)
    }

    /**
     * Reads the file; throws [LoadError.BadResponse] when it is not an XMLTV guide (root other
     * than `<tv>`, or an empty answer), e.g. an error page served with status 200.
     */
    fun parse(reader: Reader, handler: Handler) {
        val parser = newParser()
        parser.setInput(reader)
        val accepted = HashSet<String>()
        val refused = HashSet<String>()
        var rootSeen = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                if (!rootSeen) {
                    if (!parser.name.equals("tv", ignoreCase = true)) throw LoadError.BadResponse("not a guide")
                    rootSeen = true
                }
                when (parser.name) {
                    "channel" -> readChannel(parser, handler, accepted, refused)
                    "programme" -> readProgramme(parser, handler, accepted, refused)
                }
            }
            event = parser.next()
        }
        if (!rootSeen) throw LoadError.BadResponse("not a guide")
    }

    private fun readChannel(parser: XmlPullParser, handler: Handler, accepted: MutableSet<String>, refused: MutableSet<String>) {
        val id = parser.getAttributeValue(null, "id")?.trim()
        val names = ArrayList<String>(2)
        var icon: String? = null
        val depth = parser.depth
        while (!(parser.next() == XmlPullParser.END_TAG && parser.depth == depth)) {
            if (parser.eventType == XmlPullParser.END_DOCUMENT) return
            if (parser.eventType != XmlPullParser.START_TAG) continue
            when (parser.name) {
                "display-name" -> readText(parser).trim().takeIf { it.isNotEmpty() }?.let(names::add)
                "icon" -> if (icon == null) {
                    icon = parser.getAttributeValue(null, "src")?.trim()?.takeIf { it.startsWith("http", ignoreCase = true) }
                }
            }
        }
        if (id.isNullOrEmpty()) return
        if (handler.onChannel(id, names, icon)) accepted += id else refused += id
    }

    private fun readProgramme(parser: XmlPullParser, handler: Handler, accepted: MutableSet<String>, refused: MutableSet<String>) {
        val channel = parser.getAttributeValue(null, "channel")?.trim().orEmpty()
        // Read now (the parser moves on), converted only if the channel is kept
        val startText = parser.getAttributeValue(null, "start")
        val stopText = parser.getAttributeValue(null, "stop")
        // Programmes of a channel never declared (some guides omit <channel>): offered by id only
        val wanted = when (channel) {
            in accepted -> true
            in refused -> false
            else -> handler.onChannel(channel, emptyList(), null).also { if (it) accepted += channel else refused += channel }
        }
        var title: String? = null
        val depth = parser.depth
        while (!(parser.next() == XmlPullParser.END_TAG && parser.depth == depth)) {
            if (parser.eventType == XmlPullParser.END_DOCUMENT) return
            if (wanted && title == null && parser.eventType == XmlPullParser.START_TAG &&
                parser.depth == depth + 1 && parser.name == "title"
            ) {
                title = readText(parser).trim()
            }
        }
        if (!wanted) return
        val start = parseTime(startText) ?: return
        val stop = parseTime(stopText) ?: return
        if (stop <= start) return
        handler.onProgramme(channel, start, stop, title?.takeIf { it.isNotEmpty() } ?: return)
    }

    /** Text of the current element; leaves the parser on its END_TAG. */
    private fun readText(parser: XmlPullParser): String {
        val text = StringBuilder()
        val depth = parser.depth
        while (!(parser.next() == XmlPullParser.END_TAG && parser.depth == depth)) {
            when (parser.eventType) {
                XmlPullParser.TEXT -> text.append(parser.text)
                XmlPullParser.END_DOCUMENT -> return text.toString()
            }
        }
        return text.toString()
    }

    companion object {
        /** Strict: an impossible date (31 February) is rejected, not moved to another day. */
        private val BASIC = DateTimeFormatter.ofPattern("uuuuMMddHHmmss").withResolverStyle(ResolverStyle.STRICT)
        private val OFFSET = Regex("""^([+-])(\d{2}):?(\d{2})""")

        /**
         * XMLTV time: `20260101200000 +0100` (offset optional, UTC then). Shorter forms
         * (`202601012000`) are padded. Epoch seconds, or null when unreadable.
         */
        fun parseTime(value: String?): Long? {
            val text = value?.trim() ?: return null
            if (text.length < 12) return null
            val digits = text.takeWhile { it.isDigit() }
            if (digits.length < 12) return null
            val local = runCatching { LocalDateTime.parse(digits.take(14).padEnd(14, '0'), BASIC) }.getOrNull() ?: return null
            val rest = text.substring(digits.length).trim()
            val offset = parseOffset(rest) ?: return null
            return local.toEpochSecond(offset)
        }

        private fun parseOffset(text: String): ZoneOffset? {
            if (text.isEmpty() || text.equals("Z", ignoreCase = true) || text.equals("UTC", ignoreCase = true) || text.equals("GMT", ignoreCase = true)) {
                return ZoneOffset.UTC
            }
            val match = OFFSET.find(text) ?: return null
            val sign = if (match.groupValues[1] == "-") -1 else 1
            val hours = match.groupValues[2].toInt()
            val minutes = match.groupValues[3].toInt()
            return runCatching { ZoneOffset.ofHoursMinutes(sign * hours, sign * minutes) }.getOrNull()
        }
    }
}
