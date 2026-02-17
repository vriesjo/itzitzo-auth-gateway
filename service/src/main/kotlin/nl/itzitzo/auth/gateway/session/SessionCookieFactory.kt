package nl.itzitzo.auth.gateway.session

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.http.ResponseCookie
import org.springframework.stereotype.Component
import java.time.Duration

@Component
class SessionCookieFactory(
  private val cookieSettings: CookieSettings,
) {
  fun createOrDeleteSessionCookie(
    cookieValue: String,
    duration: Duration,
  ): ResponseCookie =
    ResponseCookie
      .from(cookieSettings.name, cookieValue)
      .domain(cookieSettings.domain)
      .httpOnly(cookieSettings.httpOnly)
      .secure(cookieSettings.secure)
      .sameSite(cookieSettings.sameSite)
      .path(cookieSettings.path)
      .maxAge(duration)
      .build()
}

@ConfigurationProperties("session-cookie-settings")
data class CookieSettings(
  var name: String = "cookie-session",
  var domain: String = "itzitzo.nl",
  var httpOnly: Boolean = false,
  var secure: Boolean = false,
  var sameSite: String = "Lax",
  var path: String = "/",
)
