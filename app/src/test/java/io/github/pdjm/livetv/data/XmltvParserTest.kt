package io.github.pdjm.livetv.data

import io.github.pdjm.livetv.data.epg.XmltvParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.kxml2.io.KXmlParser
import java.io.StringReader

class XmltvParserTest {
    private data class Prog(val channel: String, val start: Long, val stop: Long, val title: String)

    private fun parse(
        xml: String,
        relaxed: Boolean = false,
        wanted: (String, List<String>) -> Boolean = { _, _ -> true },
    ): Pair<List<Pair<String, List<String>>>, List<Prog>> {
        val channels = ArrayList<Pair<String, List<String>>>()
        val programmes = ArrayList<Prog>()
        XmltvParser { KXmlParser().apply { if (relaxed) setFeature("http://xmlpull.org/v1/doc/features.html#relaxed", true) } }.parse(StringReader(xml), object : XmltvParser.Handler {
            override fun onChannel(id: String, displayNames: List<String>): Boolean {
                channels += id to displayNames
                return wanted(id, displayNames)
            }

            override fun onProgramme(channelId: String, start: Long, stop: Long, title: String) {
                programmes += Prog(channelId, start, stop, title)
            }
        })
        return channels to programmes
    }

    private val sample = """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE tv SYSTEM "xmltv.dtd">
<tv generator-info-name="test">
  <channel id="rtp1.pt"><display-name lang="pt">RTP 1</display-name><display-name>RTP1 HD</display-name><icon src="x"/></channel>
  <channel id="other.fr"><display-name>Other</display-name></channel>
  <programme start="20260101200000 +0000" stop="20260101210000 +0000" channel="rtp1.pt">
    <title lang="pt">Telejornal</title><title lang="en">News</title>
    <desc>Notícias &amp; mais</desc>
    <category>News</category>
  </programme>
  <programme start="20260101210000 +0100" stop="20260101220000 +0100" channel="other.fr"><title>Film</title></programme>
  <programme start="20260101220000" stop="20260101230000" channel="undeclared"><title>Late</title></programme>
  <programme start="bad" stop="20260101230000" channel="rtp1.pt"><title>Broken</title></programme>
</tv>"""

    @Test
    fun `reads channels and programmes`() {
        val (channels, programmes) = parse(sample)
        assertEquals("rtp1.pt" to listOf("RTP 1", "RTP1 HD"), channels[0])
        assertEquals(listOf("Telejornal", "Film", "Late"), programmes.map { it.title })
        val first = programmes[0]
        assertEquals(1767297600L, first.start)
        assertEquals(1767301200L, first.stop)
        // +0100: one hour earlier in UTC
        assertEquals(1767297600L, programmes[1].start)
        // Undeclared channel offered by id
        assertEquals("undeclared" to emptyList<String>(), channels.last())
    }

    @Test
    fun `programmes of refused channels are skipped`() {
        val (_, programmes) = parse(sample) { id, _ -> id == "other.fr" }
        assertEquals(listOf("Film"), programmes.map { it.title })
    }

    @Test
    fun `times`() {
        assertEquals(1767297600L, XmltvParser.parseTime("20260101200000 +0000"))
        assertEquals(1767297600L, XmltvParser.parseTime("20260101200000"))
        assertEquals(1767297600L, XmltvParser.parseTime("202601012000 Z"))
        assertEquals(1767297600L - 5400, XmltvParser.parseTime("20260101200000 +01:30"))
        assertEquals(1767297600L + 18000, XmltvParser.parseTime("20260101200000 -0500"))
        assertNull(XmltvParser.parseTime("2026"))
        assertNull(XmltvParser.parseTime(null))
        assertNull(XmltvParser.parseTime("20261301200000 +0000"))
    }

    @Test
    fun `invalid calendar dates are rejected`() {
        assertNull(XmltvParser.parseTime("20260231200000 +0000"))
        assertNull(XmltvParser.parseTime("20260229200000 +0000"))
        assertEquals(1709236800L, XmltvParser.parseTime("20240229200000 +0000"))
    }

    @Test(expected = LoadError.BadResponse::class)
    fun `an error page is not a guide`() {
        parse("<html><body>Service unavailable</body></html>")
    }

    @Test
    fun `a guide cut short is refused`() {
        val cut = sample.substringBefore("<programme start=\"bad\"")
        // A server script that stops half way, with its error message after the cut
        val failed = cut + "<br />\nFatal error: Maximum execution time exceeded"
        for (xml in listOf(cut, failed)) {
            for (relaxed in listOf(false, true)) {
                val error = runCatching { parse(xml, relaxed) }.exceptionOrNull()
                assertTrue(error != null && LoadError.from(error) is LoadError.BadResponse)
            }
        }
    }

    @Test
    fun `the relaxed parser reads a complete guide`() {
        assertEquals(parse(sample).second, parse(sample, relaxed = true).second)
    }
}
