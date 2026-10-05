package nl.itzitzo.auth.gateway.performance.helpers

import org.springframework.security.crypto.bcrypt.BCrypt
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.concurrent.atomic.AtomicLong

object AuthFeeder {
  private val counter = AtomicLong(0)

  fun hashPassword(plainTextPassword: String): String = BCrypt.hashpw(plainTextPassword, BCrypt.gensalt())

  fun encodeBase64(input: String): String = Base64.getEncoder().encodeToString(input.toByteArray())

  fun credentials(): Iterator<Map<String, Any>> =
    generateSequence {
      val id = counter.incrementAndGet()
      val password = hashPassword("LoadPass-$id!")
      val email = "load-user-${System.currentTimeMillis()}-$id@example.com"
      mapOf(
        "email" to email,
        "password" to password,
        "passwordBase64" to encodeBase64(password),
      )
    }.iterator()
}
