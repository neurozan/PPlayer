package io.github.pdjm.pplayer.data

import io.github.pdjm.pplayer.data.xtream.XtreamClient
import io.github.pdjm.pplayer.data.xtream.UNCATEGORIZED_ID
import io.github.pdjm.pplayer.data.xtream.XtreamParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringReader

class XtreamParserTest {
    @Test
    fun `account accepts loose types`() {
        val a = XtreamParser.readAccount(StringReader("""{"user_info":{"auth":1,"status":"Active","exp_date":"1767225600","max_connections":"2"},"server_info":{"url":"x"}}"""))
        assertTrue(a.authenticated)
        assertEquals("Active", a.status)
        assertEquals(1767225600L, a.expiresAt)
        val refused = XtreamParser.readAccount(StringReader("""{"user_info":{"auth":0}}"""))
        assertFalse(refused.authenticated)
        val nulls = XtreamParser.readAccount(StringReader("""{"user_info":{"auth":"1","exp_date":null}}"""))
        assertTrue(nulls.authenticated)
        assertNull(nulls.status)
        assertNull(nulls.expiresAt)
        // Panels write 0 for an unlimited account
        assertNull(XtreamParser.readAccount(StringReader("""{"user_info":{"auth":1,"exp_date":"0"}}""")).expiresAt)
    }

    @Test
    fun `account status`() {
        assertTrue(XtreamParser.readAccount(StringReader("""{"user_info":{"auth":1,"status":"Active"}}""")).active)
        assertTrue(XtreamParser.readAccount(StringReader("""{"user_info":{"auth":1}}""")).active)
        assertFalse(XtreamParser.readAccount(StringReader("""{"user_info":{"auth":1,"status":"Expired"}}""")).active)
        assertFalse(XtreamParser.readAccount(StringReader("""{"user_info":{"auth":0}}""")).active)
    }

    @Test(expected = LoadError.BadResponse::class)
    fun `html page is not an account`() {
        XtreamParser.readAccount(StringReader("[]"))
    }

    @Test
    fun `categories keep order and skip duplicates`() {
        val list = XtreamParser.readCategories(StringReader("""[{"category_id":"3","category_name":"News"},{"category_id":7,"category_name":" Sport "},{"category_id":"3","category_name":"Dup"},{"category_name":"no id"}]"""))
        assertEquals(listOf("3" to "News", "7" to "Sport"), list.map { it.id to it.name })
        assertEquals(listOf(0, 1), list.map { it.position })
    }

    @Test
    fun `streams are read loosely and films are dropped`() {
        val json = """[
          {"num":1,"name":"RTP 1","stream_type":"live","stream_id":"101","stream_icon":"http://logo/1.png","epg_channel_id":"rtp1.pt","category_id":"3","extra":{"nested":[1,2]}},
          {"num":2,"name":"Film","stream_type":"movie","stream_id":102,"category_id":"3"},
          {"num":3,"name":"SIC","stream_id":103,"stream_icon":"","epg_channel_id":null,"category_id":null,"tv_archive":true},
          {"num":4,"name":"Dup","stream_type":"live","stream_id":101},
          {"num":5,"name":"","stream_id":104}
        ]"""
        val channels = XtreamParser.readLiveStreams(StringReader(json))
        assertEquals(listOf(101L, 103L), channels.map { it.id })
        val rtp = channels[0]
        assertEquals("http://logo/1.png", rtp.logo)
        assertEquals("rtp1.pt", rtp.epgId)
        assertEquals("3", rtp.categoryId)
        assertEquals(1, rtp.number)
        val sic = channels[1]
        assertEquals(3, sic.number)
        assertNull(sic.logo)
        assertNull(sic.epgId)
        assertEquals(UNCATEGORIZED_ID, sic.categoryId)
    }

    @Test
    fun `a nameless entry does not take the stream id of a later one`() {
        val json = """[{"name":"","stream_id":105},{"name":"Later","stream_id":105}]"""
        assertEquals(listOf("Later"), XtreamParser.readLiveStreams(StringReader(json)).map { it.name })
    }

    @Test
    fun `an object instead of a list means no channel`() {
        assertTrue(XtreamParser.readLiveStreams(StringReader("{}")).isEmpty())
    }

    @Test
    fun `channels in unknown categories get one`() {
        val cats = XtreamParser.readCategories(StringReader("""[{"category_id":"1","category_name":"A"}]"""))
        val channels = XtreamParser.readLiveStreams(StringReader("""[{"name":"x","stream_id":1,"category_id":"1"},{"name":"y","stream_id":2,"category_id":"9"}]"""))
        assertEquals(listOf("1", "9"), XtreamClient.withMissingCategories(cats, channels).map { it.id })
    }

    @Test
    fun `title rows are not channels`() {
        val json = """[{"name":"##### VODAFONE ᴴᴰ #####","stream_id":1},{"name":"VO: RTP 1 #1","stream_id":2},{"name":"#### TV","stream_id":3}]"""
        assertEquals(listOf("VO: RTP 1 #1", "#### TV"), XtreamParser.readLiveStreams(StringReader(json)).map { it.name })
    }
}
