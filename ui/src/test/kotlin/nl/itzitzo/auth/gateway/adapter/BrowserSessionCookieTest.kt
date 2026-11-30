package nl.itzitzo.auth.gateway.adapter

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BrowserSessionCookieTest {
  @Test
  fun `http request stores an HttpOnly Lax cookie without Secure`() {
    val cookie = BrowserSessionCookie.build("session-id", secure = false)

    assertEquals(BrowserSessionCookie.NAME, cookie.name)
    assertEquals("session-id", cookie.value)
    assertEquals(true, cookie.isHttpOnly)
    assertEquals(false, cookie.secure)
    assertEquals("/", cookie.path)
    assertEquals("Lax", cookie.getAttribute("SameSite"))
    assertTrue(cookie.maxAge > 0)
  }

  @Test
  fun `https request sets Secure`() {
    val cookie = BrowserSessionCookie.build("session-id", secure = true)

    assertEquals(true, cookie.secure)
  }

  @Test
  fun `clear sets max age zero`() {
    val cookie = BrowserSessionCookie.build("session-id", secure = false, clear = true)

    assertEquals(0, cookie.maxAge)
    assertEquals(true, cookie.isHttpOnly)
  }
}
