package nl.itzitzo.auth.gateway.forwarder.beans

import nl.itzitzo.auth.gateway.SessionDetails
import nl.itzitzo.auth.gateway.user.beans.UserLoginSuccess
import nl.itzitzo.auth.gateway.user.beans.UserUnverifiedSignupSuccess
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
      sessionKey =  "$cookieName:$cookieValue",
      userId = userId.toString(),
      authenticated = accessToken != null,
      accessToken = accessToken,
      csrfToken = csrfToken,
      sessionCookieExpiresAt = cookieExpiresAt,
    )

  fun updateSession(login: UserLoginSuccess) {
    userId = login.authentication.userId
    accessToken = login.authentication.accessToken
    refreshToken = login.authentication.refreshToken
  }

  fun updateSession() {
    userId = -1
    accessToken = null
    refreshToken = null
  }

  fun updateSession(login: UserUnverifiedSignupSuccess) {
    userId = login.authentication.userId
    accessToken = login.authentication.accessToken
    refreshToken = login.authentication.refreshToken
  }

  fun setSessionParametersAttribute(exchange: ServerWebExchange) {
    exchange.attributes[AUTH_GATEWAY_SESSION_ATTRIBUTE_KEY] = this
  }

  companion object {
    private const val AUTH_GATEWAY_SESSION_ATTRIBUTE_KEY: String = "auth-gateway-session-attribute-key-"

    fun getSessionParameters(exchange: ServerWebExchange): SessionParameters =
      exchange.attributes[SessionParameters.AUTH_GATEWAY_SESSION_ATTRIBUTE_KEY]
        ?.takeIf { it is SessionParameters }
        ?.let { it as SessionParameters }
        ?: throw IllegalStateException("No session found")
  }
}
