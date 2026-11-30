package io.github.pdjm.livetv.data

import io.github.pdjm.livetv.data.epg.GuideMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideMatcherTest {
    private val channels = listOf(
        GuideMatcher.Channel(1, "PT: RTP 1 HD", "RTP1.pt"),
        GuideMatcher.Channel(2, "SIC Notícias", null),
        GuideMatcher.Channel(3, "TVI", "missing.id"),
        GuideMatcher.Channel(4, "Canal Ambíguo", null),
        GuideMatcher.Channel(5, "Unrelated", null),
    )

    @Test
    fun `exact ids first, then unambiguous names`() {
        val m = GuideMatcher(channels)
        assertTrue(m.offer("rtp1.pt", listOf("Something else")))
        assertTrue(m.offer("sicnoticias.pt", listOf("SIC Noticias")))
        assertTrue(m.offer("tvi.pt", listOf("TVI HD")))
        m.offer("amb1", listOf("Canal Ambiguo"))
        m.offer("amb2", listOf("CANAL AMBIGUO"))
        assertFalse(m.offer("nobody", listOf("Nothing")))
        val result = m.result()
        assertEquals("rtp1.pt", result[1L])
        assertEquals("sicnoticias.pt", result[2L])
        assertEquals("tvi.pt", result[3L])
        assertFalse(4L in result)
        assertFalse(5L in result)
    }

    @Test
    fun `exact id wins over a name match`() {
        val m = GuideMatcher(listOf(GuideMatcher.Channel(1, "RTP 1", "rtp1.official")))
        m.offer("rtp1.other", listOf("RTP 1"))
        m.offer("rtp1.official", listOf("RTP 1 (official)"))
        assertEquals(mapOf(1L to "rtp1.official"), m.result())
    }

    @Test
    fun `name keys`() {
        assertEquals("rtp1", Names.matchKey("PT: RTP 1 HD"))
        assertEquals("rtp1", Names.matchKey("RTP1"))
        assertEquals("bbcone", Names.matchKey("|UK| BBC One FHD"))
        assertEquals("sicnoticias", Names.matchKey("SIC - Notícias"))
        assertEquals("tf1", Names.matchKey("FR | TF1 4K"))
        // A time-shifted channel is not channel 11
        assertEquals("sic+1", Names.matchKey("SIC +1 HD"))
        assertEquals("sic+1", Names.matchKey("SIC+1"))
        assertEquals("rtp11", Names.matchKey("RTP 11"))
        assertEquals("canalplus", Names.matchKey("Canal + plus"))
        assertEquals("canal1", Names.matchKey("Canal 1 [Backup]"))
        // Three letters without brackets are a channel's name, not a country
        assertEquals("axnmovies", Names.matchKey("AXN | Movies"))
        assertEquals("tvireality", Names.matchKey("TVI: Reality"))
        assertEquals("cafe", Names.searchKey("  Café "))
    }
}
