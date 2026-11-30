package nl.itzitzo.auth.gateway.domain.model

import nl.itzitzo.auth.gateway.SessionDetails
import nl.itzitzo.auth.gateway.domain.AuthGatewayException.InvalidSessionException
import org.springframework.http.ResponseCookie
import org.springframework.web.server.ServerWebExchange
import java.time.ZonedDateTime
import java.util.UUID
import kotlin.collections.set

private const val AUTH_GATEWAY_SESSION_ATTRIBUTE_KEY: String = "auth-gateway-session-attribute-key-"

class SessionParameters(
  val cookieName: String,
  val cookieValue: String,
  val cookieExpiresAt: ZonedDateTime,
  accessToken: String? = null,
  refreshToken: String? = null,
  userId: Int? = null,
  val csrfToken: String,
) {
  // Backing fields for mutable properties
  private var _accessToken: String? = accessToken
  private var _refreshToken: String? = refreshToken
  private var _userId: Int? = userId

  var accessToken: String?
    get() = _accessToken
    set(value) {
      _accessToken = value
    }

  var refreshToken: String?
    get() = _refreshToken
    set(value) {
      _refreshToken = value
    }

  var userId: Int?
    get() = _userId
    set(value) {
      _userId = value
    }

  fun refreshSession(
    userId: Int,
    accessToken: String?,
    refreshToken: String?,
  ) {
    _userId = userId
    _accessToken = accessToken
    _refreshToken = refreshToken
  }

  fun invalidateSession() {
    _userId = -1
    _accessToken = null
    _refreshToken = null
  }

  fun createSessionDetails() =
    SessionDetails(
      sessionKey = "$cookieName:$cookieValue",
      userId = userId,
      authenticated = accessToken != null,
      accessToken = accessToken,
      refreshToken = refreshToken,
      csrfToken = csrfToken,
      sessionCookieExpiresAt = cookieExpiresAt,
    )

  fun setSessionParameterAttribute(exchange: ServerWebExchange): SessionParameters {
    exchange.attributes[AUTH_GATEWAY_SESSION_ATTRIBUTE_KEY] = this
    return this
  }

  companion object {
    fun createSessionParametersFromDetails(sessionDetails: SessionDetails): SessionParameters {
      val separator = sessionDetails.sessionKey.indexOf(':')
      return SessionParameters(
        cookieName = sessionDetails.sessionKey.substring(0, separator),
        cookieValue = sessionDetails.sessionKey.substring(separator + 1),
        cookieExpiresAt = sessionDetails.sessionCookieExpiresAt,
        accessToken = sessionDetails.accessToken,
        refreshToken = sessionDetails.refreshToken,
        userId = sessionDetails.userId,
        csrfToken = sessionDetails.csrfToken
      )
    }

    fun findSessionParametersAttribute(exchange: ServerWebExchange): SessionParameters? = exchange.attributes[AUTH_GATEWAY_SESSION_ATTRIBUTE_KEY] as? SessionParameters

    fun getSessionParametersAttribute(exchange: ServerWebExchange): SessionParameters =
      findSessionParametersAttribute(exchange)
        ?: throw InvalidSessionException("No session attribute found in the server web exchange.")

    fun createSessionParameters(
      responseCookie: ResponseCookie,
      exchange: ServerWebExchange,
    ): SessionParameters {
      val parameters =
        SessionParameters(
          cookieName = responseCookie.name,
          cookieValue = responseCookie.value,
          cookieExpiresAt = ZonedDateTime.now().plus(responseCookie.maxAge),
          csrfToken = UUID.randomUUID().toString(),
        )
      exchange.attributes[AUTH_GATEWAY_SESSION_ATTRIBUTE_KEY] = parameters
      return parameters
    }
  }
}
