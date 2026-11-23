package nl.itzitzo.auth.gateway.domain.model

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.ZonedDateTime

class SessionParametersTest {
  @Test
  fun `updateSession replaces the user and both tokens`() {
    val session = sessionParameters(accessToken = "old-access", refreshToken = "old-refresh", userId = 1)

    session.refreshSession(userId = 7, accessToken = "access", refreshToken = "refresh")

    session.userId shouldBe 7
    session.accessToken shouldBe "access"
    session.refreshToken shouldBe "refresh"
  }

  @Test
  fun `invalidateSession clears the tokens and sets the user id to -1`() {
    val session = sessionParameters(accessToken = "access", refreshToken = "refresh", userId = 7)

    session.invalidateSession()

    session.userId shouldBe -1
    session.accessToken shouldBe null
    session.refreshToken shouldBe null
    session.cookieValue shouldBe "abc"
    session.csrfToken shouldBe "csrf"
  }

  private fun sessionParameters(
    accessToken: String? = null,
    refreshToken: String? = null,
    userId: Int? = null,
  ) = SessionParameters(
    cookieName = "cookie-session",
    cookieValue = "abc",
    cookieExpiresAt = ZonedDateTime.parse("2026-11-10T12:00:00Z"),
    accessToken = accessToken,
    refreshToken = refreshToken,
    userId = userId,
    csrfToken = "csrf",
  )
}
