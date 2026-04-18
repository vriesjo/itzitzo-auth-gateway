package nl.itzitzo.auth.gateway.filter.web

import nl.itzitzo.auth.gateway.config.GatewayConstant.SECOND
import nl.itzitzo.auth.gateway.session.factory.CookieSettings
import nl.itzitzo.auth.gateway.session.service.SessionService
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import org.springframework.web.server.ServerWebExchange
import org.springframework.web.server.WebFilter
import org.springframework.web.server.WebFilterChain
import reactor.core.publisher.Mono

/**
 * A WebFilter that checks for the presence of a session cookie in incoming requests.
 * If a session cookie is found, it creates or extends the session cookie using the SessionService.
 * This filter ensures that users have an active session and that the session cookie is properly managed for each request.
 */
@Component
@Order(SECOND)
class SessionCookieFilter(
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
