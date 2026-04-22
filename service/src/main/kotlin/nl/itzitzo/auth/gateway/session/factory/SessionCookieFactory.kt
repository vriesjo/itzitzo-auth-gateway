package nl.itzitzo.auth.gateway.session.factory

import nl.itzitzo.auth.gateway.filter.gateway.SessionParameters
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.http.ResponseCookie
import org.springframework.stereotype.Component
import java.time.Duration
import nl.itzitzo.auth.gateway.SessionDetails

@Component
class SessionCookieFactory(
  private val cookieSettings: CookieSettings,
) {
  fun createSessionCookie(
    cookieValue: String,
    duration: Duration,
  ): ResponseCookie {
    val builder =
      ResponseCookie
        .from(cookieSettings.name, cookieValue)
        .httpOnly(cookieSettings.httpOnly)
        .secure(cookieSettings.secure)
        .sameSite(cookieSettings.sameSite)
        .path(cookieSettings.path)
        .maxAge(duration)

    // only set domain when explicitly configured (avoid sending a Domain attribute
    // that doesn't match the request host — test clients/browsers may ignore such cookies)
    if (cookieSettings.domain.isNotBlank()) {
      builder.domain(cookieSettings.domain)
    }

    return builder.build()
  }

  fun createSessionCookie(sessionDetails: SessionDetails): ResponseCookie {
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

    return builder.build()
  }
}

@ConfigurationProperties("session-cookie-settings")
data class CookieSettings(
  var name: String = "cookie-session",
  // The Domain attribute specifies the domain for which the cookie is valid.
  // If not set, the cookie is only sent to the origin server that set it.
  var domain: String = "",
  // For security reasons, it's generally recommended to set HttpOnly to true.
  // In case of XSS no cookie is present.
  var httpOnly: Boolean = false,
  // For security reasons, it's generally recommended to set Secure to true
  // in production environments where HTTPS is used
  var secure: Boolean = false,
  // The SameSite attribute can be set to "Strict", "Lax", or "None"
  // depending on the desired level of cross-site request protection
  // Lax=Sent on cross-site GET is allowed, but not on cross-site POST
  var sameSite: String = "Lax",
  var path: String = "/",
)
