package nl.itzitzo.auth.gateway.session

import com.fasterxml.jackson.databind.SerializationFeature
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import nl.itzitzo.auth.gateway.SessionDetails
import nl.itzitzo.auth.gateway.forwarder.beans.SessionParameters.Companion.getSessionParameters
import nl.itzitzo.auth.gateway.session.RedisSessionRepository
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.ResponseCookie
import org.springframework.stereotype.Component
import org.springframework.web.server.ServerWebExchange
import org.slf4j.LoggerFactory
import java.time.Duration
import java.util.UUID
import nl.itzitzo.auth.gateway.config.redisJacksonObjectMapper
import reactor.core.publisher.Mono

@Component
class SessionService(
  private val sessionCookieFactory: SessionCookieFactory,
  private val redisSessionRepository: RedisSessionRepository,
) {
  /** ObjectMapper is thread safe, so we can reuse the same static instance for all operations.
   * See https://stackoverflow.com/questions/3907929/is-jacksons-objectmapper-thread-safe
   */
  private val logger = LoggerFactory.getLogger(SessionService::class.java)

  @Value("\${security.jwt.token.secret-key:secret-key}")
  private val secretKey: String? = null

  fun createSessionCookie(exchange: ServerWebExchange): ResponseCookie {
    val sessionDuration = Duration.ofDays(10)
    val cookieValue = UUID.randomUUID().toString()
    val sessionCookie = sessionCookieFactory.createOrDeleteSessionCookie(cookieValue, sessionDuration)

    exchange.response.addCookie(sessionCookie)
    return sessionCookie
  }

  fun deleteSessionCookie(exchange: ServerWebExchange) {
    val cookieValue = getSessionParameters(exchange).cookieValue
    val sessionCookie = sessionCookieFactory.createOrDeleteSessionCookie(cookieValue, Duration.ZERO)
    exchange.response.addCookie(sessionCookie)
  }

  fun storeSession(sessionDetails: SessionDetails): Mono<Boolean> {
    // Trigger the reactive save and then read back the value for confirmation.
    // It's important to subscribe to the Mono so the operation is executed.
    return redisSessionRepository.save(sessionDetails.sessionKey, redisJacksonObjectMapper.writeValueAsString(sessionDetails))
  }

  fun getPublicKey(): String = secretKey!!
}
