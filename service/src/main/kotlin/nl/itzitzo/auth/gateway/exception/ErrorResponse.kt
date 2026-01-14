package nl.itzitzo.auth.gateway.exception

import java.time.ZoneId
import java.time.ZonedDateTime

data class ErrorResponse(
  val timestamp: ZonedDateTime = ZonedDateTime.now(ZoneId.of("Europe/Amsterdam")),
  val status: Int,
  val error: String?,
  val message: String?,
  val path: String? = null,
  val code: String? = null,
  val details: Map<String, Any>? = null,
)
