package nl.itzitzo.auth.gateway.infra.outbound.cache

import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.mockk
import nl.itzitzo.auth.gateway.infra.RedisConfig
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory
import org.springframework.data.redis.core.ReactiveRedisTemplate

class RedisConfigTest {
  private val contextRunner =
    ApplicationContextRunner().withUserConfiguration(RedisConfig::class.java, ConnectionFactoryBean::class.java)

  @Test
  fun `creates the string and json reactive redis templates`() {
    contextRunner.run { context ->
      context.startupFailure shouldBe null
      context.getBean("reactiveRedisTemplate").shouldBeInstanceOf<ReactiveRedisTemplate<*, *>>()
      context.getBean("reactiveJsonRedisTemplate").shouldBeInstanceOf<ReactiveRedisTemplate<*, *>>()
    }
  }

  @Configuration
  class ConnectionFactoryBean {
    @Bean
    fun reactiveRedisConnectionFactory(): ReactiveRedisConnectionFactory = mockk(relaxed = true)
  }
}
