package nl.itzitzo.auth.gateway

import com.fasterxml.jackson.annotation.JsonFormat
import java.time.ZonedDateTime

data class SessionView(
  val userId: Int? = null,
  val authenticated: Boolean,
  val csrfToken: String,
  @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss.SSSZ")
  val sessionCookieExpiresAt: ZonedDateTime,
)
