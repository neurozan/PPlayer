package io.github.pdjm.livetv.data

import org.junit.Assert.assertEquals
import org.junit.Test

class NamesTest {
    @Test
    fun `search key is lower case without accents`() {
        assertEquals("sic noticias", Names.searchKey("SIC Notícias"))
        assertEquals("acores", Names.searchKey("  Açores "))
        assertEquals("rtp 1 hd", Names.searchKey("RTP 1 HD"))
        assertEquals("", Names.searchKey("   "))
    }

    @Test
    fun `match key drops country tags, quality tags and punctuation`() {
        assertEquals("rtp1", Names.matchKey("PT: RTP 1 HD"))
        assertEquals("rtp1", Names.matchKey("RTP1"))
        assertEquals("sic+1", Names.matchKey("SIC +1"))
        assertEquals("axnmovies", Names.matchKey("AXN | Movies"))
        assertEquals("", Names.matchKey("HD"))
    }
}
