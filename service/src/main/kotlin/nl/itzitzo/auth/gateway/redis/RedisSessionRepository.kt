package nl.itzitzo.auth.gateway.redis

import nl.itzitzo.auth.gateway.SessionDetails
import org.springframework.data.redis.core.ReactiveRedisTemplate
import org.springframework.stereotype.Repository
import reactor.core.publisher.Flux
import reactor.core.publisher.Mono
import java.time.Duration

@Repository
class RedisSessionRepository(
  private val redisTemplate: ReactiveRedisTemplate<String, String>,
) {
  companion object {
    private const val KEY_PREFIX = "session:"
    private const val DEFAULT_TTL_SECONDS = 864000L // 10 days
  }

  /**
   * Create or update a session in Redis
   */
  fun save(
    sessionKey: String,
    sessionData: String,
    ttl: Duration = Duration.ofSeconds(DEFAULT_TTL_SECONDS),
  ): Mono<Boolean> = redisTemplate.opsForValue().set(getKey(sessionKey), sessionData, ttl)

  /**
   * Retrieve a session from Redis
   */
  fun findById(sessionKey: String): Mono<String> = redisTemplate.opsForValue().get(getKey(sessionKey))

  /**
   * Delete a session from Redis
   */
  fun deleteById(sessionKey: String): Mono<Boolean> = redisTemplate.opsForValue().delete(getKey(sessionKey))

  /**
   * Check if a session exists
   */
  fun existsById(sessionKey: String): Mono<Boolean> = redisTemplate.hasKey(getKey(sessionKey))

  /**
   * Update TTL for a session
   */
  fun updateExpiration(
    sessionKey: String,
    ttl: Duration,
  ): Mono<Boolean> = redisTemplate.expire(getKey(sessionKey), ttl)

  /**
   * Get all session keys (for admin purposes - use with caution)
   */
  fun findAllKeys(): Flux<String> =
    redisTemplate
      .keys("$KEY_PREFIX*")
      .map { key -> key.removePrefix(KEY_PREFIX) }

  /**
   * Count total number of sessions
   */
  fun count(): Mono<Long> = redisTemplate.keys("$KEY_PREFIX*").count()

  /**
   * Delete all sessions (for testing/admin purposes)
   */
  fun deleteAll(): Mono<Long> =
    redisTemplate
      .keys("$KEY_PREFIX*")
      .flatMap { key -> redisTemplate.delete(key) }
      .count()

  private fun getKey(sessionKey: String): String = "$KEY_PREFIX$sessionKey"
}
