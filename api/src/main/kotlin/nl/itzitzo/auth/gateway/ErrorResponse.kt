package nl.itzitzo.auth.gateway

import java.time.ZoneId
import java.time.ZonedDateTime

data class ErrorResponse(
  val httpStatus: Int,
  val code: String? = null,
  val path: String? = null,
  val error: String? = null,
  val message: String?,
  val details: Map<String, Any>? = null,
  val timestamp: ZonedDateTime = ZonedDateTime.now(ZoneId.of("Europe/Amsterdam")),
)
