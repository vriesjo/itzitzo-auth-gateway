package nl.itzitzo.auth.gateway.util

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import nl.itzitzo.auth.gateway.domain.AuthGatewayException.InvalidCrypt
import org.junit.jupiter.api.Test

class CryptTest {
  @Test
  fun `decodeBase64 returns the original password`() {
    decodeBase64(encodeBase64("secret")) shouldBe "secret"
  }

  @Test
  fun `decodeBase64 rejects input that is not Base64`() {
    val exception = shouldThrow<InvalidCrypt> { decodeBase64("%%%") }

    exception.message shouldBe "decode Base64 issue, most likely invalid input"
  }

  @Test
  fun `hashPassword checks equal to the original password and not to a different one`() {
    val hash = hashPassword("secret")

    checkPassword("secret", hash) shouldBe true
    checkPassword("other", hash) shouldBe false
  }

  @Test
  fun `hashPassword uses a different salt each time`() {
    hashPassword("secret") shouldNotBe hashPassword("secret")
  }
}
