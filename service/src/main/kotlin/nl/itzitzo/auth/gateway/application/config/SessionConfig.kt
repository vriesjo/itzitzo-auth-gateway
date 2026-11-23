package nl.itzitzo.auth.gateway.application

import nl.itzitzo.auth.gateway.domain.rotator.SessionTokenRotator
import nl.itzitzo.auth.gateway.domain.provider.JwtTokenProvider
import nl.itzitzo.auth.gateway.domain.provider.SessionCookieProvider
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
@EnableConfigurationProperties(CookieSettings::class, JwtTokenSettings::class)
class SessionConfig {
  @Bean
  fun sessionCookieFactory(cookieSettings: CookieSettings): SessionCookieProvider = SessionCookieProvider(cookieSettings)

  @Bean
  fun jwtTokenProvider(jwtTokenSettings: JwtTokenSettings): JwtTokenProvider = JwtTokenProvider(jwtTokenSettings)

  @Bean
  fun sessionTokenRotator(jwtTokenProvider: JwtTokenProvider): SessionTokenRotator = SessionTokenRotator(jwtTokenProvider)
}

@ConfigurationProperties("security-jwt-token")
data class JwtTokenSettings(
  val privateKeyBase64: String,
  val publicKeyBase64: String,
  val validityAccessTokenInHours: Long = 4,
  val validityRefreshTokenInDays: Long = 10,
)

@ConfigurationProperties("session-cookie-settings")
data class CookieSettings(
  val name: String = "cookie-session",
  // The Domain attribute specifies the domain for which the cookie is valid.
  // If not set, the cookie is only sent to the origin server that set it.
  val domain: String = "",
  // For security reasons, it's generally recommended to set HttpOnly to true.
  // In case of XSS no cookie is present.
  val httpOnly: Boolean = false,
  // For security reasons, it's generally recommended to set Secure to true
  // in production environments where HTTPS is used
  val secure: Boolean = false,
  // The SameSite attribute can be set to "Strict", "Lax", or "None"
  // depending on the desired level of cross-site request protection
  // Lax=Sent on cross-site GET is allowed, but not on cross-site POST (XSRF protection)
  val sameSite: String = "Lax",
  // The Path attribute specifies the URL path for which the cookie is valid.
  val path: String = "/",
  // The Max-Age attribute specifies the maximum age of the cookie in seconds.
  val maxAgeInDays: Long = 10,
)
