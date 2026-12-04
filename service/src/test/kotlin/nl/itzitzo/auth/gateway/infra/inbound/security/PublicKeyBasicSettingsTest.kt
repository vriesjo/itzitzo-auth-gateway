package nl.itzitzo.auth.gateway.infra.inbound.security

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.Test

class PublicKeyBasicSettingsTest {
  @Test
  fun `a blank username or password fails and the message omits the secret`() {
    val username = shouldThrow<IllegalArgumentException> { PublicKeyBasicSettings(" ", "key-pass") }
    val password = shouldThrow<IllegalArgumentException> { PublicKeyBasicSettings("key-user", " ") }

    username.message shouldBe "PUBLIC_KEY_BASIC_USER must be set"
    password.message shouldBe "PUBLIC_KEY_BASIC_PASSWORD must be set"
    username.message.shouldNotContain("key-pass")
    password.message.shouldNotContain("key-pass")
    PublicKeyBasicSettings("key-user", "key-pass").toString().shouldNotContain("key-pass")
  }
}
