package nl.itzitzo.auth.gateway.infra.inbound

import io.github.oshai.kotlinlogging.KotlinLogging
import nl.itzitzo.auth.gateway.SessionView
import nl.itzitzo.auth.gateway.application.CookieSettings
import nl.itzitzo.auth.gateway.application.OperationTelemetry
import nl.itzitzo.auth.gateway.domain.application.SessionService
import nl.itzitzo.auth.gateway.domain.provider.JwtTokenProvider
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ServerWebExchange

@RestController
class SessionController(
  private val sessionService: SessionService,
  private val cookieSettings: CookieSettings,
  private val jwtTokenProvider: JwtTokenProvider,
  private val telemetry: OperationTelemetry,
) {
  private val logger = KotlinLogging.logger {}

  @GetMapping("/gateway/session")
  suspend fun getSession(exchange: ServerWebExchange): ResponseEntity<SessionView> =
    telemetry.span("SessionController.getSession") {
      val cookieValue =
        exchange.request.cookies[cookieSettings.name]
          ?.firstOrNull()
          ?.value
      if (cookieValue.isNullOrBlank()) {
        logger.debug { "Session request rejected: cookie missing" }
        return@span ResponseEntity.badRequest().build()
      }
      val session = sessionService.getSessionCookieByName(cookieValue)
      if (session == null) {
        logger.debug { "Session request rejected: session not found" }
        return@span ResponseEntity.notFound().build()
      }
      logger.debug { "Returned session authenticated=${session.authenticated}" }
      ResponseEntity.ok(
        SessionView(
          userId = session.userId,
          authenticated = session.authenticated,
          csrfToken = session.csrfToken,
          sessionCookieExpiresAt = session.sessionCookieExpiresAt,
        ),
      )
    }

  @GetMapping("/gateway/session/public-key")
  fun getPublicKey(): ResponseEntity<String> =
    telemetry.spanBlocking("SessionController.getPublicKey") {
      logger.debug { "Returned session public key" }
      ResponseEntity.ok().body(jwtTokenProvider.getWrappedPublicKey())
    }

  @GetMapping("/gateway/session/verify")
  fun verifyToken(
    @RequestHeader(HttpHeaders.AUTHORIZATION, required = false) authorizationHeader: String?,
  ): ResponseEntity<Void> =
    telemetry.spanBlocking("SessionController.verifyToken") {
      if (authorizationHeader.isNullOrBlank() || !authorizationHeader.startsWith("Bearer ")) {
        logger.warn { "Token verification rejected: bearer token missing" }
        return@spanBlocking ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
      }

      val token = authorizationHeader.substringAfter("Bearer ").trim()
      if (jwtTokenProvider.validateToken(token)) {
        logger.debug { "Token verification succeeded" }
        ResponseEntity.ok().build()
      } else {
        logger.warn { "Token verification rejected: token invalid" }
        ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
      }
    }
}
