package nl.itzitzo.auth.gateway.config

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Primary
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory
import org.springframework.data.redis.core.ReactiveRedisTemplate
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer
import org.springframework.data.redis.serializer.RedisSerializationContext
import org.springframework.data.redis.serializer.StringRedisSerializer

// Configure a custom ObjectMapper for Redis serialization that includes support for Java 8 date/time types
// and disables writing dates as timestamps.
val redisJacksonObjectMapper: ObjectMapper =
  jacksonObjectMapper()
    .registerModule(JavaTimeModule())
    .findAndRegisterModules()
    .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)

/**
 * Configuration class for Redis in the API Gateway.
 * It defines two beans for ReactiveRedisTemplate: one for String key-value pairs and another for JSON serialization.
 *
 * The `reactiveRedisTemplate` bean is configured to use String serializers for both keys and values,
 * making it suitable for simple string data.
 *
 * The `reactiveJsonRedisTemplate` bean is configured to use a Jackson2JsonRedisSerializer for values,
 * allowing it to serialize and deserialize complex objects as JSON.
 */
@Configuration
class RedisConfig {
  @Bean
  @Primary
  fun reactiveRedisTemplate(factory: ReactiveRedisConnectionFactory): ReactiveRedisTemplate<String, String> {
    val keySerializer = StringRedisSerializer()
    val valueSerializer = StringRedisSerializer()

    val builder =
      RedisSerializationContext
        .newSerializationContext<String, String>(keySerializer)

    val context = builder.value(valueSerializer).build()

    return ReactiveRedisTemplate(factory, context)
  }

  @Bean
  @Primary
  fun reactiveJsonRedisTemplate(factory: ReactiveRedisConnectionFactory): ReactiveRedisTemplate<String, Any> {
    val keySerializer = StringRedisSerializer()
    val valueSerializer = Jackson2JsonRedisSerializer(redisJacksonObjectMapper, Any::class.java)

    val builder =
      RedisSerializationContext
        .newSerializationContext<String, Any>(keySerializer)
        .value(valueSerializer)
        .hashValue(valueSerializer)

    val context = builder.value(valueSerializer).build()

    return ReactiveRedisTemplate(factory, context)
  }
}
