package nl.itzitzo.auth.gateway

import com.fasterxml.jackson.annotation.JsonFormat
import java.time.ZonedDateTime

data class LoginResponse(
  val httpStatus: Int,
  val user: UserResponse? = null,
  val csrfToken: String? = null,
  @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss.SSSZ")
  val sessionCookieExpiresAt: ZonedDateTime? = null,
)
