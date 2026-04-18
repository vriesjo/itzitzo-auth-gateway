package nl.itzitzo.auth.gateway.filter.gateway

import nl.itzitzo.auth.gateway.SessionDetails
import java.time.ZonedDateTime

/**
 * SessionParameters manages session-related data for a user in the authentication gateway.
 *
 * @property cookieName Name of the session cookie.
 * @property cookieValue Value of the session cookie.
 * @property cookieExpiresAt Expiry date and time of the session cookie.
 * @property csrfToken CSRF token associated with the session.
 * @constructor Creates a SessionParameters instance with optional access, refresh tokens and userId.
 */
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

  fun updateSession(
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
}
