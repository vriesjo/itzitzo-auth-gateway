package nl.itzitzo.auth.gateway.adapter

import jakarta.servlet.http.Cookie

/**
 * Builds the browser cookie for the UI host.
 *
 * The value comes from the gateway `Set-Cookie`. Attributes are chosen for the UI response:
 * `HttpOnly`, `SameSite=Lax`, `Path=/`. `Secure` follows the browser request so HTTP dev still stores it.
 */
object BrowserSessionCookie {
  const val NAME = "cookie-session"
  private const val MAX_AGE_SECONDS = 7 * 24 * 60 * 60

  fun build(
    value: String,
    secure: Boolean,
    clear: Boolean = false,
  ): Cookie {
    val cookie = Cookie(NAME, value)
    cookie.isHttpOnly = true
    cookie.secure = secure
    cookie.path = "/"
    cookie.maxAge = if (clear) 0 else MAX_AGE_SECONDS
    cookie.setAttribute("SameSite", "Lax")
    return cookie
  }
}
