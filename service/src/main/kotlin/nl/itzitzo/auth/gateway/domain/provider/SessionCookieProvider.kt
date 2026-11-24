package nl.itzitzo.auth.gateway.domain.provider

import nl.itzitzo.auth.gateway.SessionDetails
import nl.itzitzo.auth.gateway.application.CookieSettings
import nl.itzitzo.auth.gateway.domain.model.SessionParameters
import org.springframework.http.ResponseCookie
import org.springframework.web.server.ServerWebExchange
import java.time.Duration
import java.util.UUID

/**
 * Builds session cookies from [CookieSettings] and the request-scoped [SessionParameters] that go with them.
 *
 * Name, HttpOnly, Secure, SameSite, and path always come from configuration. The domain attribute is omitted when
 * [CookieSettings.domain] is blank, so the cookie stays bound to the host that set it.
 */
class SessionCookieProvider(
  private val cookieSettings: CookieSettings,
) {
  /**
   * Creates a session cookie.
   *
   * @param cookieValue cookie value. A random UUID when omitted.
   * @param maxAgeInDay lifetime of the cookie. [CookieSettings.maxAgeInDays] when omitted.
   */
  fun createCookie(
    cookieValue: String? = null,
    maxAgeInDay: Duration? = null,
    exchange: ServerWebExchange? = null,
  ): ResponseCookie {
    val builder =
      ResponseCookie
        .from(cookieSettings.name, cookieValue ?: UUID.randomUUID().toString())
        .httpOnly(cookieSettings.httpOnly)
        .secure(cookieSettings.secure)
        .sameSite(cookieSettings.sameSite)
        .path(cookieSettings.path)
        .maxAge(maxAgeInDay ?: Duration.ofDays(cookieSettings.maxAgeInDays))

    // only set domain when explicitly configured (avoid sending a Domain attribute
    // that doesn't match the request host — test clients/browsers may ignore such cookies)
    if (cookieSettings.domain.isNotBlank()) {
      builder.domain(cookieSettings.domain)
    }

    exchange?.response?.addCookie(builder.build())

    return builder.build()
  }

  /**
   * Reissues the cookie for already existing session details
   *
   * The cookie value is [SessionDetails.sessionKey]. Max-Age is [SessionDetails.sessionCookieExpiresAt] as epoch
   * seconds.
   *
   * @throws IllegalStateException when the stored session has no expiry.
   */
  fun createCookie(
    sessionDetails: SessionDetails,
    exchange: ServerWebExchange? = null,
  ): ResponseCookie {
    val builder =
      ResponseCookie
        .from(cookieSettings.name, sessionDetails.sessionKey)
        .httpOnly(cookieSettings.httpOnly)
        .secure(cookieSettings.secure)
        .sameSite(cookieSettings.sameSite)
        .path(cookieSettings.path)
        .maxAge(sessionDetails.sessionCookieExpiresAt?.toEpochSecond() ?: error("Session cookie expiry time not found"))

    // only set domain when explicitly configured (avoid sending a Domain attribute
    // that doesn't match the request host — test clients/browsers may ignore such cookies)
    if (cookieSettings.domain.isNotBlank()) {
      builder.domain(cookieSettings.domain)
    }

    exchange?.response?.addCookie(builder.build())

    return builder.build()
  }

  /**
   * Creates a removal cookie for [cookieValue].
   *
   * Max-Age is zero, which tells the browser to drop the cookie. A null value becomes a new random UUID.
   */
  fun expireCookie(
    cookieValue: String?,
    exchange: ServerWebExchange,
  ): ResponseCookie = createCookie(cookieValue, Duration.ZERO, exchange)
}
