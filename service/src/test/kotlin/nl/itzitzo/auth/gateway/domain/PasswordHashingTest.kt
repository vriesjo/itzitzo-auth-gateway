package nl.itzitzo.auth.gateway.domain

import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.jupiter.api.Test

class PasswordHashingTest {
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
