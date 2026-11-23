package nl.itzitzo.auth.gateway.domain.model

import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotBeBlank
import org.junit.jupiter.api.Test
import org.springframework.http.ResponseCookie
import org.springframework.mock.http.server.reactive.MockServerHttpRequest
import org.springframework.mock.web.server.MockServerWebExchange
import java.time.Duration
import java.time.ZonedDateTime
import java.util.UUID

class SessionConverterTest {
  @Test
  fun `creates session details from session parameters`() {
    val expiresAt = ZonedDateTime.parse("2026-11-10T12:00:00Z")
    val session =
      SessionParameters(
        cookieName = "cookie-session",
        cookieValue = "abc",
        cookieExpiresAt = expiresAt,
        accessToken = "access",
        refreshToken = "refresh",
        userId = 7,
        csrfToken = "csrf",
      )

    val details = session.createSessionDetails()

    details.sessionKey shouldBe "cookie-session:abc"
    details.userId shouldBe 7
    details.authenticated shouldBe true
    details.accessToken shouldBe "access"
    details.refreshToken shouldBe "refresh"
    details.csrfToken shouldBe "csrf"
    details.sessionCookieExpiresAt shouldBe expiresAt
  }

  @Test
  fun `session details are unauthenticated when the access token is absent`() {
    val session =
      SessionParameters(
        cookieName = "cookie-session",
        cookieValue = "abc",
        cookieExpiresAt = ZonedDateTime.parse("2026-11-10T12:00:00Z"),
        csrfToken = "csrf",
      )

    val details = session.createSessionDetails()

    details.authenticated shouldBe false
    details.accessToken shouldBe null
    details.userId shouldBe null
  }

  @Test
  fun `creates session parameters from a response cookie`() {
    val before = ZonedDateTime.now()
    val cookie =
      ResponseCookie
        .from("cookie-session", "abc")
        .maxAge(Duration.ofHours(2))
        .path("/")
        .build()

    val exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/gateway/login").build())
    val session = SessionParameters.createSessionParameters(cookie, exchange)
    val after = ZonedDateTime.now()

    session.cookieName shouldBe "cookie-session"
    session.cookieValue shouldBe "abc"
    session.accessToken shouldBe null
    session.refreshToken shouldBe null
    session.userId shouldBe null
    UUID.fromString(session.csrfToken)
    session.csrfToken.shouldNotBeBlank()
    session.cookieExpiresAt.isAfter(before.plusHours(2).minusSeconds(2)) shouldBe true
    session.cookieExpiresAt.isBefore(after.plusHours(2).plusSeconds(2)) shouldBe true
  }
}
