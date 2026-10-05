package nl.itzitzo.auth.gateway.session.service

import io.kotest.matchers.shouldBe
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import org.junit.jupiter.api.Test
import org.springframework.test.util.ReflectionTestUtils

class SessionServiceTest {
  @Test
  fun `getPublicKey should return PEM formatted public key`() {
    val sessionService =
      SessionService(
        sessionCookieFactory = mockk(relaxed = true),
        redisSessionRepository = mockk(relaxed = true),
        jwtTokenProvider = mockk(relaxed = true),
        userRepository = mockk(relaxed = true),
        vtDispatcher = Dispatchers.Unconfined,
      )
    val mockPublicKeyBase64 = "A".repeat(140)
    ReflectionTestUtils.setField(sessionService, "publicKeyBase64", mockPublicKeyBase64)
    val wrappedKey = mockPublicKeyBase64.chunked(64).joinToString("\n")

    sessionService.getPublicKey() shouldBe "-----BEGIN PUBLIC KEY-----\n$wrappedKey\n-----END PUBLIC KEY-----"
  }
}
