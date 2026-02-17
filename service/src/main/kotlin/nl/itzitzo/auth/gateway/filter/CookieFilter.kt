package nl.itzitzo.auth.gateway.filter

import nl.itzitzo.auth.gateway.session.CookieSettings
import nl.itzitzo.auth.gateway.session.SessionService
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import org.springframework.web.server.ServerWebExchange
import org.springframework.web.server.WebFilter
import org.springframework.web.server.WebFilterChain
import reactor.core.publisher.Mono

@Component
@Order(2)
class CookieFilter(
  val sessionService: SessionService,
  val cookieSettings: CookieSettings,
) : WebFilter {
  override fun filter(
    exchange: ServerWebExchange,
    chain: WebFilterChain,
  ): Mono<Void?> =
    if (exchange.request.cookies.keys
        .contains(cookieSettings.name)
    ) {
      sessionService
        .createSessionCookie(exchange)
        .then(chain.filter(exchange))
      // TODO: We should only extend the session cookie expiration.
      // sessionService.extendSessionCookieExpiration(exchange).then(chain.filter(exchange))
    } else {
      sessionService
        .createSessionCookie(exchange)
        .then(chain.filter(exchange))
    }
}
