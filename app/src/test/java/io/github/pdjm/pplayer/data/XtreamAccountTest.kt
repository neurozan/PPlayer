package io.github.pdjm.pplayer.data

import io.github.pdjm.pplayer.data.xtream.XtreamAccount
import io.github.pdjm.pplayer.data.xtream.AccountInput
import io.github.pdjm.pplayer.data.xtream.XtreamUrls
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class XtreamAccountTest {
    @Test
    fun `server addresses are normalized`() {
        assertEquals("http://tv.example.com:8080", AccountInput.normalizeServer("tv.example.com:8080"))
        assertEquals("http://tv.example.com:8080", AccountInput.normalizeServer(" http://tv.example.com:8080/ "))
        assertEquals("https://tv.example.com", AccountInput.normalizeServer("https://tv.example.com/player_api.php?username=a"))
        assertEquals("http://tv.example.com/panel", AccountInput.normalizeServer("http://tv.example.com/panel/get.php"))
        assertNull(AccountInput.normalizeServer(""))
        assertNull(AccountInput.normalizeServer("not an address"))
    }

    @Test
    fun `xtream input is validated`() {
        assertTrue(AccountInput.parse("tv.example.com", "", "p").isFailure)
        assertTrue(AccountInput.parse("tv.example.com", "   ", "p").isFailure)
        assertTrue(AccountInput.parse("tv.example.com", "u", "").isFailure)
        assertEquals(
            AccountInput.Problem.SERVER_EMPTY,
            (AccountInput.parse("  ", "u", "p").exceptionOrNull() as AccountInput.InputError).problem,
        )
        // Spaces around the username dropped, the password exactly as typed
        val source = AccountInput.parse("tv.example.com:80", " user ", "pa ss").getOrThrow()
        assertEquals(XtreamAccount("http://tv.example.com", "user", "pa ss"), source)
    }

    @Test
    fun `sources survive a json round trip`() {
        listOf(
            XtreamAccount("http://h:8080", "u\"x", "p:w"),
        ).forEach { assertEquals(it, XtreamAccount.fromJson(XtreamAccount.toJson(it))) }
        assertNull(XtreamAccount.fromJson("{}"))
        assertNull(XtreamAccount.fromJson("garbage"))
    }

    @Test
    fun `the subscription end is stored with the account`() {
        val account = XtreamAccount("http://h:8080", "u", "p")
        val json = XtreamAccount.toJson(account, expiresAt = 1767225600L)
        assertEquals(account, XtreamAccount.fromJson(json))
        assertEquals(1767225600L, XtreamAccount.expiresAtFromJson(json))
        // A record without it: none
        assertNull(XtreamAccount.expiresAtFromJson(XtreamAccount.toJson(account)))
    }

    @Test
    fun `the same provider ignores the password`() {
        val a = XtreamAccount("http://h:8080", "u", "p1")
        assertTrue(a.sameProvider(XtreamAccount("http://h:8080", "u", "p2")))
        assertFalse(a.sameProvider(XtreamAccount("http://h:8080", "other", "p1")))
        // Another port of the same host is another panel
        assertFalse(a.sameProvider(XtreamAccount("http://h:8081", "u", "p1")))
    }

    @Test
    fun `panels on the same host are different providers`() {
        val first = AccountInput.parse("http://h/panel-a", "u", "p").getOrThrow()
        val same = AccountInput.parse("http://h/panel-a/player_api.php", "u", "new").getOrThrow()
        val other = AccountInput.parse("http://h/panel-b", "u", "p").getOrThrow()
        assertTrue(first.sameProvider(same))
        assertFalse(first.sameProvider(other))
    }

    @Test
    fun `xtream addresses encode credentials`() {
        val s = XtreamAccount("http://h:8080", "user", "p/w d")
        assertEquals("http://h:8080/live/user/p%2Fw%20d/42.ts", XtreamUrls.stream(s, 42, "ts"))
        assertEquals("http://h:8080/player_api.php?username=user&password=p%2Fw%20d&action=get_live_streams", XtreamUrls.api(s, "get_live_streams"))
        assertEquals("http://h:8080/panel/live/u/p/1.m3u8", XtreamUrls.stream(XtreamAccount("http://h:8080/panel", "u", "p"), 1, "m3u8"))
    }
}
