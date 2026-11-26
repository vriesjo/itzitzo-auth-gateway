package nl.itzitzo.auth.gateway.domain.application

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.reactor.awaitSingle
import kotlinx.coroutines.reactor.awaitSingleOrNull
import nl.itzitzo.auth.gateway.SessionDetails
import nl.itzitzo.auth.gateway.application.OperationTelemetry
import nl.itzitzo.auth.gateway.domain.model.SessionParameters
import nl.itzitzo.auth.gateway.domain.model.SessionParameters.Companion.createSessionParameters
import nl.itzitzo.auth.gateway.domain.model.SessionParameters.Companion.createSessionParametersFromDetails
import nl.itzitzo.auth.gateway.domain.model.SessionParameters.Companion.getSessionParametersAttribute
import nl.itzitzo.auth.gateway.domain.model.UserIdQuery
import nl.itzitzo.auth.gateway.domain.port.UserRepository
import nl.itzitzo.auth.gateway.domain.provider.JwtTokenProvider
import nl.itzitzo.auth.gateway.domain.provider.SessionCookieProvider
import nl.itzitzo.auth.gateway.domain.rotator.SessionTokenRotator
import nl.itzitzo.auth.gateway.infra.outbound.cache.SessionRedisRepository
import nl.itzitzo.auth.gateway.infra.redisJacksonObjectMapper
import nl.itzitzo.auth.gateway.util.checker
import nl.itzitzo.auth.gateway.util.constructSessionKey
import org.springframework.http.ResponseCookie
import org.springframework.stereotype.Component
import org.springframework.web.server.ServerWebExchange
import java.time.Duration
import java.time.ZonedDateTime

/**
 * Service responsible for managing session cookies and session details in Redis.
 *
 * This service provides methods to create, extend, and delete session cookies,
 * as well as to retrieve session details from Redis. It interacts with the [SessionCookieProvider]
 * to create and manage cookies, and with the [SessionRedisRepository] to store and retrieve session details.
 */
