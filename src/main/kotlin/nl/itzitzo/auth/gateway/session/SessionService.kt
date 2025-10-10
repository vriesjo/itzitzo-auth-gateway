package nl.itzitzo.auth.gateway.session

import org.springframework.beans.factory.annotation.Value
import org.springframework.http.ResponseCookie
import org.springframework.stereotype.Component
import org.springframework.web.server.ServerWebExchange
import java.time.Duration
import java.util.UUID

@Component
class SessionService(
  private val sessionCookieFactory: SessionCookieFactory,
) {
  @Value("\${security.jwt.token.secret-key:secret-key}")
  private val secretKey: String? = null

  fun createOrExtendSessionCookie(exchange: ServerWebExchange): ResponseCookie {
    val sessionDuration = Duration.ofDays(10)
    val cookieValue = UUID.randomUUID().toString()
    val sessionCookie = sessionCookieFactory.createSessionCookie(cookieValue, sessionDuration)
    exchange.response.addCookie(sessionCookie)
    return sessionCookie
  }

  fun getPublicKey(): String {
    return secretKey!!
  }
}
