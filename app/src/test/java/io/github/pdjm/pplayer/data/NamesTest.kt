package io.github.pdjm.pplayer.data

import org.junit.Assert.assertEquals
import org.junit.Test

class NamesTest {
    @Test
    fun `search key is lower case without accents`() {
        assertEquals("sic noticias", Names.searchKey("SIC Notícias"))
        assertEquals("acores", Names.searchKey("  Açores "))
        assertEquals("rtp 1 hd", Names.searchKey("RTP 1 HD"))
        assertEquals("", Names.searchKey("   "))
        assertEquals("cafe", Names.searchKey("  Café "))
    }

    @Test
    fun `match key drops country tags, quality tags and punctuation`() {
        assertEquals("rtp1", Names.matchKey("PT: RTP 1 HD"))
        assertEquals("rtp1", Names.matchKey("RTP1"))
        assertEquals("bbcone", Names.matchKey("|UK| BBC One FHD"))
        assertEquals("sicnoticias", Names.matchKey("SIC - Notícias"))
        assertEquals("tf1", Names.matchKey("FR | TF1 4K"))
        assertEquals("canal1", Names.matchKey("Canal 1 [Backup]"))
        assertEquals("canalplus", Names.matchKey("Canal + plus"))
        // A time-shifted channel is not channel 11
        assertEquals("sic+1", Names.matchKey("SIC +1"))
        assertEquals("sic+1", Names.matchKey("SIC+1 HD"))
        assertEquals("rtp11", Names.matchKey("RTP 11"))
        // Three letters without brackets are a channel's name, not a country
        assertEquals("axnmovies", Names.matchKey("AXN | Movies"))
        assertEquals("tvireality", Names.matchKey("TVI: Reality"))
        assertEquals("", Names.matchKey("HD"))
    }
}
