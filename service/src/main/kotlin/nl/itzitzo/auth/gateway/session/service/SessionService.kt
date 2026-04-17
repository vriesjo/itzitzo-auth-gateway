package nl.itzitzo.auth.gateway.session.service

import io.jsonwebtoken.Jwts
import nl.itzitzo.auth.gateway.config.redisJacksonObjectMapper
import nl.itzitzo.auth.gateway.filter.gateway.SessionParameters
import nl.itzitzo.auth.gateway.session.factory.SessionCookieFactory
import nl.itzitzo.auth.gateway.session.infra.SessionRedisRepository
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.ResponseCookie
import org.springframework.stereotype.Component
import org.springframework.web.server.ServerWebExchange
import reactor.core.publisher.Mono
import java.security.KeyFactory
import java.security.spec.X509EncodedKeySpec
import java.time.Duration
import java.time.ZonedDateTime
import java.util.UUID
import kotlin.io.encoding.Base64

@Component
class SessionService(
  private val sessionCookieFactory: SessionCookieFactory,
  private val redisSessionRepository: SessionRedisRepository,
) {
  @Value("\${security.jwt.token.public-key-base64:}")
  private val publicKeyBase64: String? = null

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
    val sessionParameters = SessionParameters.Companion.getSessionParameters(exchange)
    val sessionDuration = Duration.ofDays(10)
    val extendedSessionCookie = sessionCookieFactory.createSessionCookie(sessionParameters.cookieValue, sessionDuration)

    return saveSession(sessionParameters)
      .thenReturn(extendedSessionCookie)
      .doOnSuccess { sessionCookie -> exchange.response.addCookie(sessionCookie) }
      .doOnError { error -> throw IllegalStateException("Failed to extend session", error) }
  }

  fun deleteSessionCookie(exchange: ServerWebExchange) {
    val cookieValue = SessionParameters.Companion.getSessionParameters(exchange).cookieValue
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

  fun getPublicKey(): String {
    require(!publicKeyBase64.isNullOrBlank()) { "JWT public key must not be null or blank" }
    val wrappedBody = publicKeyBase64.chunked(64).joinToString("\n")
    return "-----BEGIN PUBLIC KEY-----\n$wrappedBody\n-----END PUBLIC KEY-----"
  }

  fun verifyToken(token: String) {
    val keyBytes =
      java.util.Base64
        .getDecoder()
        .decode(publicKeyBase64)
    val keySpec = X509EncodedKeySpec(keyBytes)
    val keyFactory = KeyFactory.getInstance("RSA")
    val publicKey = keyFactory.generatePublic(keySpec)

    Jwts
      .parser()
      .setSigningKey(publicKey)
      .parseClaimsJws(token) // throws if invalid
  }
}
