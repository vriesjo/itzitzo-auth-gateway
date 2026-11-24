package nl.itzitzo.auth.gateway.domain.rotator

import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import nl.itzitzo.auth.gateway.domain.provider.JwtTokenProvider
import nl.itzitzo.auth.gateway.domain.rotator.SessionTokenRotator.RotationResult
import org.junit.jupiter.api.Test

class SessionTokenRotatorTest {
  private val jwt = mockk<JwtTokenProvider>()
  private val rotator = SessionTokenRotator(jwt)

  @Test
  fun `keeps the session when the access token is valid`() {
    every { jwt.validateToken("access") } returns true

    rotator.rotate("user", "access", "refresh", "cookie-session:abc") shouldBe RotationResult.NotNeeded

    verify(exactly = 0) { jwt.createToken(any(), any(), any(), any()) }
  }

  @Test
  fun `issues a new access token when only the refresh token is valid`() {
    every { jwt.validateToken("old-access") } returns false
    every { jwt.validateToken("refresh") } returns true
    every {
      jwt.createToken(
        "user",
        mapOf("auth" to "ROLE_USER"),
        JwtTokenProvider.TokenType.ACCESS,
        "cookie-session:abc",
      )
    } returns "new-access"

    rotator.rotate("user", "old-access", "refresh", "cookie-session:abc") shouldBe
      RotationResult.Rotated("new-access", "refresh")
  }

  @Test
  fun `invalidates the session when both tokens are invalid`() {
    every { jwt.validateToken(any()) } returns false

    rotator.rotate("user", "old-access", "old-refresh", "cookie-session:abc") shouldBe
      RotationResult.SessionInvalid

    verify(exactly = 0) { jwt.createToken(any(), any(), any(), any()) }
  }
}