@Component
class SessionService(
  private val sessionCookieProvider: SessionCookieProvider,
  private val redisSessionRepository: SessionRedisRepository,
  private val sessionTokenRotator: SessionTokenRotator,
  private val userRepository: UserRepository,
  private val jwtTokenProvider: JwtTokenProvider,
  private val telemetry: OperationTelemetry,
) {
  private val logger = KotlinLogging.logger {}

  /**
   * Retrieves the session details from Redis based on the provided cookie value. If the session is not found, it returns null.
   *
   * @param cookieName The name of the cookie to retrieve the session details for.
   * @return The SessionDetails if found, or null if not found.
   */
  suspend fun getSessionCookieByName(cookieName: String): SessionDetails? =
    telemetry.span("SessionService.getSessionCookieByName") {
      val sessionKey = constructSessionKey(cookieName)
      val sessionData =
        telemetry.span("SessionRedisRepository.find") {
          redisSessionRepository.find(sessionKey).awaitSingleOrNull()
        }
      if (sessionData == null) {
        logger.debug { "Session document not found for cookieName: $cookieName" }
        return@span null
      }
      try {
        redisJacksonObjectMapper.readValue(sessionData, SessionDetails::class.java)
      } catch (exception: Exception) {
        logger.warn(exception) { "Session document could not be read for cookieName: $cookieName" }
        throw exception
      }
    }

  /**
   * Creates a new session cookie,
   * stores the session parameters in the exchange attributes,
   * and saves the session details in Redis.
   *
   * @param exchange The ServerWebExchange to store the session parameters in.
   * @return The created ResponseCookie.
   */
  suspend fun createSessionCookie(exchange: ServerWebExchange): ResponseCookie =
    telemetry.span("SessionService.createSessionCookie") {
      val sessionCookie = sessionCookieProvider.createCookie(exchange = exchange)
      val sessionParameters = createSessionParameters(sessionCookie, exchange)
      saveSessionDetails(sessionParameters.createSessionDetails())
      logger.debug { "Created session cookie with cookieName: ${sessionCookie.name}" }
      sessionCookie
    }

  /**
   * Extends the session cookie by rotating tokens if necessary and updating the session parameters in Redis.
   *
   * @param exchange The ServerWebExchange to retrieve the session parameters from.
   * @param sessionId The session ID to extend.
   * @return The extended ResponseCookie.
   * @throws NotNullException if the session is not found or if the user is not found.
   */
  suspend fun extendSessionCookie(
    exchange: ServerWebExchange,
    sessionId: String,
  ): ResponseCookie =
    telemetry.span("SessionService.extendSessionCookie") {
      val sessionData =
        checker(
          telemetry.span("SessionRedisRepository.find") {
            redisSessionRepository.find(sessionId).awaitSingleOrNull()
          },
        ) { "Session not found for sessionId: $sessionId" }

      val sessionDetails: SessionDetails = redisJacksonObjectMapper.readValue(sessionData, SessionDetails::class.java)
      val userId = checker(sessionDetails.userId) { "User ID not found in session details for sessionId: $sessionId" }
      val userName =
        checker(
          userRepository
            .findUser(
              UserIdQuery(
                userId,
              ),
            )?.username,
        ) { "User not found for userId: $userId" }

      // Re-arrange the response cookie with the same session key and max-age as the existing session details
      val sessionCookie = sessionCookieProvider.createCookie(sessionDetails, exchange)

      // Create session parameters from the existing session cookie and rotate tokens
      // and tamper the session parameters in the exchange attributes and save to Redis
      val sessionParameters = createSessionParametersFromDetails(sessionDetails).setSessionParameterAttribute(exchange)

      // Rotate tokens and update session parameters
      when (
        val result =
          sessionTokenRotator.rotate(
            userName,
            sessionParameters.accessToken,
            sessionParameters.refreshToken,
            sessionId,
          )
      ) {
        is SessionTokenRotator.RotationResult.NotNeeded -> {
          logger.debug { "Session token rotation not needed" }
        }

        is SessionTokenRotator.RotationResult.Rotated -> {
          sessionParameters.accessToken = result.accessToken
          sessionParameters.refreshToken = result.refreshToken
          saveSessionDetails(sessionParameters.createSessionDetails())
          logger.info { "Rotated session tokens" }
        }

        is SessionTokenRotator.RotationResult.SessionInvalid -> {
          sessionParameters.accessToken = null
          sessionParameters.refreshToken = null
          saveSessionDetails(sessionParameters.createSessionDetails())
          sessionCookieProvider.expireCookie(sessionParameters.cookieValue, exchange)
          logger.warn { "Session invalid; cleared tokens and expired cookie" }
        }
      }

      sessionCookie
    }

  /**
   * Reissues the cookie for the Redis session named by the access token's `sid` claim.
   *
   * Returns false when the token is invalid, `sid` is missing, Redis has no document, or the stored
   * access token is not the presented token. The caller then creates a new anonymous session.
   */
  suspend fun reattachSessionFromBearer(
    exchange: ServerWebExchange,
    accessToken: String,
  ): Boolean =
    telemetry.span("SessionService.reattachSessionFromBearer") {
      val sessionId =
        jwtTokenProvider.sessionId(accessToken) ?: run {
          logger.debug { "Bearer session reattach skipped: token has no sid" }
          return@span false
        }
      val separator = sessionId.indexOf(':')
      if (separator <= 0 || separator >= sessionId.lastIndex) {
        logger.debug { "Bearer session reattach skipped: sid is malformed" }
        return@span false
      }
      val sessionData =
        telemetry.span("SessionRedisRepository.find") {
          redisSessionRepository.find(sessionId).awaitSingleOrNull()
        } ?: run {
          logger.debug { "Bearer session reattach skipped: session document not found" }
          return@span false
        }
      val sessionDetails =
        try {
          redisJacksonObjectMapper.readValue(sessionData, SessionDetails::class.java)
        } catch (exception: Exception) {
          logger.warn(exception) { "Bearer session reattach skipped: session document could not be read" }
          return@span false
        }
      if (sessionDetails.accessToken != accessToken) {
        logger.warn { "Bearer session reattach skipped: stored access token does not match" }
        return@span false
      }

      sessionCookieProvider.createCookie(sessionDetails, exchange)
      createSessionParametersFromDetails(sessionDetails).setSessionParameterAttribute(exchange)
      logger.info { "Reattached session from bearer token" }
      true
    }

  /**
   * Expires the session cookie and removes the session details from Redis.
   *
   * @param exchange The ServerWebExchange to retrieve the session parameters from.
   */
  fun expireCookie(exchange: ServerWebExchange) {
    telemetry.spanBlocking("SessionService.expireCookie") {
      val cookieValue = getSessionParametersAttribute(exchange).cookieValue
      sessionCookieProvider.expireCookie(cookieValue, exchange)
      logger.debug { "Expired session cookie" }
    }
  }

  /**
   * Saves a [SessionDetails] document to Redis.
   *
   * @param sessionDetails The session document to store. Callers convert a request-scoped [SessionParameters] with `createSessionDetails`.
   */
  suspend fun saveSessionDetails(sessionDetails: SessionDetails) {
    telemetry.span("SessionService.saveSessionDetails") {
      telemetry.span("SessionRedisRepository.save") {
        redisSessionRepository
          .save(
            sessionKey = sessionDetails.sessionKey,
            sessionData = redisJacksonObjectMapper.writeValueAsString(sessionDetails),
            ttl =
              sessionDetails.sessionCookieExpiresAt.let {
                Duration.between(ZonedDateTime.now().minusSeconds(10), it)
              },
          ).awaitSingle()
      }
      logger.debug {
        "Saved session details authenticated=${sessionDetails.authenticated} " +
          "accessTokenPresent=${sessionDetails.accessToken != null}"
      }
    }
  }
}
