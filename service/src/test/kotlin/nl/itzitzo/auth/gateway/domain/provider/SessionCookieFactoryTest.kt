package nl.itzitzo.auth.gateway.domain.provider

import io.kotest.matchers.shouldBe
import nl.itzitzo.auth.gateway.SessionDetails
import nl.itzitzo.auth.gateway.application.CookieSettings
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.ZonedDateTime

class SessionCookieFactoryTest {
  @Test
  fun `builds a cookie from the configured settings and duration`() {
    val factory =
      factory(
        CookieSettings(
          name = "sid",
          domain = "example.com",
          httpOnly = true,
          secure = true,
          sameSite = "Strict",
          path = "/gateway",
        ),
      )

    val cookie = factory.createCookie("abc", Duration.ofMinutes(30))

    cookie.name shouldBe "sid"
    cookie.value shouldBe "abc"
    cookie.domain shouldBe "example.com"
    cookie.isHttpOnly shouldBe true
    cookie.isSecure shouldBe true
    cookie.sameSite shouldBe "Strict"
    cookie.path shouldBe "/gateway"
    cookie.maxAge shouldBe Duration.ofMinutes(30)
  }

  @Test
  fun `omits the domain attribute when no domain is configured`() {
    val cookie = factory(CookieSettings(domain = "")).createCookie("abc", Duration.ofHours(1))

    cookie.domain shouldBe null
    cookie.name shouldBe "cookie-session"
    cookie.isHttpOnly shouldBe false
    cookie.isSecure shouldBe false
    cookie.sameSite shouldBe "Lax"
    cookie.path shouldBe "/"
  }

  @Test
  fun `uses the session key and the expiry epoch seconds as the cookie max age`() {
    val expiresAt = ZonedDateTime.parse("2026-11-10T12:00:00Z")
    val cookie =
      factory(CookieSettings(name = "cookie-session")).createCookie(
        SessionDetails(
          sessionKey = "cookie-session:abc",
          userId = 7,
          authenticated = true,
          accessToken = "access",
          refreshToken = "refresh",
          csrfToken = "csrf",
          sessionCookieExpiresAt = expiresAt,
        ),
      )

    cookie.value shouldBe "cookie-session:abc"
    cookie.maxAge.seconds shouldBe expiresAt.toEpochSecond()
  }

  private fun factory(settings: CookieSettings) = SessionCookieProvider(settings)
}
