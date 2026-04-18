package nl.itzitzo.auth.gateway.filter.gateway

import nl.itzitzo.auth.gateway.SessionDetails
import org.springframework.web.server.ServerWebExchange
import java.time.ZonedDateTime

data class SessionParameters(
  val cookieName: String,
  val cookieValue: String,
  val cookieExpiresAt: ZonedDateTime,
  var accessToken: String? = null,
  var refreshToken: String? = null,
  var userId: Int? = null,
  val idToken: String? = null,
  val csrfToken: String,
) {
  fun createSessionDetails() =
    SessionDetails(
      sessionKey = "$cookieName:$cookieValue",
      userId = userId.toString(),
      authenticated = accessToken != null,
      accessToken = accessToken,
      csrfToken = csrfToken,
      sessionCookieExpiresAt = cookieExpiresAt,
    )

  fun updateSession(userId: Int, accessToken: String?, refreshToken: String?) {
    this.userId = userId
    this.accessToken = accessToken
    this.refreshToken = refreshToken
  }

  fun invalidateSession() {
    userId = -1
    accessToken = null
    refreshToken = null
  }

  fun setSessionParametersAttribute(exchange: ServerWebExchange) {
    exchange.attributes[AUTH_GATEWAY_SESSION_ATTRIBUTE_KEY] = this
  }

  companion object {
    private const val AUTH_GATEWAY_SESSION_ATTRIBUTE_KEY: String = "auth-gateway-session-attribute-key-"

    fun getSessionParameters(exchange: ServerWebExchange): SessionParameters =
      exchange.attributes[AUTH_GATEWAY_SESSION_ATTRIBUTE_KEY]
        ?.takeIf { it is SessionParameters }
        ?.let { it as SessionParameters }
        ?: throw IllegalStateException("No session found")
  }
}
