package nl.itzitzo.auth.gateway.filter

import nl.itzitzo.auth.gateway.forwarder.beans.SessionParameters
import nl.itzitzo.auth.gateway.forwarder.beans.setSessionParameters
import nl.itzitzo.auth.gateway.session.SessionService
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import org.springframework.web.server.ServerWebExchange
import org.springframework.web.server.WebFilter
import org.springframework.web.server.WebFilterChain
import reactor.core.publisher.Mono
import java.time.ZonedDateTime
import java.util.UUID

@Component
@Order(2)
class CookieFilter(
  val sessionService: SessionService,
) : WebFilter {
  override fun filter(
    exchange: ServerWebExchange,
    chain: WebFilterChain,
  ): Mono<Void?> {
    val cookie = sessionService.createOrExtendSessionCookie(exchange)
    val sessionParameters =
      SessionParameters(
        cookieName = cookie.name,
        cookieValue = cookie.value,
        cookieExpiresAt = ZonedDateTime.now().plus(cookie.maxAge),
        csrfToken = UUID.randomUUID().toString(),
      )
    exchange.setSessionParameters(sessionParameters)
    return chain.filter(exchange)
  }
}
