package nl.itzitzo.auth.gateway.session.api

import nl.itzitzo.auth.gateway.session.service.SessionService
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

@RestController
class SessionController(
    private val sessionService: SessionService,
) {
  @GetMapping("/gateway/session/public-key")
  fun getPublicKey() = sessionService.getPublicKey()
}
