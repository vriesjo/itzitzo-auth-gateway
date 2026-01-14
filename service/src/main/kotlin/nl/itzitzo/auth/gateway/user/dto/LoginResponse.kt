package nl.itzitzo.auth.gateway.user.dto

data class LoginResponse(
  val httpStatus: Int,
  val sessionDetails: SessionDetails,
)
