package nl.itzitzo.auth.gateway.performance.helpers

import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.concurrent.atomic.AtomicLong

object AuthFeeder {
  private val counter = AtomicLong(0)

  fun credentials(): Iterator<Map<String, Any>> =
    generateSequence {
      val id = counter.incrementAndGet()
      val password = "LoadPass-$id!"
      val email = "load-user-${System.currentTimeMillis()}-$id@example.com"
      mapOf(
        "email" to email,
        "password" to password,
        "encodedPassword" to Base64.getEncoder().encodeToString(password.toByteArray(StandardCharsets.UTF_8)),
      )
    }.iterator()
}
