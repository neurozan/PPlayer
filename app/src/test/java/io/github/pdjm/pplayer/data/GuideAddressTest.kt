package io.github.pdjm.pplayer.data

import io.github.pdjm.pplayer.data.epg.GuideRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GuideAddressTest {
    @Test
    fun `http and https addresses are kept as typed, query included`() {
        assertEquals("https://epg.example.com/guide.xml.gz?token=A%2Bb", GuideRepository.guideAddress(" https://epg.example.com/guide.xml.gz?token=A%2Bb "))
        assertEquals("http://10.0.0.2:8080/epg.xml", GuideRepository.guideAddress("http://10.0.0.2:8080/epg.xml"))
    }

    @Test
    fun `other schemes, fragments, spaces and missing hosts are refused`() {
        assertNull(GuideRepository.guideAddress("ftp://epg.example.com/guide.xml"))
        assertNull(GuideRepository.guideAddress("file:///sdcard/guide.xml"))
        assertNull(GuideRepository.guideAddress("https://epg.example.com/guide.xml#top"))
        assertNull(GuideRepository.guideAddress("https://epg.example.com/my guide.xml"))
        assertNull(GuideRepository.guideAddress("epg.example.com/guide.xml"))
        assertNull(GuideRepository.guideAddress(""))
    }
}
