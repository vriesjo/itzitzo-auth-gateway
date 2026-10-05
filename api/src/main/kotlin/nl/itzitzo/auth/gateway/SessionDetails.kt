package nl.itzitzo.auth.gateway

import com.fasterxml.jackson.annotation.JsonFormat
import com.fasterxml.jackson.annotation.JsonInclude
import java.time.ZonedDateTime

@JsonInclude(JsonInclude.Include.NON_NULL)
data class SessionDetails(
  val sessionKey: String,
  val userId: Int? = null,
  val authenticated: Boolean,
  val accessToken: String? = null,
  val refreshToken: String? = null,
  val csrfToken: String,
  @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss.SSSZ")
  val sessionCookieExpiresAt: ZonedDateTime? = null,
)
