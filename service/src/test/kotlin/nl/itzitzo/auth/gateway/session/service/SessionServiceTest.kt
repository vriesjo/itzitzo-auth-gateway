package nl.itzitzo.auth.gateway.session.service

import io.kotest.matchers.shouldBe
import io.mockk.mockk
import org.junit.jupiter.api.Test
import org.springframework.test.util.ReflectionTestUtils

class SessionServiceTest {
  @Test
  fun `getPublicKey should return PEM formatted public key`() {
    val sessionService = SessionService(mockk(), mockk())
    val publicKeyBase64 = "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAtestpublickeybody"
    ReflectionTestUtils.setField(sessionService, "publicKeyBase64", publicKeyBase64)

    sessionService.getPublicKey() shouldBe "-----BEGIN PUBLIC KEY-----\n$publicKeyBase64\n-----END PUBLIC KEY-----"
  }
}
