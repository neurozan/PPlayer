package io.github.pdjm.pplayer.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FrameRateMeterTest {
    private fun measure(gapsUs: List<Long>): Float? {
        val meter = FrameRateMeter()
        var t = 1_000_000L
        var rate: Float? = meter.onFrame(t)
        for (gap in gapsUs) {
            t += gap
            rate = meter.onFrame(t)
        }
        return rate
    }

    @Test
    fun `steady frames give their standard rate`() {
        assertEquals(25f, measure(List(30) { 40_000L }))
        assertEquals(50f, measure(List(30) { 20_000L }))
        assertEquals(29.97f, measure(List(30) { 33_367L }))
    }

    @Test
    fun `dropped frames and jumps do not change it`() {
        // Every fifth frame dropped (a gap twice as long), and a jump in the stream
        val gaps = List(40) { if (it % 5 == 0) 80_000L else 40_000L }.toMutableList().apply { add(10, 5_000_000L) }
        assertEquals(25f, measure(gaps))
    }

    @Test
    fun `unknown until enough frames, and for unusual rates`() {
        assertNull(measure(List(10) { 40_000L }))
        assertNull(measure(List(30) { 45_000L }))
    }

    @Test
    fun `a new stream measures again`() {
        val meter = FrameRateMeter()
        var t = 0L
        repeat(31) { meter.onFrame(t); t += 40_000L }
        meter.reset()
        repeat(31) { meter.onFrame(t); t += 20_000L }
        assertEquals(50f, meter.onFrame(t))
    }
}
