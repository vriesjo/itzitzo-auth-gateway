package nl.itzitzo.auth.gateway.session.service

import nl.itzitzo.auth.gateway.config.redisJacksonObjectMapper
import nl.itzitzo.auth.gateway.filter.gateway.SessionParameters
import nl.itzitzo.auth.gateway.helper.createSessionDetails
import nl.itzitzo.auth.gateway.helper.createSessionParameters
import nl.itzitzo.auth.gateway.helper.retrieveSessionParameters
import nl.itzitzo.auth.gateway.helper.storeSessionParametersAsAttribute
import nl.itzitzo.auth.gateway.jwt.JwtTokenProvider
import nl.itzitzo.auth.gateway.session.factory.SessionCookieFactory
import nl.itzitzo.auth.gateway.session.infra.SessionRedisRepository
import nl.itzitzo.auth.gateway.user.domain.VerifyTokenResult
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.ResponseCookie
import org.springframework.stereotype.Component
import org.springframework.web.server.ServerWebExchange
import reactor.core.publisher.Mono
import java.time.Duration
import java.util.UUID

@Component
class SessionService(
  private val sessionCookieFactory: SessionCookieFactory,
  private val redisSessionRepository: SessionRedisRepository,
  private val jwtTokenProvider: JwtTokenProvider,
) {
  @Value("\${security.jwt.token.public-key-base64:}")
  private val publicKeyBase64: String? = null

  fun createSessionCookie(exchange: ServerWebExchange): Mono<ResponseCookie> {
    val sessionDuration = Duration.ofDays(10) // TODO: Make this configurable
    val cookieValue = UUID.randomUUID().toString()

    val sessionCookie = sessionCookieFactory.createSessionCookie(cookieValue, sessionDuration)
    exchange.response.addCookie(sessionCookie)

    val sessionParameters = sessionCookie.createSessionParameters()
    sessionParameters.storeSessionParametersAsAttribute(exchange)

    return saveSession(sessionParameters)
      .thenReturn(sessionCookie)
  }

  fun extendSessionCookieExpiration(exchange: ServerWebExchange): Mono<ResponseCookie> {
    val sessionParameters = retrieveSessionParameters(exchange)
    val sessionDuration = Duration.ofDays(10)
    val extendedSessionCookie = sessionCookieFactory.createSessionCookie(sessionParameters.cookieValue, sessionDuration)

    return saveSession(sessionParameters)
      .thenReturn(extendedSessionCookie)
      .doOnSuccess { sessionCookie -> exchange.response.addCookie(sessionCookie) }
      .doOnError { error -> throw IllegalStateException("Failed to extend session", error) }
  }

  fun deleteSessionCookie(exchange: ServerWebExchange) {
    val cookieValue = retrieveSessionParameters(exchange).cookieValue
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

  fun getPublicKey(): String {
    require(!publicKeyBase64.isNullOrBlank()) { "JWT public key must not be null or blank" }
    val wrappedBody = publicKeyBase64.chunked(64).joinToString("\n")
    return "-----BEGIN PUBLIC KEY-----\n$wrappedBody\n-----END PUBLIC KEY-----"
  }

  fun verifyToken(token: String): VerifyTokenResult =
    if (!jwtTokenProvider.validateToken(token)) VerifyTokenResult.VerifyTokenInvalid else VerifyTokenResult.VerifyTokenValid
}
