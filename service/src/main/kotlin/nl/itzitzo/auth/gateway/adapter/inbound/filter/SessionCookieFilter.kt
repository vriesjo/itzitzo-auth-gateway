package nl.itzitzo.auth.gateway.adapter.inbound.filter

import nl.itzitzo.auth.gateway.domain.application.SessionService
import nl.itzitzo.auth.gateway.domain.factory.CookieSettings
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
@Order(GatewayConstant.SECOND)
class SessionCookieFilter(
  val sessionService: SessionService,
  val cookieSettings: CookieSettings,
) : WebFilter {
  override fun filter(
    exchange: ServerWebExchange,
    chain: WebFilterChain,
  ): Mono<Void?> {
    if (exchange.request.path
        .pathWithinApplication()
        .value() == "/gateway/session"
    ) {
      return chain.filter(exchange)
    }
    return if (exchange.request.cookies.keys
        .contains(cookieSettings.name)
    ) {
      sessionService
        .extendSessionCookie(
          exchange,
          constructSessionId(exchange),
        ).doOnError {
          // TODO: when a session has expired, we should create a new session cookie.
          //  but this should not be done in the error handler of course.
          sessionService
            .createSessionCookie(exchange)
        }.then(chain.filter(exchange))
    } else {
      sessionService
        .createSessionCookie(exchange)
        .then(chain.filter(exchange))
    }
  }

  private fun constructSessionId(exchange: ServerWebExchange): String {
    val sessionId =
      exchange.request.cookies[cookieSettings.name]
        ?.firstOrNull()
        ?.value ?: error("Session cookie value not found")

    return if (sessionId.contains("cookie-session:")) {
      sessionId
    } else {
      "cookie-session:$sessionId"
    }
  }
}
