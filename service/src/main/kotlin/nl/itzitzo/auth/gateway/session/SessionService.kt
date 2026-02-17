package nl.itzitzo.auth.gateway.session

import nl.itzitzo.auth.gateway.config.redisJacksonObjectMapper
import nl.itzitzo.auth.gateway.forwarder.beans.SessionParameters
import nl.itzitzo.auth.gateway.forwarder.beans.SessionParameters.Companion.getSessionParameters
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.ResponseCookie
import org.springframework.stereotype.Component
import org.springframework.web.server.ServerWebExchange
import reactor.core.publisher.Mono
import java.time.Duration
import java.time.ZonedDateTime
import java.util.UUID

@Component
class SessionService(
  private val sessionCookieFactory: SessionCookieFactory,
  private val redisSessionRepository: RedisSessionRepository,
) {
  @Value("\${security.jwt.token.secret-key:secret-key}")
  private val secretKey: String? = null

  fun createSessionCookie(exchange: ServerWebExchange): Mono<ResponseCookie> {
    val sessionDuration = Duration.ofDays(10) // TODO: Make this configurable
    val cookieValue = UUID.randomUUID().toString()

    val sessionCookie = sessionCookieFactory.createSessionCookie(cookieValue, sessionDuration)
    exchange.response.addCookie(sessionCookie)

    val sessionParameters = createSessionParameters(sessionCookie)
    sessionParameters.setSessionParametersAttribute(exchange)

    return saveSession(sessionParameters)
      .thenReturn(sessionCookie)
  }

  fun extendSessionCookieExpiration(exchange: ServerWebExchange): Mono<ResponseCookie> {
    val sessionParameters = getSessionParameters(exchange)
    val sessionDuration = Duration.ofDays(10)
    val extendedSessionCookie = sessionCookieFactory.createSessionCookie(sessionParameters.cookieValue, sessionDuration)

    return saveSession(sessionParameters)
      .thenReturn(extendedSessionCookie)
      .doOnSuccess { sessionCookie -> exchange.response.addCookie(sessionCookie) }
      .doOnError { error -> throw IllegalStateException("Failed to extend session", error) }
  }

  fun deleteSessionCookie(exchange: ServerWebExchange) {
    val cookieValue = getSessionParameters(exchange).cookieValue
    val sessionCookie = sessionCookieFactory.createSessionCookie(cookieValue, Duration.ZERO)
    exchange.response.addCookie(sessionCookie)
  }

  fun saveSession(sessionParameters: SessionParameters): Mono<Boolean> {
    val sessionDetails = sessionParameters.createSessionDetails()
    return redisSessionRepository.save(
      sessionDetails.sessionKey,
      redisJacksonObjectMapper.writeValueAsString(sessionDetails),
    )
  }

  fun createSessionParameters(cookie: ResponseCookie): SessionParameters =
    SessionParameters(
      cookieName = cookie.name,
      cookieValue = cookie.value,
      cookieExpiresAt = ZonedDateTime.now().plus(cookie.maxAge),
      csrfToken = UUID.randomUUID().toString(),
    )

  fun getPublicKey(): String = secretKey!!
}
