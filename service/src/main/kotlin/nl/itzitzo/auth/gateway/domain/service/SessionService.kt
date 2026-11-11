package nl.itzitzo.auth.gateway.domain.service

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.reactor.awaitSingleOrNull
import kotlinx.coroutines.reactor.mono
import kotlinx.coroutines.withContext
import nl.itzitzo.auth.gateway.SessionDetails
import nl.itzitzo.auth.gateway.adapter.inbound.filter.retrieveSessionParameters
import nl.itzitzo.auth.gateway.adapter.inbound.filter.storeSessionParametersAsAttribute
import nl.itzitzo.auth.gateway.domain.JwtTokenProvider
import nl.itzitzo.auth.gateway.domain.UserIdQuery
import nl.itzitzo.auth.gateway.domain.converter.createSessionDetails
import nl.itzitzo.auth.gateway.domain.converter.createSessionParameters
import nl.itzitzo.auth.gateway.domain.factory.SessionCookieFactory
import nl.itzitzo.auth.gateway.domain.model.SessionParameters
import nl.itzitzo.auth.gateway.domain.model.VerifyTokenResult
import nl.itzitzo.auth.gateway.domain.port.UserRepository
import nl.itzitzo.auth.gateway.infra.SessionRedisRepository
import nl.itzitzo.auth.gateway.infra.redisJacksonObjectMapper
import org.springframework.beans.factory.annotation.Qualifier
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
  private val redisSessionRepository: SessionRedisRepository,
  private val jwtTokenProvider: JwtTokenProvider,
  private val userRepository: UserRepository,
  @Qualifier("vtDispatcher")
  private val vtDispatcher: CoroutineDispatcher,
) {
  @Value("\${security.jwt.token.public-key-base64:}")
  private val publicKeyBase64: String? = null

  fun createSessionCookie(exchange: ServerWebExchange): Mono<ResponseCookie> {
    val sessionDuration = Duration.ofDays(10)
    val cookieValue = UUID.randomUUID().toString()

    val sessionCookie = sessionCookieFactory.createSessionCookie(cookieValue, sessionDuration)
    exchange.response.addCookie(sessionCookie)

    val sessionParameters = sessionCookie.createSessionParameters()
    sessionParameters.storeSessionParametersAsAttribute(exchange)

    return saveSession(sessionParameters)
      .thenReturn(sessionCookie)
  }

  suspend fun findSession(cookieValue: String): SessionDetails? {
    val sessionKey = sessionKey(cookieValue)
    val sessionData = redisSessionRepository.findById(sessionKey).awaitSingleOrNull() ?: return null
    return redisJacksonObjectMapper.readValue(sessionData, SessionDetails::class.java)
  }

  fun extendSessionCookie(
    exchange: ServerWebExchange,
    sessionId: String,
  ): Mono<ResponseCookie> =
    mono {
      val sessionData =
        redisSessionRepository.findById(sessionId).awaitSingleOrNull()
          ?: throw IllegalStateException("Session not found for sessionId: $sessionId")
      val session: SessionDetails =
        redisJacksonObjectMapper.readValue(sessionData, SessionDetails::class.java)

      val sessionCookie = sessionCookieFactory.createSessionCookie(session)
      exchange.response.addCookie(sessionCookie)

      val sessionParameters = sessionCookie.createSessionParameters()
      sessionParameters.updateSession(
        session.userId ?: error("User ID not found in session details"),
        session.accessToken,
        session.refreshToken,
      )
      sessionParameters.rotateTokens()
      sessionParameters.storeSessionParametersAsAttribute(exchange)

      sessionCookie
    }

  suspend fun SessionParameters.rotateTokens() {
    val isValidAccessToken = jwtTokenProvider.validateToken(accessToken ?: "no-token")
    val isValidRefreshToken = jwtTokenProvider.validateToken(refreshToken ?: "no-token")

    if (!isValidAccessToken && isValidRefreshToken) {
      val userName =
        withContext(vtDispatcher) {
          userRepository.findUser(UserIdQuery(userId ?: error("User id is missing in session")))?.username
        }
          ?: error("User not found for userId: ${userId!!}")
      val newAccessToken =
        jwtTokenProvider.createToken(
          userName,
          mapOf("auth" to "ROLE_USER"),
          JwtTokenProvider.TokenType.ACCESS,
        )
      updateSession(
        userId!!,
        newAccessToken,
        refreshToken!!,
      )
    } else if (!isValidAccessToken) {
      invalidateSession()
    }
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
      ttl =
        sessionDetails.sessionCookieExpiresAt.let { Duration.between(ZonedDateTime.now().minusSeconds(10), it) },
    )
  }

  fun getPublicKey(): String {
    require(!publicKeyBase64.isNullOrBlank()) { "JWT public key must not be null or blank" }
    val wrappedBody = publicKeyBase64.chunked(64).joinToString("\n")
    return "-----BEGIN PUBLIC KEY-----\n$wrappedBody\n-----END PUBLIC KEY-----"
  }

  fun verifyToken(token: String): VerifyTokenResult =
    if (!jwtTokenProvider.validateToken(token)) VerifyTokenResult.VerifyTokenInvalid else VerifyTokenResult.VerifyTokenValid

  private fun sessionKey(cookieValue: String): String =
    if (cookieValue.contains("cookie-session:")) {
      cookieValue
    } else {
      "cookie-session:$cookieValue"
    }
}
