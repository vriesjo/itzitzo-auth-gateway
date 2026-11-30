package nl.itzitzo.auth.gateway.adapter.inbound.filter

import nl.itzitzo.auth.gateway.application.CookieSettings
import nl.itzitzo.auth.gateway.domain.model.SessionParameters.Companion.findSessionParametersAttribute
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.server.CoWebFilter
import org.springframework.web.server.CoWebFilterChain
import org.springframework.web.server.ServerWebExchange

/**
 * Requires `X-CSRF-Token` on mutating requests that present the session cookie.
 * The header is compared with the Redis session value loaded by [WebSessionCookieFilter].
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 300)
class CsrfFilter(
  private val cookieSettings: CookieSettings,
) : CoWebFilter() {
  override suspend fun filter(
    exchange: ServerWebExchange,
    chain: CoWebFilterChain,
  ) {
    val method = exchange.request.method
    val mutating = method == HttpMethod.POST || method == HttpMethod.PUT || method == HttpMethod.PATCH || method == HttpMethod.DELETE
    val path =
      exchange.request.path
        .pathWithinApplication()
        .value()
    val cookiePresent = exchange.request.cookies.containsKey(cookieSettings.name)
    if (!mutating || !cookiePresent || EXEMPT_PATHS.contains(path)) {
      chain.filter(exchange)
      return
    }
    val session = findSessionParametersAttribute(exchange)
    val header = exchange.request.headers.getFirst(CSRF_HEADER)
    if (session == null || header.isNullOrBlank() || header != session.csrfToken) {
      exchange.response.statusCode = HttpStatus.FORBIDDEN
      return
    }
    chain.filter(exchange)
  }

  private companion object {
    const val CSRF_HEADER = "X-CSRF-Token"
    val EXEMPT_PATHS = setOf("/gateway/login", "/gateway/sign-up", "/gateway/verify", "/gateway/token")
  }
}
