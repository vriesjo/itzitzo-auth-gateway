package nl.itzitzo.auth.gateway.infra.inbound.security

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.Test
import org.springframework.security.authentication.BadCredentialsException
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken

class PublicKeyBasicAuthenticatorTest {
  private val authenticator =
    PublicKeyBasicAuthenticator(PublicKeyBasicSettings(username = "key-user", password = "key-pass"))

  @Test
  fun `matching credentials authenticate without keeping the password`() {
    val authentication =
      authenticator
        .authenticate(UsernamePasswordAuthenticationToken("key-user", "key-pass"))
        .block()

    authentication!!.isAuthenticated shouldBe true
    authentication.name shouldBe "key-user"
    authentication.credentials.shouldBeNull()
  }

  @Test
  fun `a wrong username or password is rejected without echoing the secret`() {
    val wrongPassword =
      shouldThrow<BadCredentialsException> {
        authenticator.authenticate(UsernamePasswordAuthenticationToken("key-user", "key-pass-nope")).block()
      }
    val wrongUsername =
      shouldThrow<BadCredentialsException> {
        authenticator.authenticate(UsernamePasswordAuthenticationToken("other-user", "key-pass")).block()
      }

    wrongPassword.message.shouldNotContain("key-pass")
    wrongUsername.message.shouldNotContain("key-pass")
    wrongPassword.message shouldBe "Bad credentials"
  }
}
