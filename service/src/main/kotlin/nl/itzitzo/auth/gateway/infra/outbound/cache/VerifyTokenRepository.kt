package nl.itzitzo.auth.gateway.infra.outbound.cache

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import kotlinx.coroutines.reactor.awaitSingle
import kotlinx.coroutines.reactor.awaitSingleOrNull
import nl.itzitzo.auth.gateway.infra.redisJacksonObjectMapper
import org.springframework.data.redis.core.ReactiveRedisTemplate
import org.springframework.stereotype.Repository
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.time.Instant
import java.util.Base64

@Repository
class VerifyTokenRepository(
  private val redisTemplate: ReactiveRedisTemplate<String, String>,
) {
  suspend fun issue(
    userId: Int,
    email: String
  ): String {
    val rawToken =
      Base64
        .getUrlEncoder()
        .withoutPadding()
        .encodeToString(ByteArray(RAW_TOKEN_BYTES).also { random.nextBytes(it) })
    val record =
      VerifyTokenRecord(
        userId = userId,
        purpose = PURPOSE,
        createdAt = Instant.now().toString(),
        email = email,
      )
    redisTemplate
      .opsForValue()
      .set(key(rawToken), redisJacksonObjectMapper.writeValueAsString(record), TTL)
      .awaitSingle()
    return rawToken
  }

  suspend fun consume(rawToken: String): VerifyTokenRecord? {
    if (rawToken.isBlank()) {
      return null
    }
    val json =
      redisTemplate
        .opsForValue()
        .getAndDelete(key(rawToken))
        .awaitSingleOrNull()
        ?: return null
    return redisJacksonObjectMapper.readValue(json, VerifyTokenRecord::class.java)
  }

  private fun key(rawToken: String): String = "verify:${sha256(rawToken)}"

  private fun sha256(value: String): String =
    MessageDigest
      .getInstance("SHA-256")
      .digest(value.toByteArray(Charsets.UTF_8))
      .joinToString("") { byte -> "%02x".format(byte) }

  @JsonIgnoreProperties(ignoreUnknown = true)
  data class VerifyTokenRecord(
    val userId: Int,
    val purpose: String,
    val createdAt: String,
    val email: String,
  )

  private companion object {
    const val RAW_TOKEN_BYTES = 32
    const val PURPOSE = "verify"
    val TTL: Duration = Duration.ofSeconds(900)
    val random: SecureRandom = SecureRandom()
  }
}
