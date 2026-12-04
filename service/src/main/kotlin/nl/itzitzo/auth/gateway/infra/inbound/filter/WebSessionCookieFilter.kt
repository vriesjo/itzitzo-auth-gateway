package nl.itzitzo.auth.gateway.adapter.inbound.filter

import kotlinx.coroutines.CancellationException
import nl.itzitzo.auth.gateway.application.CookieSettings
import nl.itzitzo.auth.gateway.domain.AuthGatewayException.InvalidSessionException
import nl.itzitzo.auth.gateway.domain.application.SessionService
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.http.HttpHeaders
import org.springframework.stereotype.Component
import org.springframework.web.server.CoWebFilter
import org.springframework.web.server.CoWebFilterChain
import org.springframework.web.server.ServerWebExchange

/**
 * A WebFilter that checks for the presence of a session cookie in incoming requests.
 * If a session cookie is found, it creates or extends the session cookie using the SessionService.
 * This filter ensures that users have an active session and that the session cookie is properly managed for each request.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 200)
class WebSessionCookieFilter(
  val sessionService: SessionService,
  val cookieSettings: CookieSettings,
) : CoWebFilter() {
  override suspend fun filter(
    exchange: ServerWebExchange,
    chain: CoWebFilterChain,
  ) {
    val path =
      exchange.request.path
        .pathWithinApplication()
        .value()
    if (skipsSession(path)) {
      chain.filter(exchange)
      return
    }
    if (exchange.request.cookies.keys
        .contains(cookieSettings.name)
    ) {
      try {
        sessionService.extendSessionCookie(
          exchange,
          constructSessionId(exchange),
        )
      } catch (error: CancellationException) {
        throw error
      } catch (error: InvalidSessionException) {
        throw error
      }
      chain.filter(exchange)
    } else if (bearerAccessToken(exchange) != null) {
      chain.filter(exchange)
    } else {
      sessionService.createSessionCookie(exchange)
      chain.filter(exchange)
    }
  }

  private fun skipsSession(path: String): Boolean =
    path == "/gateway/session" ||
      path == "/gateway/sign-up" ||
      path == "/gateway/verify" ||
      path == "/gateway/token" ||
      path == "/favicon.ico" ||
      path == "/swagger-ui" ||
      path.startsWith("/swagger-ui/") ||
      path == "/v3/api-docs" ||
      path.startsWith("/v3/api-docs/")

  private fun bearerAccessToken(exchange: ServerWebExchange): String? {
    val header = exchange.request.headers.getFirst(HttpHeaders.AUTHORIZATION) ?: return null
    if (!header.startsWith(BEARER_PREFIX)) {
      return null
    }
    return header.removePrefix(BEARER_PREFIX).trim().takeIf { it.isNotEmpty() }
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

  private companion object {
    const val BEARER_PREFIX = "Bearer "
  }
}
