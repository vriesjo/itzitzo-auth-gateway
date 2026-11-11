package nl.itzitzo.auth.gateway.adapter.inbound.api

import nl.itzitzo.auth.gateway.SessionDetails
import nl.itzitzo.auth.gateway.domain.application.SessionService
import nl.itzitzo.auth.gateway.domain.factory.CookieSettings
import nl.itzitzo.auth.gateway.domain.model.VerifyTokenResult
import org.springframework.http.HttpHeaders.AUTHORIZATION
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
) {
  @GetMapping("/gateway/session")
  suspend fun getSession(exchange: ServerWebExchange): ResponseEntity<SessionDetails> {
    val cookieValue =
      exchange.request.cookies[cookieSettings.name]
        ?.firstOrNull()
        ?.value
    if (cookieValue.isNullOrBlank()) {
      return ResponseEntity.badRequest().build()
    }
    val session = sessionService.findSession(cookieValue) ?: return ResponseEntity.notFound().build()
    return ResponseEntity.ok(session)
  }

  @GetMapping("/gateway/session/public-key")
  fun getPublicKey(): ResponseEntity<String> = ResponseEntity.ok().body(sessionService.getPublicKey())

  @GetMapping("/gateway/session/verify")
  fun verifyToken(
    @RequestHeader(AUTHORIZATION, required = false) authorizationHeader: String?,
  ): ResponseEntity<Void> {
    if (authorizationHeader.isNullOrBlank() || !authorizationHeader.startsWith("Bearer ")) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
    }

    return when (val verifyResult = sessionService.verifyToken(authorizationHeader.substringAfter("Bearer ").trim())) {
      is VerifyTokenResult.VerifyTokenValid -> ResponseEntity.ok().build()
      is VerifyTokenResult.VerifyTokenInvalid -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
    }
  }
}
