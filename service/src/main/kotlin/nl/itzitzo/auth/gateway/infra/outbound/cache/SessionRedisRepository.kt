package nl.itzitzo.auth.gateway.infra.outbound.cache

import org.springframework.data.redis.core.ReactiveRedisTemplate
import org.springframework.stereotype.Repository
import reactor.core.publisher.Flux
import reactor.core.publisher.Mono
import java.time.Duration

@Repository
class SessionRedisRepository(
  private val redisTemplate: ReactiveRedisTemplate<String, String>,
) {
  fun save(
    sessionKey: String,
    sessionData: String,
    ttl: Duration,
  ): Mono<Boolean> = redisTemplate.opsForValue().set(constructKey(sessionKey), sessionData, ttl)

  fun find(sessionKey: String): Mono<String> =
    redisTemplate.opsForValue().get(
      constructKey(sessionKey),
    )

  fun findAll(): Flux<String> =
    redisTemplate
      .keys("$KEY_PREFIX*")
      .map { key -> key.removePrefix(KEY_PREFIX) }

  fun delete(sessionKey: String): Mono<Boolean> = redisTemplate.opsForValue().delete(constructKey(sessionKey))

  fun deleteAll(): Mono<Long> =
    redisTemplate
      .keys("$KEY_PREFIX*")
      .flatMap { key -> redisTemplate.delete(key) }
      .count()

  fun expire(
    sessionKey: String,
    ttl: Duration,
  ): Mono<Boolean> = redisTemplate.expire(constructKey(sessionKey), ttl)

  fun exists(sessionKey: String): Mono<Boolean> = redisTemplate.hasKey(constructKey(sessionKey))

  fun count(): Mono<Long> = redisTemplate.keys("$KEY_PREFIX*").count()

  private fun constructKey(sessionKey: String): String = "$KEY_PREFIX$sessionKey"

  companion object {
    private const val KEY_PREFIX = "session:"
  }
}
