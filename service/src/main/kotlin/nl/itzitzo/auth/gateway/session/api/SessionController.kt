package nl.itzitzo.auth.gateway.session.api

import nl.itzitzo.auth.gateway.session.service.SessionService
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RestController

@RestController
class SessionController(
  private val sessionService: SessionService,
) {
  @GetMapping("/gateway/session/public-key")
  fun getPublicKey(): ResponseEntity<String> = ResponseEntity.ok().body(sessionService.getPublicKey())

  @GetMapping("/gateway/session/verify/{token}")
  fun verifyToken(
    @PathVariable token: String,
  ): ResponseEntity<Void> {
    sessionService.verifyToken(token)
    return ResponseEntity.ok().build()
  }
}
