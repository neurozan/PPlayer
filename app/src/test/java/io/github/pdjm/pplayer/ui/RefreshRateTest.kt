package io.github.pdjm.pplayer.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RefreshRateTest {
    private val hd60 = ScreenMode(1, 1920, 1080, 60f)
    private val hd50 = ScreenMode(2, 1920, 1080, 50f)
    private val hd24 = ScreenMode(3, 1920, 1080, 24f)
    private val hd25 = ScreenMode(4, 1920, 1080, 25f)
    private val uhd50 = ScreenMode(5, 3840, 2160, 50f)
    private val hd5994 = ScreenMode(6, 1920, 1080, 59.94f)
    private val modes = listOf(hd60, hd50, hd24, hd25, uhd50, hd5994)

    @Test
    fun `european channels go to 50 Hz, not 25, at the same resolution`() {
        assertEquals(hd50, modeFor(25f, hd60, modes))
        assertEquals(hd50, modeFor(50f, hd60, modes))
    }

    @Test
    fun `a mode that already fits is kept`() {
        assertNull(modeFor(25f, hd50, modes))
        assertNull(modeFor(30f, hd60, modes))
        // 0.1 % off: not worth a switch
        assertNull(modeFor(29.97f, hd60, modes))
    }

    @Test
    fun `films and american channels`() {
        assertEquals(hd24, modeFor(24f, hd50, modes))
        assertEquals(hd5994, modeFor(59.94f, hd50, modes))
        assertEquals(hd60, modeFor(60f, hd50, modes))
    }

    @Test
    fun `nothing fits, or the rate is unknown`() {
        assertNull(modeFor(25f, hd60, listOf(hd60, uhd50)))
        assertNull(modeFor(0f, hd60, modes))
    }
}
