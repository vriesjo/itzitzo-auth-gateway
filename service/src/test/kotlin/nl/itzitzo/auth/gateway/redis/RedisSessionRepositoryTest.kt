package nl.itzitzo.auth.gateway.redis

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.data.redis.core.ReactiveRedisTemplate
import org.springframework.data.redis.core.ReactiveValueOperations
import reactor.core.publisher.Flux
import reactor.core.publisher.Mono
import reactor.test.StepVerifier
import java.time.Duration

class RedisSessionRepositoryTest {
  private lateinit var redisTemplate: ReactiveRedisTemplate<String, String>
  private lateinit var valueOps: ReactiveValueOperations<String, String>
  private lateinit var repository: RedisSessionRepository

  @BeforeEach
  fun setUp() {
    redisTemplate = mockk()
    valueOps = mockk()
    every { redisTemplate.opsForValue() } returns valueOps
    repository = RedisSessionRepository(redisTemplate)
  }

  @Test
  fun `save stores session data in Redis with TTL`() {
    val sessionKey = "test-session-key"
    val sessionData = "test-session-data"
    val ttl = Duration.ofSeconds(3600)

    every { valueOps.set("session:$sessionKey", sessionData, ttl) } returns Mono.just(true)

    StepVerifier
      .create(repository.save(sessionKey, sessionData, ttl))
      .expectNext(true)
      .verifyComplete()

    verify(exactly = 1) { valueOps.set("session:$sessionKey", sessionData, ttl) }
  }

  @Test
  fun `save uses default TTL when not specified`() {
    val sessionKey = "test-session-key"
    val sessionData = "test-session-data"
    val defaultTtl = Duration.ofSeconds(864000L)

    every { valueOps.set("session:$sessionKey", sessionData, defaultTtl) } returns Mono.just(true)

    StepVerifier
      .create(repository.save(sessionKey, sessionData))
      .expectNext(true)
      .verifyComplete()
  }

  @Test
  fun `findById retrieves session data from Redis`() {
    val sessionKey = "test-session-key"
    val sessionData = "test-session-data"

    every { valueOps.get("session:$sessionKey") } returns Mono.just(sessionData)

    StepVerifier
      .create(repository.findById(sessionKey))
      .expectNext(sessionData)
      .verifyComplete()

    verify(exactly = 1) { valueOps.get("session:$sessionKey") }
  }

  @Test
  fun `findById returns empty when session does not exist`() {
    val sessionKey = "non-existent-key"

    every { valueOps.get("session:$sessionKey") } returns Mono.empty()

    StepVerifier
      .create(repository.findById(sessionKey))
      .verifyComplete()
  }

  @Test
  fun `deleteById removes session from Redis`() {
    val sessionKey = "test-session-key"

    every { valueOps.delete("session:$sessionKey") } returns Mono.just(true)

    StepVerifier
      .create(repository.deleteById(sessionKey))
      .expectNext(true)
      .verifyComplete()

    verify(exactly = 1) { valueOps.delete("session:$sessionKey") }
  }

  @Test
  fun `deleteById returns false when session does not exist`() {
    val sessionKey = "non-existent-key"

    every { valueOps.delete("session:$sessionKey") } returns Mono.just(false)

    StepVerifier
      .create(repository.deleteById(sessionKey))
      .expectNext(false)
      .verifyComplete()
  }

  @Test
  fun `existsById returns true when session exists`() {
    val sessionKey = "test-session-key"

    every { redisTemplate.hasKey("session:$sessionKey") } returns Mono.just(true)

    StepVerifier
      .create(repository.existsById(sessionKey))
      .expectNext(true)
      .verifyComplete()

    verify(exactly = 1) { redisTemplate.hasKey("session:$sessionKey") }
  }

  @Test
  fun `existsById returns false when session does not exist`() {
    val sessionKey = "non-existent-key"

    every { redisTemplate.hasKey("session:$sessionKey") } returns Mono.just(false)

    StepVerifier
      .create(repository.existsById(sessionKey))
      .expectNext(false)
      .verifyComplete()
  }

  @Test
  fun `updateExpiration updates TTL for existing session`() {
    val sessionKey = "test-session-key"
    val newTtl = Duration.ofSeconds(7200)

    every { redisTemplate.expire("session:$sessionKey", newTtl) } returns Mono.just(true)

    StepVerifier
      .create(repository.updateExpiration(sessionKey, newTtl))
      .expectNext(true)
      .verifyComplete()

    verify(exactly = 1) { redisTemplate.expire("session:$sessionKey", newTtl) }
  }

  @Test
  fun `findAllKeys returns all session keys without prefix`() {
    val keys = listOf("session:key1", "session:key2", "session:key3")

    every { redisTemplate.keys("session:*") } returns Flux.fromIterable(keys)

    StepVerifier
      .create(repository.findAllKeys())
      .expectNext("key1")
      .expectNext("key2")
      .expectNext("key3")
      .verifyComplete()
  }

  @Test
  fun `count returns total number of sessions`() {
    val keys = listOf("session:key1", "session:key2", "session:key3")

    every { redisTemplate.keys("session:*") } returns Flux.fromIterable(keys)

    StepVerifier
      .create(repository.count())
      .expectNext(3L)
      .verifyComplete()
  }

  @Test
  fun `count returns zero when no sessions exist`() {
    every { redisTemplate.keys("session:*") } returns Flux.empty()

    StepVerifier
      .create(repository.count())
      .expectNext(0L)
      .verifyComplete()
  }

  @Test
  fun `deleteAll removes all sessions and returns count`() {
    val keys = listOf("session:key1", "session:key2")

    every { redisTemplate.keys("session:*") } returns Flux.fromIterable(keys)
    every { redisTemplate.delete("session:key1") } returns Mono.just(1L)
    every { redisTemplate.delete("session:key2") } returns Mono.just(1L)

    StepVerifier
      .create(repository.deleteAll())
      .expectNext(2L)
      .verifyComplete()
  }
}
